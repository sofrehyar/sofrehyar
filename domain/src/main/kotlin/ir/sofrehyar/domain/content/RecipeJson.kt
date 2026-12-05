package ir.sofrehyar.domain.content

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.JsonException
import ir.sofrehyar.core.common.JsonReader
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.model.AmountType
import ir.sofrehyar.domain.model.CostTier
import ir.sofrehyar.domain.model.Difficulty
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientRole
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.model.RecipeIngredient
import ir.sofrehyar.domain.model.RecipeStep
import ir.sofrehyar.domain.model.ReviewLevel
import ir.sofrehyar.domain.model.Scaling
import ir.sofrehyar.domain.model.Substitution

data class RecipeBundle(
    val contentVersion: Int,
    val recipes: List<Recipe>,
    val substitutions: List<Substitution>,
)

/**
 * Reads content/recipes.json. Unknown fields are errors. Tags «سریع», «اقتصادی», «گیاهی» and
 * «بدون منشأ حیوانی» are never written by hand: [RecipeRules.computedTags] derives them.
 */
object RecipeJson {
    private val RECIPE_FIELDS = setOf(
        "id", "nameFa", "summary", "servings", "prepMinutes", "cookMinutes", "passiveMinutes", "advancePrepMinutes",
        "difficulty", "dishType", "tags", "ingredients", "steps", "tips", "reviewLevel", "image", "imageIllustrative",
    )
    private val LINE_FIELDS = setOf("id", "q", "qMax", "unit", "scaling", "optional", "role", "section", "note")
    private val STEP_FIELDS = setOf("text", "timerMinutes")
    private val SUB_FIELDS = setOf("from", "to", "ratio", "toUnit", "recipe", "dishType", "note")

    fun parse(text: String): RecipeBundle {
        val root = JsonReader.root(text)
        val recipes = root.objects("recipes").map { o ->
            check(o, RECIPE_FIELDS, "recipe")
            val id = o.string("id")
            Recipe(
                id = id,
                nameFa = o.string("nameFa"),
                summary = o.string("summary"),
                baseServings = o.int("servings"),
                prepMinutes = o.int("prepMinutes"),
                cookMinutes = o.int("cookMinutes"),
                passiveMinutes = if (o.has("passiveMinutes")) o.int("passiveMinutes") else 0,
                advancePrepMinutes = if (o.has("advancePrepMinutes")) o.int("advancePrepMinutes") else 0,
                difficulty = enumOf(o.stringOrNull("difficulty") ?: "EASY", "$id.difficulty"),
                dishType = o.string("dishType"),
                tags = o.strings("tags").toSet(),
                ingredients = o.objects("ingredients").map { l -> line(l, id) },
                steps = o.objects("steps").map { st ->
                    check(st, STEP_FIELDS, "step")
                    RecipeStep(st.string("text"), if (st.has("timerMinutes")) st.int("timerMinutes") * 60 else null)
                },
                tips = o.stringOrNull("tips"),
                reviewLevel = enumOf(o.stringOrNull("reviewLevel") ?: "DRAFT", "$id.reviewLevel"),
                imageAsset = o.stringOrNull("image"),
                imageIllustrative = o.boolean("imageIllustrative", false),
            )
        }
        val subs = if (root.has("substitutions")) {
            root.objects("substitutions").map { s ->
                check(s, SUB_FIELDS, "substitution")
                Substitution(
                    fromIngredientId = s.string("from"),
                    toIngredientId = s.string("to"),
                    ratio = s.doubleOrNull("ratio") ?: 1.0,
                    toUnit = s.stringOrNull("toUnit")?.let { MeasureUnit.fromCode(it) ?: throw JsonException("unknown unit $it") },
                    recipeId = s.stringOrNull("recipe"),
                    dishType = s.stringOrNull("dishType"),
                    effectNote = s.string("note"),
                )
            }
        } else {
            emptyList()
        }
        return RecipeBundle(root.int("contentVersion"), recipes, subs)
    }

    private fun line(l: JsonReader, recipeId: String): RecipeIngredient {
        check(l, LINE_FIELDS, "ingredient line")
        val q = l.doubleOrNull("q")
        val qMax = l.doubleOrNull("qMax")
        val unit = l.stringOrNull("unit")?.let { MeasureUnit.fromCode(it) ?: throw JsonException("$recipeId: unknown unit $it") }
        return RecipeIngredient(
            ingredientId = l.string("id"),
            amountType = when {
                q == null -> AmountType.TO_TASTE
                qMax != null -> AmountType.RANGE
                else -> AmountType.EXACT
            },
            quantity = q,
            quantityMax = qMax,
            unit = unit,
            scaling = enumOf(l.stringOrNull("scaling") ?: "LINEAR", "$recipeId.scaling"),
            optional = l.boolean("optional", false),
            role = enumOf(l.stringOrNull("role") ?: "SUPPORTING", "$recipeId.role"),
            section = l.stringOrNull("section"),
            note = l.stringOrNull("note"),
        )
    }

