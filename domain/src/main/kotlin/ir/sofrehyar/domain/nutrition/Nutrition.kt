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

enum class NutritionGapReason { GROUP_CHOICE, MISSING_REFERENCE, MISSING_AMOUNT, MISSING_MASS_CONVERSION }

data class NutritionGap(val ingredientId: String, val reason: NutritionGapReason)

data class NutritionEstimate(
    val total: NutrientAmounts,
    val servings: Int,
    val missingIngredients: List<NutritionGap> = emptyList(),
) {
    val portion: NutrientAmounts get() = total * (1.0 / servings)
    val isComplete: Boolean get() = missingIngredients.isEmpty()
}

data class NutritionAssessment(
    val estimate: NutritionEstimate?,
    val missingIngredients: List<NutritionGap>,
)

object Nutrition {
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
    ): NutritionEstimate? = assess(suggestion, catalog, groupChoices).estimate

    fun assess(
        suggestion: Suggestion,
        catalog: Map<String, Ingredient>,
        groupChoices: Map<String, String> = emptyMap(),
    ): NutritionAssessment {
        var total = zero
        var covered = false
        val gaps = linkedSetOf<NutritionGap>()
        for (line in suggestion.lines) {
            if (line.ingredient.optional) continue
            val originalId = line.ingredient.ingredientId
            val substitution = (line.status as? LineStatus.Substituted)?.rule
            val specifiedId = nutritionIngredientId(line)
            val group = catalog[specifiedId]?.takeIf(Ingredient::isGroup)
            val id = if (group == null) specifiedId else {
                val selected = catalog[groupChoices[group.id]]
                if (selected == null || !isValidGroupChoice(group.id, selected)) {
                    val hasOptions = catalog.values.any { isValidGroupChoice(group.id, it) }
                    val reason = if (hasOptions) NutritionGapReason.GROUP_CHOICE else NutritionGapReason.MISSING_REFERENCE
                    gaps += NutritionGap(group.id, reason)
                    continue
                }
                selected.id
            }
            // The displayed nutrients exclude sodium and water; their amounts do not affect these totals.
            if (id == "ing.water" || id == "ing.salt") continue
            val reference = NutrientReference.ingredients[id]
            if (reference == null) {
                gaps += NutritionGap(id, NutritionGapReason.MISSING_REFERENCE)
                continue
            }
            val amount = line.need
            if (amount == null) {
                gaps += NutritionGap(id, NutritionGapReason.MISSING_AMOUNT)
                continue
            }
            val originalBridge = catalog[originalId]?.bridge ?: UnitBridge.NONE
            val catalogBridge = catalog[id]?.bridge ?: UnitBridge.NONE
            val targetBridge = UnitBridge(
                gramsPerPiece = catalogBridge.gramsPerPiece ?: reference.gramsPerPiece,
                gramsPerMl = catalogBridge.gramsPerMl ?: reference.gramsPerMl,
            )
            val grams = if (substitution == null) {
                amount.toBaseIn(Dimension.MASS, targetBridge)
            } else {
                val target = substitution.toUnit ?: when (catalog[id]?.dimension) {
                    Dimension.VOLUME -> MeasureUnit.MILLILITER
                    Dimension.COUNT -> MeasureUnit.PIECE
                    else -> MeasureUnit.GRAM
                }
                amount.convertTo(target, originalBridge)?.let {
                    Quantity(it.amount * substitution.ratio, target).toBaseIn(Dimension.MASS, targetBridge)
                }
            }
            if (grams == null || !grams.isFinite()) {
                gaps += NutritionGap(id, NutritionGapReason.MISSING_MASS_CONVERSION)
                continue
            }
            total += reference.nutrients * (grams / 100.0)
            covered = true
        }
        val missing = gaps.toList()
        val estimate = if (covered && suggestion.servings > 0) NutritionEstimate(total, suggestion.servings, missing) else null
        return NutritionAssessment(estimate, missing)
    }

    private fun nutritionIngredientId(line: LineResult): String =
        (line.status as? LineStatus.Substituted)?.rule?.toIngredientId ?: line.ingredient.ingredientId

    private fun isValidGroupChoice(groupId: String, ingredient: Ingredient): Boolean =
        ingredient.parentId == groupId && !ingredient.isRetired && ingredient.id in NutrientReference.ingredients
}
