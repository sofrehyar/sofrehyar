package ir.sofrehyar.domain.model

import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity

enum class AmountType { EXACT, RANGE, TO_TASTE }

/**
 * How an amount changes with the number of servings.
 * LINEAR: proportional. SUBLINEAR: grows slower than servings (spices, oil for frying in one pan).
 * FIXED: the same for any servings (saffron bloom, oil for the pot bottom). NONE: no amount.
 */
enum class Scaling { LINEAR, SUBLINEAR, FIXED, NONE }

enum class IngredientRole { MAIN, SUPPORTING }

/** «پیش‌نویس» until the owner has cooked it; «پخت‌آزموده» only after a real cook test. */
enum class ReviewLevel(val faLabel: String) {
    DRAFT("پیش‌نویس؛ هنوز آزمایش نشده"),
    /** Shippable without a cook test; the label says so plainly (council, phase 5). */
    TEXT_REVIEWED("دستور رایج خانگی؛ هنوز در آشپزخانهٔ ما آزمایش نشده"),
    COOK_TESTED("پخت‌آزموده"),
}

enum class Difficulty(val faName: String) { EASY("ساده"), MEDIUM("متوسط"), HARD("پرزحمت") }

data class RecipeIngredient(
    /** A catalog ingredient or a group such as «grp.stew_meat». */
    val ingredientId: String,
    val amountType: AmountType,
    val quantity: Double? = null,
    val quantityMax: Double? = null,
    val unit: MeasureUnit? = null,
    val scaling: Scaling = Scaling.LINEAR,
    val optional: Boolean = false,
    val role: IngredientRole = IngredientRole.SUPPORTING,
    val section: String? = null,
    val note: String? = null,
) {
    /** The amount checked against the inventory: the lower bound of a range. */
    val baseQuantity: Quantity?
        get() = if (amountType == AmountType.TO_TASTE || quantity == null || unit == null) null else Quantity(quantity, unit)
}

data class RecipeStep(val text: String, val timerSeconds: Int? = null)

data class Recipe(
    val id: String,
    val nameFa: String,
    val summary: String,
    val baseServings: Int,
    val prepMinutes: Int,
    val cookMinutes: Int,
    val passiveMinutes: Int = 0,
    val advancePrepMinutes: Int = 0,
    val difficulty: Difficulty = Difficulty.EASY,
    val dishType: String,
    val tags: Set<String> = emptySet(),
    val ingredients: List<RecipeIngredient>,
    val steps: List<RecipeStep>,
    val tips: String? = null,
    val source: RecipeSource = RecipeSource.APP,
    val contributorName: String? = null,
    val reviewLevel: ReviewLevel = ReviewLevel.DRAFT,
    val imageAsset: String? = null,
    val imageIllustrative: Boolean = false,
    val isRetired: Boolean = false,
) {
    /** Active plus passive time; advance preparation (soaking) is reported separately. */
    val totalMinutes: Int get() = prepMinutes + cookMinutes + passiveMinutes
}

/** «اگر X ندارید، Y هم می‌شود» — only for a given recipe or dish type, never globally. */
data class Substitution(
    val fromIngredientId: String,
    val toIngredientId: String,
    val ratio: Double = 1.0,
    val toUnit: MeasureUnit? = null,
    val recipeId: String? = null,
    val dishType: String? = null,
    val effectNote: String,
)