    private fun check(r: JsonReader, allowed: Set<String>, what: String) {
        val extra = r.fieldNames - allowed
        if (extra.isNotEmpty()) throw JsonException("unknown $what field(s): ${extra.joinToString()}")
    }

    private inline fun <reified E : Enum<E>> enumOf(value: String, where: String): E =
        enumValues<E>().firstOrNull { it.name == value } ?: throw JsonException("$where: unknown value $value")
}

object RecipeRules {
    const val TAG_QUICK = "سریع"
    const val TAG_ECONOMICAL = "اقتصادی"
    const val TAG_VEGETARIAN = "گیاهی"
    const val TAG_NO_ANIMAL = "بدون منشأ حیوانی"
    val COMPUTED = setOf(TAG_QUICK, TAG_ECONOMICAL, TAG_VEGETARIAN, TAG_NO_ANIMAL)

    /** Words that make health or diet claims the app must not make (council resolution). */
    val BANNED_WORDS = listOf("رژیمی", "لاغری", "لاغر کننده", "کم‌کالری", "چربی‌سوز", "سم‌زدایی", "درمان", "شفا", "دیابت", "فشار خون", "کاهش وزن")

    /** The only dish types a recipe may use; filters and variety rules depend on them. */
    val DISH_TYPES = listOf(
        "خورش", "پلو", "خوراک", "آش", "سوپ", "سالاد", "پیش‌غذا", "غذای تخم‌مرغی",
        "کتلت و کوفته", "کوکو", "دمی", "ماکارونی", "صبحانه و شام سبک",
    )

    /**
     * Release gate (council, phase 5): a release build never shows a DRAFT recipe. Debug builds
     * show them, labelled, so the owner and testers can try them.
     */
    fun shippable(bundle: RecipeBundle, includeDrafts: Boolean): RecipeBundle =
        if (includeDrafts) bundle
        else {
            val kept = bundle.recipes.filter { it.reviewLevel != ReviewLevel.DRAFT }
            val ids = kept.map { it.id }.toSet()
            bundle.copy(recipes = kept, substitutions = bundle.substitutions.filter { it.recipeId == null || it.recipeId in ids })
        }

    /** Allergen groups shown on every recipe (council: unflagged allergens never ship). */
    enum class Allergen(val faName: String) { EGG("تخم‌مرغ"), DAIRY("لبنیات"), NUTS("مغزها"), GLUTEN("گندم و گلوتن"), FISH("ماهی"), SHELLFISH("میگو"), SESAME("کنجد"),
        /** Fava beans: dangerous for people with G6PD deficiency, which is common in Iran. */
        FAVA("باقلا (برای مبتلایان به فاویسم خطرناک است)") }

    private val ALLERGEN_IDS: Map<String, Allergen> = buildMap {
        listOf("ing.egg", "ing.mayonnaise").forEach { put(it, Allergen.EGG) }
        listOf("ing.flour", "ing.baguette", "ing.pasta", "ing.ash_noodle", "ing.bulgur", "ing.lavash", "ing.barbari", "ing.sangak", "ing.toast_bread",
            "ing.breadcrumbs", "ing.barley", "ing.wheat_whole", "ing.rice_noodle", "ing.taftoon", "ing.oat").forEach { put(it, Allergen.GLUTEN) }
        listOf("ing.tuna_can").forEach { put(it, Allergen.FISH) }
        put("ing.shrimp", Allergen.SHELLFISH)
        listOf("ing.sesame", "ing.tahini").forEach { put(it, Allergen.SESAME) }
        listOf("ing.fava_fresh", "ing.fava_dried").forEach { put(it, Allergen.FAVA) }
    }

    fun allergens(r: Recipe, catalog: Map<String, Ingredient>): Set<Allergen> = r.ingredients.mapNotNull { line ->
        val ing = catalog[line.ingredientId] ?: return@mapNotNull null
        ALLERGEN_IDS[ing.id] ?: when {
            ing.categoryId == "cat.dairy" -> Allergen.DAIRY
            ing.categoryId == "cat.nut" -> Allergen.NUTS
            ing.id == "grp.fish" || ing.parentId == "grp.fish" -> Allergen.FISH
            else -> null
        }
    }.toSet()

