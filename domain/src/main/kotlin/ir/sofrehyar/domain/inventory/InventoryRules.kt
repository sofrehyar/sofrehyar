package ir.sofrehyar.domain.inventory

import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.model.IngredientCategory
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.InventorySettings
import ir.sofrehyar.domain.model.StorageType

/**
 * The single definition of expiry buckets. The expiring screen, notifications and the
 * recommendation engine all read from here so they can never disagree.
 */
enum class ExpiryState {
    /** No date entered. */
    NO_DATE,

    /** Expiry date is before today: excluded from matching, offered for removal. */
    EXPIRED,

    /** Expires today: still usable, labelled «امروز آخرین روز». */
    LAST_DAY,

    /** Within W days. */
    SOON,

    /** Within 2W days. */
    WATCH,

    /** Further away. */
    FINE,
    ;

    val isUsable: Boolean get() = this != EXPIRED
}

/** What the recommendation engine may assume about one inventory item. */
sealed interface Availability {
    /** Expired: must not be used at all (spec test 15). */
    data object Unusable : Availability

    /** Present, amount unknown or not confirmed for N days. */
    data object UnknownAmount : Availability

    data class Known(val quantity: Quantity) : Availability
}

object InventoryRules {

    /**
     * The one rule matching uses. Expiry is checked first, so an expired item with a fresh
     * quantity is still unusable.
     */
    fun availability(item: InventoryItem, today: Long, settings: InventorySettings): Availability {
        if (!expiryState(item, today, settings).isUsable) return Availability.Unusable
        val q = effectiveQuantity(item, today, settings) ?: return Availability.UnknownAmount
        return Availability.Known(q)
    }


    fun expiryState(expiryEpochDay: Long?, today: Long, settings: InventorySettings): ExpiryState {
        if (expiryEpochDay == null) return ExpiryState.NO_DATE
        val daysLeft = expiryEpochDay - today
        return when {
            daysLeft < 0 -> ExpiryState.EXPIRED
            daysLeft == 0L -> ExpiryState.LAST_DAY
            daysLeft <= settings.warnDays -> ExpiryState.SOON
            daysLeft <= 2L * settings.warnDays -> ExpiryState.WATCH
            else -> ExpiryState.FINE
        }
    }

    fun expiryState(item: InventoryItem, today: Long, settings: InventorySettings): ExpiryState =
        expiryState(item.expiryEpochDay, today, settings)

    /** Not confirmed for N days or more: its quantity counts as unknown in matching. */
    fun isStale(item: InventoryItem, today: Long, settings: InventorySettings): Boolean =
        today - item.lastConfirmedEpochDay >= settings.staleDays

    /** The quantity matching may rely on: null when unknown or stale. */
    fun effectiveQuantity(item: InventoryItem, today: Long, settings: InventorySettings): Quantity? =
        if (isStale(item, today, settings)) null else item.quantity

    /** Meat, poultry, fish and dairy kept cold without a date get a gentle reminder. */
    fun needsDateReminder(item: InventoryItem, category: IngredientCategory?): Boolean =
        item.expiryEpochDay == null &&
            category?.isHighRisk == true &&
            item.storage != StorageType.PANTRY

    /** Days since the package was opened, for «بازشده از ۳ روز پیش»; display only. */
    fun daysSinceOpened(item: InventoryItem, today: Long): Long? =
        item.openedEpochDay?.let { (today - it).coerceAtLeast(0) }
}
