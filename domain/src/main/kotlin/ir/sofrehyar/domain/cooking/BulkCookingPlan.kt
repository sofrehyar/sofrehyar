package ir.sofrehyar.domain.cooking

import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.model.RecipeIngredient

/** A whole number of independent batches of the original recipe. */
class BulkCookingPlan(val requestedServings: Int, val servingsPerBatch: Int) {
    init {
        require(requestedServings in supportedServings)
        require(servingsPerBatch > 0)
    }

    val batches = (requestedServings - 1) / servingsPerBatch + 1
    val plannedServings = batches * servingsPerBatch
    val extraServings = plannedServings - requestedServings

    data class Amount(val minimum: Quantity, val maximum: Quantity?) {
        fun format(): String = maximum?.let { "${minimum.format()} تا ${it.format()}" } ?: minimum.format()
    }

    fun perBatch(ingredient: RecipeIngredient): Amount? = amount(ingredient, 1)

    // Each batch uses its own fixed amounts and sublinear amounts from the base recipe.
    fun total(ingredient: RecipeIngredient): Amount? = amount(ingredient, batches)

    private fun amount(ingredient: RecipeIngredient, multiplier: Int): Amount? {
        val base = ingredient.baseQuantity ?: return null
        return Amount(
            base.copy(amount = base.amount * multiplier),
            ingredient.quantityMax?.let { base.copy(amount = it * multiplier) },
        )
    }

    companion object {
        val supportedServings = 20..200

        fun parseServings(input: String): Int? {
            val digits = PersianDigits.toLatin(input.trim())
            if (digits.length !in 1..3 || digits.any { it !in '0'..'9' }) return null
            return digits.toIntOrNull()?.takeIf { it in supportedServings }
        }
    }
}
