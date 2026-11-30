package ir.sofrehyar.domain.nutrition

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.core.common.UnitBridge
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.recommend.LineResult
import ir.sofrehyar.domain.recommend.LineStatus
import ir.sofrehyar.domain.recommend.Suggestion

data class NutrientAmounts(
    val kcal: Double,
    val protein: Double,
    val fat: Double,
    val carbohydrates: Double,
    val fiber: Double?,
    val saturatedFat: Double?,
) {
    internal operator fun plus(other: NutrientAmounts) = NutrientAmounts(
        kcal + other.kcal,
        protein + other.protein,
        fat + other.fat,
        carbohydrates + other.carbohydrates,
        if (fiber != null && other.fiber != null) fiber + other.fiber else null,
        if (saturatedFat != null && other.saturatedFat != null) saturatedFat + other.saturatedFat else null,
    )

    internal operator fun times(factor: Double) = NutrientAmounts(
        kcal * factor,
        protein * factor,
        fat * factor,
        carbohydrates * factor,
        fiber?.times(factor),
        saturatedFat?.times(factor),
    )
}

data class NutritionEstimate(val total: NutrientAmounts, val servings: Int) {
    val portion: NutrientAmounts get() = total * (1.0 / servings)
}

object Nutrition {
    // These optional-to-taste seasonings are excluded from the estimate and disclosed in the UI.
    private val unmeasuredSeasonings = setOf(
        "ing.salt", "ing.black_pepper", "ing.turmeric", "ing.mint_dried",
        "ing.saffron", "ing.cinnamon", "ing.dried_fenugreek", "ing.red_pepper", "ing.cumin", "ing.sumac",
    )
    private val zero = NutrientAmounts(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)

    fun groupOptions(
        suggestion: Suggestion,
        catalog: Map<String, Ingredient>,
    ): Map<Ingredient, List<Ingredient>> =
        suggestion.lines.asSequence()
            .filter { !it.ingredient.optional }
            .mapNotNull { catalog[nutritionIngredientId(it)]?.takeIf(Ingredient::isGroup) }
            .distinctBy { it.id }
            .associateWith { group -> catalog.values.filter { isValidGroupChoice(group.id, it) }.sortedBy { it.nameFa } }

    fun estimate(
        suggestion: Suggestion,
        catalog: Map<String, Ingredient>,
        groupChoices: Map<String, String> = emptyMap(),
    ): NutritionEstimate? {
        var total = zero
        var covered = false
        for (line in suggestion.lines) {
            if (line.ingredient.optional) continue
            val originalId = line.ingredient.ingredientId
            val substitution = (line.status as? LineStatus.Substituted)?.rule
            val specifiedId = nutritionIngredientId(line)
            val group = catalog[specifiedId]?.takeIf(Ingredient::isGroup)
            val id = if (group == null) specifiedId else {
                val selected = catalog[groupChoices[group.id]] ?: return null
                if (!isValidGroupChoice(group.id, selected)) return null
                selected.id
            }
            if (substitution == null && id == "ing.water") continue
            if (substitution == null && line.need == null && id in unmeasuredSeasonings) continue
            val reference = NutrientReference.ingredients[id]?.nutrients ?: return null
            val amount = line.need ?: return null
            val originalBridge = catalog[originalId]?.bridge ?: UnitBridge.NONE
            val targetBridge = catalog[id]?.bridge ?: UnitBridge.NONE
            val grams = if (substitution == null) {
                amount.toBaseIn(Dimension.MASS, targetBridge)
            } else {
                val target = substitution.toUnit ?: when (catalog[id]?.dimension) {
                    Dimension.VOLUME -> MeasureUnit.MILLILITER
                    Dimension.COUNT -> MeasureUnit.PIECE
                    else -> MeasureUnit.GRAM
                }
                val converted = amount.convertTo(target, originalBridge) ?: return null
                Quantity(converted.amount * substitution.ratio, target).toBaseIn(Dimension.MASS, targetBridge)
            } ?: return null
            total += reference * (grams / 100.0)
            covered = true
        }
        return if (covered && suggestion.servings > 0) NutritionEstimate(total, suggestion.servings) else null
    }

    private fun nutritionIngredientId(line: LineResult): String =
        (line.status as? LineStatus.Substituted)?.rule?.toIngredientId ?: line.ingredient.ingredientId

    private fun isValidGroupChoice(groupId: String, ingredient: Ingredient): Boolean =
        ingredient.parentId == groupId && !ingredient.isRetired && ingredient.id in NutrientReference.ingredients
}