    /** Words that show a step tells the cook when meat, chicken, fish or egg is done. */
    private val DONENESS = Regex("کاملاً (بپز|پخت|ببند|سفید)|مغز[^.؛]{0,20}(بپزد|پخته)|صورتی")
    private val NEEDS_DONENESS_CATEGORY = "cat.meat"

    /** Whole words only: «شفا» must not catch «شفاف». */
    private fun bannedRegex(w: String) = Regex("(?<![\\u0600-\\u06FF\\u200c])" + Regex.escape(w) + "(?![\\u0600-\\u06FF])")

    private const val MEAT_CATEGORY = "cat.meat"
    private val DRIED_BEANS = setOf("ing.red_bean", "ing.pinto_bean", "ing.white_bean", "ing.fava_dried", "ing.chickpea", "grp.beans")

    /** Dried legumes whose soaking a cooked/canned substitute makes unnecessary. */
    val SOAK_LEGUMES = setOf("ing.red_bean", "ing.pinto_bean", "ing.white_bean", "ing.chickpea", "grp.beans")

    /** Advance prep that no substitute removes (soaked wheat, dried shallot, dried fava). */
    val SOAK_OTHER = setOf("ing.wheat_whole", "ing.shallot", "ing.fava_dried")

    /** Same dish type and ≥80% the same required ingredients: likely a duplicate. */
    fun nearDuplicates(recipes: List<Recipe>): List<Pair<String, String>> {
        val sets = recipes.associate { r -> r.id to r.ingredients.filter { !it.optional && it.amountType != AmountType.TO_TASTE }.map { it.ingredientId }.toSet() }
        val out = mutableListOf<Pair<String, String>>()
        for ((i, a) in recipes.withIndex()) for (b in recipes.drop(i + 1)) {
            if (a.dishType != b.dishType) continue
            val x = sets.getValue(a.id); val y = sets.getValue(b.id)
            if (x.isEmpty() || y.isEmpty()) continue
            if ((x intersect y).size.toDouble() / (x union y).size >= 0.8) out += a.id to b.id
        }
        return out
    }

    private val ANIMAL_CATEGORIES = setOf("cat.meat", "cat.dairy")
    private val ANIMAL_EXTRA = setOf("ing.honey", "ing.butter", "ing.solid_oil")

    fun computedTags(r: Recipe, catalog: Map<String, Ingredient>): Set<String> {
        val required = r.ingredients.filter { !it.optional }
        val all = r.ingredients.mapNotNull { catalog[it.ingredientId] }
        val tags = mutableSetOf<String>()
        if (r.totalMinutes <= 30 && r.advancePrepMinutes == 0) tags += TAG_QUICK
        val hasAffordableMain = required.any {
            it.role == IngredientRole.MAIN && catalog[it.ingredientId]?.costTier == CostTier.CHEAP
        }
        val hasOnlyKnownAffordableRequirements = required.all {
            catalog[it.ingredientId]?.costTier in setOf(CostTier.CHEAP, CostTier.MEDIUM)
        }
        if (hasAffordableMain && hasOnlyKnownAffordableRequirements) tags += TAG_ECONOMICAL
        if (all.none { it.categoryId == MEAT_CATEGORY }) tags += TAG_VEGETARIAN
        if (all.none { it.categoryId in ANIMAL_CATEGORIES || it.id in ANIMAL_EXTRA }) tags += TAG_NO_ANIMAL
        return tags
    }

