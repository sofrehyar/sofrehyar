package ir.sofrehyar.domain.recommend

import ir.sofrehyar.domain.content.RecipeRules

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.PersianCollation
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.core.common.UnitBridge
import ir.sofrehyar.domain.inventory.ExpiryState
import ir.sofrehyar.domain.inventory.InventoryRules
import ir.sofrehyar.domain.model.AmountType
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.IngredientRole
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.InventorySettings
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.model.RecipeIngredient
import ir.sofrehyar.domain.model.Scaling
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.model.Substitution
import kotlin.math.ceil
import kotlin.math.pow

/** Display order of the four groups on the home screen. */
enum class RecipeStatus(val faLabel: String) {
    READY("قابل تهیه"),
    PROBABLY("احتمالاً قابل تهیه"),
    PARTIAL("کمبود جزئی"),
    UNSUITABLE("فعلاً مواد کافی نیست"),
}

/** Why a recipe that could be cooked is kept out of the main list (it still appears in search). */
enum class Exclusion(val faReason: String) {
    ADVANCE_PREP("آماده‌سازی از قبل لازم دارد"),
    TOO_LONG("زمانش خیلی بیشتر از وقت شماست"),
    NEEDS_THAWING("ماده‌ای از فریزر لازم دارد که باید یخش باز شود"),
}

sealed interface LineStatus {
    data object Enough : LineStatus
    data object Staple : LineStatus
    data object Unknown : LineStatus
    data class Short(val missing: Quantity?) : LineStatus
    data object Missing : LineStatus
    data class Substituted(val rule: Substitution) : LineStatus
    data object Optional : LineStatus
}

/**
 * What cooking this dish takes from one ingredient, summed over every line that uses it and,
 * for a substitute, converted with the rule's ratio. [base] is in the base unit (g, ml, piece)
 * of [dimension]; null means nothing to deduct («به میزان لازم» or an unconvertible unit).
 */
data class IngredientNeed(
    val ingredientId: String,
    val dimension: Dimension,
    val base: Double?,
    val status: LineStatus,
    /** Matching inventory items, in the order to use them. */
    val itemIds: List<Long>,
)

data class LineResult(
    val ingredient: RecipeIngredient,
    val name: String,
    /** Scaled amount for the chosen servings; null for «به میزان لازم». */
    val need: Quantity?,
    val status: LineStatus,
    /** Inventory items this line draws on, earliest expiry first; used for deduction after cooking. */
    val itemIds: List<Long>,
)

data class Suggestion(
    val recipe: Recipe,
    val servings: Int,
    val status: RecipeStatus,
    val score: Int,
    val lines: List<LineResult>,
    /** Plain-language reasons for the card; the score itself is never shown. */
    val reasons: List<String>,
    val exclusion: Exclusion? = null,
    val needsThawing: Boolean = false,
    /** Names of inventory ingredients near expiry that this dish uses up (home «زودتر استفاده کنید» card). */
    val usesExpiring: List<String> = emptyList(),
    /** One entry per ingredient, for deducting after cooking. */
    val needs: List<IngredientNeed> = emptyList(),
) {
    val shortLines: List<LineResult> get() = lines.filter { it.status is LineStatus.Short || it.status == LineStatus.Missing }
    val unknownLines: List<LineResult> get() = lines.filter { it.status == LineStatus.Unknown }
}

data class Recommendations(
    /** Ready, probably ready and partial, in that order; the home screen. */
    val main: List<Suggestion>,
    /** Cookable but kept out of the main list, each with its reason. */
    val excluded: List<Suggestion>,
    val unsuitable: List<Suggestion>,
)

data class EngineSettings(
    val servings: Int,
    /** T: the user's time limit in minutes, or null for «فرقی نمی‌کند». */
    val maxMinutes: Int? = null,
    val inventory: InventorySettings = InventorySettings(),
    /** Non-perishables the user always has (salt, oil…); assumed enough. */
    val staples: Set<String> = emptySet(),
    /** Ingredients the user never wants; recipes using them are dropped entirely. */
    val excluded: Set<String> = emptySet(),
    val preferredDishTypes: Set<String> = emptySet(),
) {
    init { require(servings in 1..20) { "servings out of range: $servings" } }
}

data class CookRecord(val recipeId: String, val cookedEpochDay: Long)

/**
 * The recommendation engine of the phase 1 report, section 6. Pure and deterministic: the same
 * inventory, recipes and settings always give the same list, so it is tested exactly.
 */
