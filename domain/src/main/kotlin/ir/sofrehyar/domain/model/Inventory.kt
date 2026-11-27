package ir.sofrehyar.domain.model

import ir.sofrehyar.core.common.Quantity

/** An inventory item refers to exactly one of a catalog ingredient or a custom one. */
sealed interface IngredientRef {
    data class Catalog(val ingredientId: String) : IngredientRef
    data class Custom(val customId: Long) : IngredientRef
}

/**
 * One line of the user's inventory. All dates are epochDay values entered by the user;
 * the app never computes or guesses an expiry date. A null [quantity] means «نامشخص».
 */
data class InventoryItem(
    val id: Long = 0,
    val ref: IngredientRef,
    val quantity: Quantity?,
    val storage: StorageType,
    val purchaseEpochDay: Long? = null,
    val expiryEpochDay: Long? = null,
    val openedEpochDay: Long? = null,
    val lastConfirmedEpochDay: Long,
    val imagePath: String? = null,
    val note: String? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

/** User settings that inventory rules read; defaults match the phase 1 report. */
data class InventorySettings(
    /** W: days before expiry that count as «نزدیک انقضا». */
    val warnDays: Int = 3,
    /** N: days without confirmation after which an item's quantity counts as unknown. */
    val staleDays: Int = 14,
) {
    init {
        require(warnDays in 1..30) { "warnDays out of range: $warnDays" }
        require(staleDays in 3..90) { "staleDays out of range: $staleDays" }
    }
}
