package ir.sofrehyar.domain.inventory

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.PersianCollation
import ir.sofrehyar.core.common.PersianText
import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientCategory
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.InventorySettings
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.Clock
import ir.sofrehyar.domain.repository.InventoryRepository
import ir.sofrehyar.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** One row as the inventory screens show it. */
data class InventoryRow(
    val item: InventoryItem,
    val name: String,
    val categoryId: String,
    /** How the ingredient is measured, so amount entry offers only fitting units. */
    val dimension: Dimension,
    val isCustom: Boolean,
    val expiry: ExpiryState,
    val daysToExpiry: Long?,
    val isStale: Boolean,
    val needsDateReminder: Boolean,
    val daysSinceOpened: Long?,
) {
    /** Computed once per row, not on every comparison while sorting. */
    val sortKey: String = PersianCollation.sortKey(name)
}

data class InventoryFilter(
    val query: String = "",
    val storage: StorageType? = null,
    val expiringOnly: Boolean = false,
)

/** The three groups of «زودتر مصرف کنید»; FINE/WATCH/NO_DATE items are not listed there. */
data class ExpiringGroups(
    val expired: List<InventoryRow>,
    val lastDay: List<InventoryRow>,
    val soon: List<InventoryRow>,
) {
    val isEmpty: Boolean get() = expired.isEmpty() && lastDay.isEmpty() && soon.isEmpty()
}

class InventoryOverview(
    private val inventory: InventoryRepository,
    private val catalog: CatalogRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {

    fun observeRows(filter: Flow<InventoryFilter>): Flow<List<InventoryRow>> =
        combine(inventory.observeAll(), settings.observeInventorySettings(), filter) { items, s, f ->
            filterRows(buildRows(items, s), f)
        }

    fun observeExpiring(): Flow<ExpiringGroups> =
        combine(inventory.observeAll(), settings.observeInventorySettings()) { items, s ->
            groupExpiring(buildRows(items, s))
        }

    /**
     * Items to look at in «مرور سریع موجودی»: not confirmed for N days, not already expired
     * (those have their own card). Perishable categories first, then the longest unconfirmed.
     */
    suspend fun reviewQueue(): List<InventoryRow> {
        val rows = buildRows(inventory.getAll(), settings.inventorySettings())
        val highRisk = catalog.categories().filter { it.isHighRisk }.map { it.id }.toSet()
        return rows
            .filter { it.isStale && it.expiry != ExpiryState.EXPIRED }
            .sortedWith(
                compareByDescending<InventoryRow> { it.categoryId in highRisk }
                    .thenBy { it.item.lastConfirmedEpochDay }
                    .thenBy { it.sortKey },
            )
    }

    suspend fun rows(): List<InventoryRow> = buildRows(inventory.getAll(), settings.inventorySettings())

    internal suspend fun buildRows(items: List<InventoryItem>, s: InventorySettings): List<InventoryRow> {
        val today = clock.todayEpochDay()
        val ingredients: Map<String, Ingredient> = catalog.ingredients().associateBy { it.id }
        val customs: Map<Long, CustomIngredient> = catalog.customIngredients().associateBy { it.id }
        val categories: Map<String, IngredientCategory> = catalog.categories().associateBy { it.id }
        return items.mapNotNull { item ->
            val info = when (val ref = item.ref) {
                is IngredientRef.Catalog -> ingredients[ref.ingredientId]?.let { RowInfo(it.nameFa, it.categoryId, it.dimension, false) }
                is IngredientRef.Custom -> customs[ref.customId]?.let { RowInfo(it.name, it.categoryId, it.dimension, true) }
            } ?: return@mapNotNull null
            val (name, categoryId, dimension, isCustom) = info
            InventoryRow(
                item = item,
                name = name,
                categoryId = categoryId,
                dimension = dimension,
                isCustom = isCustom,
                expiry = InventoryRules.expiryState(item, today, s),
                daysToExpiry = item.expiryEpochDay?.let { it - today },
                isStale = InventoryRules.isStale(item, today, s),
                needsDateReminder = InventoryRules.needsDateReminder(item, categories[categoryId]),
                daysSinceOpened = InventoryRules.daysSinceOpened(item, today),
            )
        }
    }

    private data class RowInfo(val name: String, val categoryId: String, val dimension: Dimension, val isCustom: Boolean)

    companion object {
        private val URGENCY = listOf(
            ExpiryState.EXPIRED, ExpiryState.LAST_DAY, ExpiryState.SOON,
            ExpiryState.WATCH, ExpiryState.FINE, ExpiryState.NO_DATE,
        )

        /** Default inventory order: most urgent first, then by expiry date, then alphabetically. */
        val ROW_ORDER: Comparator<InventoryRow> =
            compareBy<InventoryRow> { URGENCY.indexOf(it.expiry) }
                .thenBy { it.item.expiryEpochDay ?: Long.MAX_VALUE }
                .thenBy { it.sortKey }
                .thenBy { it.item.id }

        fun filterRows(rows: List<InventoryRow>, f: InventoryFilter): List<InventoryRow> {
            val q = PersianText.key(f.query)
            return rows
                .asSequence()
                .filter { f.storage == null || it.item.storage == f.storage }
                .filter {
                    !f.expiringOnly ||
                        it.expiry in setOf(ExpiryState.EXPIRED, ExpiryState.LAST_DAY, ExpiryState.SOON)
                }
                .filter { q.isEmpty() || PersianText.matchScore(q, PersianText.key(it.name)) > 0 }
                .sortedWith(ROW_ORDER)
                .toList()
        }

        fun groupExpiring(rows: List<InventoryRow>): ExpiringGroups {
            val sorted = rows.sortedWith(ROW_ORDER)
            return ExpiringGroups(
                expired = sorted.filter { it.expiry == ExpiryState.EXPIRED },
                lastDay = sorted.filter { it.expiry == ExpiryState.LAST_DAY },
                soon = sorted.filter { it.expiry == ExpiryState.SOON },
            )
        }
    }
}