class RecommendationEngine(
    private val catalog: Map<String, Ingredient>,
    private val substitutions: List<Substitution> = emptyList(),
) {

    fun recommend(
        recipes: List<Recipe>,
        inventory: List<InventoryItem>,
        settings: EngineSettings,
        history: List<CookRecord>,
        today: Long,
    ): Recommendations {
        val evaluated = recipes
            .filter { !it.isRetired && !usesExcluded(it, settings.excluded) }
            .map { evaluate(it, settings.servings, inventory, settings, history, today) }
        val main = evaluated.filter { it.exclusion == null && it.status != RecipeStatus.UNSUITABLE }
        return Recommendations(
            main = diversify(main.sortedWith(ORDER)),
            excluded = evaluated.filter { it.exclusion != null && it.status != RecipeStatus.UNSUITABLE }.sortedWith(ORDER),
            unsuitable = evaluated.filter { it.status == RecipeStatus.UNSUITABLE }.sortedWith(ORDER),
        )
    }

    /**
     * Variety on the home list (council, phase 5): within each status group, at most
     * [MAX_SAME_TYPE] dishes of one dish type in the first [VARIETY_WINDOW]; the rest keep their
     * order and come right after. Status groups are never mixed.
     */
    fun diversify(sorted: List<Suggestion>): List<Suggestion> =
        sorted.groupBy { it.status }.toSortedMap().values.flatMap { group ->
            val head = mutableListOf<Suggestion>()
            val deferred = mutableListOf<Suggestion>()
            for (s in group) {
                val sameType = head.count { it.recipe.dishType == s.recipe.dishType }
                if (head.size < VARIETY_WINDOW && sameType >= MAX_SAME_TYPE) deferred += s else head += s
            }
            head + deferred
        }

    /**
     * Overnight soaking is only for the dried legumes: if every one of them is replaced by a
     * cooked or canned one the user has, the dish can be cooked today (council, phase 5).
     */
    private fun advanceCovered(recipe: Recipe, statusById: Map<String, Pair<LineStatus, List<Long>>>): Boolean {
        val ids = recipe.ingredients.filter { !it.optional }.map { it.ingredientId }.toSet()
        if (ids.any { it in RecipeRules.SOAK_OTHER }) return false
        val legumes = ids.filter { it in RecipeRules.SOAK_LEGUMES }
        return legumes.isNotEmpty() && legumes.all { statusById[it]?.first is LineStatus.Substituted }
    }

    private fun usesExcluded(r: Recipe, excluded: Set<String>): Boolean =
        r.ingredients.any { line ->
            line.ingredientId in excluded || catalog[line.ingredientId]?.parentId in excluded
        }

    /** One recipe for any number of servings; also used by the recipe detail screen. */
    fun evaluate(
        recipe: Recipe,
        servings: Int,
        inventory: List<InventoryItem>,
        settings: EngineSettings,
        history: List<CookRecord>,
        today: Long,
    ): Suggestion {
        val usable = inventory.filter {
            it.ref is IngredientRef.Catalog && InventoryRules.expiryState(it, today, settings.inventory).isUsable
        }
        val factor = servings.toDouble() / recipe.baseServings
        // Reasons are collected by kind and joined in a fixed order: what is short comes first,
        // because that is what the user most needs to know; good news comes after.
        val shortReasons = mutableListOf<String>()
        val unknownReasons = mutableListOf<String>()
        val substituteReasons = mutableListOf<String>()
        val expiringNames = mutableListOf<String>()
        val laterReasons = mutableListOf<String>()
        var score = 100
        var needsThawing = false
        val bonusItems = mutableSetOf<Long>()

        // Aggregate repeated ingredients (e.g. onion in two sections) before matching.
        val required = recipe.ingredients.filter { !it.optional }.groupBy { it.ingredientId }
        val aggregated: Map<String, AggregatedNeed> = required.mapValues { (id, lines) -> aggregate(id, lines, factor) }

        val lineResults = mutableListOf<LineResult>()
        val statusById = mutableMapOf<String, Pair<LineStatus, List<Long>>>()
        val needs = mutableListOf<IngredientNeed>()
        for ((id, need) in aggregated) {
            statusById[id] = match(id, need, usable, settings, recipe, factor, today).also { (status, items) ->
                // For a substitute, everything below works on the substitute's converted amount.
                val target = if (status is LineStatus.Substituted) substituteNeed(id, need, status.rule) else need
                needs += IngredientNeed(
                    (status as? LineStatus.Substituted)?.rule?.toIngredientId ?: id,
                    target.dimension,
                    if (target.presenceOnly || target.unconvertible) null else target.base,
                    status, items,
                )
                // Unknown amounts are allocated too: a frozen item of unknown amount still needs thawing.
                if (status == LineStatus.Enough || status is LineStatus.Substituted || status == LineStatus.Unknown) {
                    val allocation = allocate(id, target, usable.filter { it.id in items }, today, settings)
                    if (allocation.usesFreezer) needsThawing = true
                    for (a in allocation.parts) {
                        if (a.item.storage == StorageType.FREEZER || a.item.id in bonusItems) continue
                        val itemQty = a.itemBase ?: continue
                        if (a.amountBase < 0.5 * itemQty) continue
                        val state = InventoryRules.expiryState(a.item, today, settings.inventory)
                        val bonus = when (state) {
                            ExpiryState.LAST_DAY, ExpiryState.SOON -> 15
                            ExpiryState.WATCH -> 8
                            else -> 0
                        }
                        if (bonus > 0) {
                            score += bonus
                            bonusItems += a.item.id
                            expiringNames += name(id)
                        }
                    }
                }
            }
        }
        for (line in recipe.ingredients) {
            val need = scaled(line, factor)
            val (status, items) = if (line.optional) LineStatus.Optional to emptyList() else statusById.getValue(line.ingredientId)
            lineResults += LineResult(line, name(line.ingredientId), need, status, items)
        }

        // Count each ingredient once even if it appears in several sections.
        val perIngredient = aggregated.keys.map { id -> id to statusById.getValue(id).first }
        val roleOf = { id: String -> if (required.getValue(id).any { it.role == IngredientRole.MAIN }) IngredientRole.MAIN else IngredientRole.SUPPORTING }
        var problems = 0
        var unknown = 0
        var mainMissing = false
        for ((id, status) in perIngredient) {
            when (status) {
                is LineStatus.Short, LineStatus.Missing -> {
                    problems++
                    score -= if (roleOf(id) == IngredientRole.MAIN) 15 else 8
                    if (status == LineStatus.Missing && roleOf(id) == IngredientRole.MAIN) mainMissing = true
                }
                LineStatus.Unknown -> {
                    unknown++
                    score -= 3
                    unknownReasons += "مقدار ${name(id)} را بررسی کنید"
                }
                is LineStatus.Substituted -> {
                    score -= 5
                    substituteReasons += "به‌جای ${name(id)}: ${name(status.rule.toIngredientId)}"
                }
                else -> {}
            }
        }
        val status = when {
            problems == 0 && unknown == 0 -> RecipeStatus.READY
            problems == 0 -> RecipeStatus.PROBABLY
            problems <= 2 && !mainMissing -> RecipeStatus.PARTIAL
            else -> RecipeStatus.UNSUITABLE
        }
        if (status == RecipeStatus.PARTIAL) {
            val missing = perIngredient.filter { it.second is LineStatus.Short || it.second == LineStatus.Missing }
            shortReasons += "فقط " + missing.joinToString(" و ") { (id, s) ->
                val q = (s as? LineStatus.Short)?.missing
                if (q != null) "${q.format()} ${name(id)}" else name(id)
            } + " کم دارید"
        } else if (status == RecipeStatus.UNSUITABLE) {
            // «ثبت نشده», not «ندارید»: the user may simply not have recorded it.
            val absent = perIngredient.filter { it.second == LineStatus.Missing }.map { name(it.first) }
            val short = perIngredient.filter { it.second is LineStatus.Short }.map { name(it.first) }
            if (absent.isNotEmpty()) shortReasons += "${persianList(absent)} در موجودی ثبت نشده"
            if (short.isNotEmpty()) shortReasons += "${persianList(short)} کم است"
        }

        val t = settings.maxMinutes
        var exclusion: Exclusion? = null
        if (t != null) {
            val over = recipe.totalMinutes - t
            if (over > 0) {
                score -= 10
                laterReasons += "${PersianDigits.toPersian(over)} دقیقه بیشتر از وقت شما"
            }
            exclusion = when {
                recipe.advancePrepMinutes > 0 && !advanceCovered(recipe, statusById) -> Exclusion.ADVANCE_PREP
                recipe.totalMinutes > 1.5 * t -> Exclusion.TOO_LONG
                needsThawing -> Exclusion.NEEDS_THAWING
                else -> null
            }
        }
        if (history.any { it.recipeId == recipe.id && today - it.cookedEpochDay in 0..6 }) {
            score -= 10
            laterReasons += "این هفته پخته‌اید"
        }
        if (recipe.dishType in settings.preferredDishTypes) score += 5

        val names = expiringNames.distinct()
        val reasons = shortReasons + unknownReasons + substituteReasons +
            (if (names.isEmpty()) emptyList() else listOf("از ${persianList(names)} نزدیک انقضا استفاده می‌کند")) +
            laterReasons
        return Suggestion(recipe, servings, status, score, lineResults, reasons.distinct(), exclusion, needsThawing, names, needs)
    }

    // ---------------------------------------------------------------------------------------

    /**
     * [presenceOnly]: «به میزان لازم» lines, checked for presence only.
     * [unconvertible]: an amount whose unit cannot be compared with the inventory; treated as
     * «مقدار را بررسی کنید» rather than assumed enough. The content validator prevents this.
     */
    private class AggregatedNeed(
        val dimension: Dimension,
        val base: Double?,
        val presenceOnly: Boolean,
        val unconvertible: Boolean = false,
    )

    private fun dimensionOf(id: String): Dimension = catalog[id]?.dimension ?: Dimension.MASS
    private fun bridgeOf(id: String): UnitBridge = catalog[id]?.bridge ?: UnitBridge.NONE
    private fun name(id: String): String = catalog[id]?.nameFa ?: id

    /** Scaled amount of one line in its own unit; COUNT amounts round up to whole pieces. */
    fun scaled(line: RecipeIngredient, factor: Double): Quantity? {
        val q = line.baseQuantity ?: return null
        val amount = when (line.scaling) {
            Scaling.LINEAR -> q.amount * factor
            Scaling.SUBLINEAR -> q.amount * factor.pow(0.75)
            Scaling.FIXED -> q.amount
            Scaling.NONE -> return null
        }
        val rounded = if (q.unit == MeasureUnit.PIECE) ceil(amount - 1e-9) else amount
        return Quantity(rounded, q.unit)
    }

    private fun aggregate(id: String, lines: List<RecipeIngredient>, factor: Double): AggregatedNeed {
        val dim = dimensionOf(id)
        val parts = lines.mapNotNull { scaled(it, factor) }
        if (parts.isEmpty()) return AggregatedNeed(dim, null, presenceOnly = true)
        val total = parts.map { it.toBaseIn(dim, bridgeOf(id)) }
        // If a line cannot be converted to the ingredient's dimension, treat the need as presence only.
        if (total.any { it == null }) return AggregatedNeed(dim, null, presenceOnly = false, unconvertible = true)
        return AggregatedNeed(dim, total.sumOf { it!! }, presenceOnly = false)
    }

    private fun candidates(id: String, usable: List<InventoryItem>): List<InventoryItem> {
        val isGroup = catalog[id]?.isGroup == true
        return usable.filter { item ->
            val itemId = (item.ref as IngredientRef.Catalog).ingredientId
            itemId == id || (isGroup && catalog[itemId]?.parentId == id)
        }
    }

    private fun itemBase(item: InventoryItem, dim: Dimension, settings: EngineSettings, today: Long): Double? {
        val q = InventoryRules.effectiveQuantity(item, today, settings.inventory) ?: return null
        val itemId = (item.ref as IngredientRef.Catalog).ingredientId
        return q.toBaseIn(dim, bridgeOf(itemId))
    }

    private fun match(
        id: String,
        need: AggregatedNeed,
        usable: List<InventoryItem>,
        settings: EngineSettings,
        recipe: Recipe,
        factor: Double,
        today: Long,
    ): Pair<LineStatus, List<Long>> {
        if (id in settings.staples || catalog[id]?.parentId in settings.staples) return LineStatus.Staple to emptyList()
        val items = candidates(id, usable)
        val direct = check(need, items, settings, today)
        if (direct == LineStatus.Enough || direct == LineStatus.Unknown) return direct to orderForUse(items, today, settings).map { it.id }

        // Substitution: only a rule for this recipe or its dish type, and only if the substitute is enough.
        val rule = substitutions.firstOrNull {
            it.fromIngredientId == id && (it.recipeId == recipe.id || (it.recipeId == null && it.dishType == recipe.dishType))
        }
        if (rule != null) {
            val subItems = candidates(rule.toIngredientId, usable)
            val subNeed = substituteNeed(id, need, rule)
            // A substitute of unknown amount still counts (quick pick saves no amounts); the
            // «به‌جای» reason tells the user to check it.
            val subStatus = check(subNeed, subItems, settings, today)
            if (subStatus == LineStatus.Enough || subStatus == LineStatus.Unknown) {
                return LineStatus.Substituted(rule) to orderForUse(subItems, today, settings).map { it.id }
            }
        }
        return direct to orderForUse(items, today, settings).map { it.id }
    }

    private fun substituteNeed(id: String, need: AggregatedNeed, rule: Substitution) = AggregatedNeed(
        dimensionOf(rule.toIngredientId),
        need.base?.let { convertForSubstitute(it, id, rule) },
        need.presenceOnly,
        need.unconvertible,
    )

    private fun convertForSubstitute(base: Double, fromId: String, rule: Substitution): Double? {
        val from = Quantity(base / 1.0, baseUnit(dimensionOf(fromId)))
        val toDim = rule.toUnit?.dimension ?: dimensionOf(rule.toIngredientId)
        val converted = from.toBaseIn(toDim, bridgeOf(fromId)) ?: return null
        return converted * rule.ratio
    }

    private fun baseUnit(d: Dimension) = when (d) {
        Dimension.MASS -> MeasureUnit.GRAM
        Dimension.VOLUME -> MeasureUnit.MILLILITER
        Dimension.COUNT -> MeasureUnit.PIECE
    }

    private fun check(need: AggregatedNeed, items: List<InventoryItem>, settings: EngineSettings, today: Long): LineStatus {
        if (items.isEmpty()) return LineStatus.Missing
        if (need.unconvertible) return LineStatus.Unknown
        if (need.presenceOnly || need.base == null) return LineStatus.Enough
        var known = 0.0
        var anyUnknown = false
        for (item in items) {
            val b = itemBase(item, need.dimension, settings, today)
            if (b == null) anyUnknown = true else known += b
        }
        return when {
            known + 1e-9 >= need.base -> LineStatus.Enough
            anyUnknown -> LineStatus.Unknown
            else -> LineStatus.Short(Quantity(roundUpForDisplay(need.base - known, need.dimension), baseUnit(need.dimension)))
        }
    }

    private fun roundUpForDisplay(v: Double, d: Dimension) = if (d == Dimension.COUNT) ceil(v - 1e-9) else v

    /** Earliest expiry first; freezer items last, so thawing is needed only when unavoidable. */
    private fun orderForUse(items: List<InventoryItem>, today: Long, settings: EngineSettings): List<InventoryItem> =
        items.sortedWith(
            compareBy<InventoryItem> { it.storage == StorageType.FREEZER }
                .thenBy { it.expiryEpochDay ?: Long.MAX_VALUE }
                .thenBy { it.id },
        )

    class AllocationPart(val item: InventoryItem, val amountBase: Double, val itemBase: Double?)
    class Allocation(val parts: List<AllocationPart>, val usesFreezer: Boolean)

    private fun allocate(id: String, need: AggregatedNeed, items: List<InventoryItem>, today: Long, settings: EngineSettings): Allocation {
        val ordered = orderForUse(items, today, settings)
        if (need.base == null) {
            val first = ordered.firstOrNull() ?: return Allocation(emptyList(), false)
            return Allocation(listOf(AllocationPart(first, 0.0, null)), first.storage == StorageType.FREEZER)
        }
        var left = need.base
        val parts = mutableListOf<AllocationPart>()
        var freezer = false
        for (item in ordered) {
            if (left <= 1e-9) break
            val have = itemBase(item, need.dimension, settings, today)
            val take = if (have == null) left else minOf(have, left)
            parts += AllocationPart(item, take, have)
            if (item.storage == StorageType.FREEZER) freezer = true
            left -= take
        }
        return Allocation(parts, freezer)
    }

    companion object {
        const val MAX_SAME_TYPE = 2
        const val VARIETY_WINDOW = 6

        /** Status group first, then score, then name for a stable order. */
        val ORDER: Comparator<Suggestion> =
            compareBy<Suggestion> { it.status.ordinal }
                .thenByDescending { it.score }
                .thenBy { PersianCollation.sortKey(it.recipe.nameFa) }

        /** «الف»، «الف و ب»، «الف، ب و ج». */
        fun persianList(items: List<String>): String = when (items.size) {
            0 -> ""
            1 -> items[0]
            else -> items.dropLast(1).joinToString("، ") + " و " + items.last()
        }
    }
}
