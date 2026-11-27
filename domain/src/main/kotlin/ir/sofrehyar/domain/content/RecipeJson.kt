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

    private const val MEAT_CATEGORY = "cat.meat"
    private val ANIMAL_CATEGORIES = setOf("cat.meat", "cat.dairy")
    private val ANIMAL_EXTRA = setOf("ing.honey", "ing.butter", "ing.solid_oil")

    fun computedTags(r: Recipe, catalog: Map<String, Ingredient>): Set<String> {
        val required = r.ingredients.filter { !it.optional }
        val all = r.ingredients.mapNotNull { catalog[it.ingredientId] }
        val tags = mutableSetOf<String>()
        if (r.totalMinutes <= 30 && r.advancePrepMinutes == 0) tags += TAG_QUICK
        if (required.filter { it.role == IngredientRole.MAIN }.none { catalog[it.ingredientId]?.costTier == CostTier.EXPENSIVE }) {
            tags += TAG_ECONOMICAL
        }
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
            if (r.steps.size < 2) errors += "$p: at least two steps"
            if (r.ingredients.none { it.role == IngredientRole.MAIN && !it.optional }) errors += "$p: no required MAIN ingredient"
            val handTags = r.tags intersect COMPUTED
            if (handTags.isNotEmpty()) errors += "$p: tags ${handTags.joinToString()} are computed, not written by hand"
            val texts = listOf(r.nameFa, r.summary, r.tips.orEmpty()) + r.steps.map { it.text } + r.ingredients.mapNotNull { it.note }
            for (t in texts) {
                if (arabic.containsMatchIn(t)) errors += "$p: Arabic ي/ك/ى/ة in «${t.take(30)}»"
                BANNED_WORDS.firstOrNull { it in t }?.let { errors += "$p: health/diet claim «$it» is not allowed" }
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
