package ir.sofrehyar.domain.cooking

import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.model.RecipeIngredient
import ir.sofrehyar.domain.model.Scaling

object LargePotAmounts {
    val supportedServings = 20..200
    private val potAdjustments = setOf("ing.water", "ing.dried_lime")

    fun parseServings(input: String): Int? {
        val digits = PersianDigits.toLatin(input.trim())
        if (digits.length !in 1..3 || digits.any { it !in '0'..'9' }) return null
        return digits.toIntOrNull()?.takeIf { it in supportedServings }
    }

    /** Starting quantities for measured ingredients whose recipe marks them as proportional. */
    fun estimate(ingredient: RecipeIngredient, baseServings: Int, servings: Int): Pair<Quantity, Quantity?>? {
        require(baseServings > 0 && servings in supportedServings)
        if (ingredient.scaling != Scaling.LINEAR || ingredient.ingredientId in potAdjustments) return null
        val base = ingredient.baseQuantity ?: return null
        val factor = servings.toDouble() / baseServings
        return base.copy(amount = base.amount * factor) to
            ingredient.quantityMax?.let { base.copy(amount = it * factor) }
    }
}