    /** The same checks run in CI on the content file; the build fails on any error. */
    fun validate(bundle: RecipeBundle, catalog: Map<String, Ingredient>): List<String> {
        val errors = mutableListOf<String>()
        val ids = bundle.recipes.groupBy { it.id }
        ids.filter { it.value.size > 1 }.keys.forEach { errors += "duplicate recipe $it" }
        val arabic = Regex("[يكىة]")
        for (r in bundle.recipes) {
            val p = r.id
            if (!Regex("^rec\\.[a-z0-9_]+$").matches(r.id)) errors += "$p: id must look like rec.name"
            if (r.baseServings !in 1..12) errors += "$p: servings out of range"
            if (r.prepMinutes < 0 || r.cookMinutes < 0 || r.passiveMinutes < 0 || r.advancePrepMinutes < 0) errors += "$p: negative time"
            if (r.totalMinutes <= 0) errors += "$p: total time is zero"
            if (r.steps.size !in 3..12) errors += "$p: 3 to 12 steps"
            if (r.dishType !in DISH_TYPES) errors += "$p: dish type «${r.dishType}» is not one of ${DISH_TYPES.joinToString("، ")}"
            if (r.prepMinutes + r.cookMinutes !in 5..240) errors += "$p: prep + cook must be 5–240 minutes"
            // Food-safety lint (council, phase 5). These dishes never ship without the cue.
            val all = (r.steps.map { it.text } + r.tips.orEmpty()).joinToString(" ")
            val used = r.ingredients.mapNotNull { catalog[it.ingredientId] }
            if (used.any { it.categoryId == NEEDS_DONENESS_CATEGORY && it.id != "ing.tuna_can" && it.id != "ing.sausage" } && !DONENESS.containsMatchIn(all)) {
                errors += "$p: meat, chicken or fish without a doneness cue («کاملاً بپزد», «مغزش پخته»...)"
            }
            if (used.any { it.id in DRIED_BEANS || it.parentId == "grp.beans" } && "خیس" !in all) {
                errors += "$p: dried beans need soaking («خیس») and a full boil"
            }
            if (used.any { it.id == "ing.kashk" || it.id == "ing.qurut" } && !Regex("بجوش|جوشانده|بجوشد").containsMatchIn(all)) {
                errors += "$p: kashk must be boiled"
            }
            if ("زودپز" in all && "فشار" !in all) errors += "$p: pressure cooker step without a pressure safety note"
            if (r.ingredients.none { it.role == IngredientRole.MAIN && !it.optional }) errors += "$p: no required MAIN ingredient"
            val handTags = r.tags intersect COMPUTED
            if (handTags.isNotEmpty()) errors += "$p: tags ${handTags.joinToString()} are computed, not written by hand"
            val texts = listOf(r.nameFa, r.summary, r.tips.orEmpty()) + r.steps.map { it.text } + r.ingredients.mapNotNull { it.note }
            for (t in texts) {
                if (arabic.containsMatchIn(t)) errors += "$p: Arabic ي/ك/ى/ة in «${t.take(30)}»"
                BANNED_WORDS.firstOrNull { w -> bannedRegex(w).containsMatchIn(t) }?.let { errors += "$p: health/diet claim «$it» is not allowed" }
                if (t != t.trim() || "  " in t) errors += "$p: stray spaces in «${t.take(30)}»"
            }
            if (r.steps.any { it.text.isBlank() }) errors += "$p: empty step"
            for (line in r.ingredients) {
                val ing = catalog[line.ingredientId]
                if (ing == null) { errors += "$p: unknown ingredient ${line.ingredientId}"; continue }
                if (ing.isRetired) errors += "$p: retired ingredient ${line.ingredientId}"
                when (line.amountType) {
                    AmountType.TO_TASTE -> if (line.unit != null) errors += "$p/${line.ingredientId}: unit without amount"
                    AmountType.EXACT, AmountType.RANGE -> {
                        val q = line.quantity!!
                        val unit = line.unit
                        if (unit == null) errors += "$p/${line.ingredientId}: amount without unit"
                        if (q <= 0) errors += "$p/${line.ingredientId}: amount must be positive"
                        if (line.quantityMax != null && line.quantityMax <= q) errors += "$p/${line.ingredientId}: qMax must exceed q"
                        if (unit != null && q > 0 && Quantity(q, unit).toBaseIn(ing.dimension, ing.bridge) == null) {
                            errors += "$p/${line.ingredientId}: unit ${unit.code} cannot be compared with ${ing.dimension} (add a catalog bridge or use another unit)"
                        }
                        if (ing.dimension == Dimension.COUNT && unit == MeasureUnit.PIECE && q % 0.5 != 0.0) {
                            errors += "$p/${line.ingredientId}: piece counts in halves only"
                        }
                    }
                }
            }
        }
        bundle.recipes.groupBy { it.nameFa }.filter { it.value.size > 1 }.keys.forEach { errors += "duplicate recipe name «$it»" }
        nearDuplicates(bundle.recipes).forEach { (a, b) -> errors += "$a and $b look like the same dish (same type, ≥80% same ingredients)" }
        for (s in bundle.substitutions) {
            if (catalog[s.fromIngredientId] == null) errors += "substitution from unknown ${s.fromIngredientId}"
            if (catalog[s.toIngredientId] == null) errors += "substitution to unknown ${s.toIngredientId}"
            if (s.recipeId == null && s.dishType == null) errors += "substitution ${s.fromIngredientId}→${s.toIngredientId} must be limited to a recipe or dish type"
            if (s.recipeId != null && s.recipeId !in ids) errors += "substitution for unknown recipe ${s.recipeId}"
            if (s.ratio <= 0) errors += "substitution ratio must be positive"
        }
        return errors
    }
}
