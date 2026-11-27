package ir.sofrehyar.domain.inventory

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.core.common.UnitBridge
import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.Clock
import ir.sofrehyar.domain.repository.InventoryRepository

/** What the user picked on the add screen. */
sealed interface AddTarget {
    data class Catalog(val ingredientId: String) : AddTarget
    data class ExistingCustom(val customId: Long) : AddTarget
    data class NewCustom(val name: String, val categoryId: String, val dimension: Dimension) : AddTarget
}

/** The editable fields of an item. Quantity null = «نامشخص». */
data class ItemInput(
    val quantity: Quantity?,
    val storage: StorageType,
    val purchaseEpochDay: Long? = null,
    val openedEpochDay: Long? = null,
    val expiryEpochDay: Long? = null,
    val note: String? = null,
    val imagePath: String? = null,
    /** The user saw the «already expired» warning and still wants to save. */
    val confirmExpired: Boolean = false,
    /** On edit: the user looked at the expiry date after changing the storage place. */
    val expiryReviewedAfterStorageChange: Boolean = false,
)

sealed interface SaveResult {
    data class Saved(val id: Long) : SaveResult
    data class Rejected(val problems: List<InventoryProblem>) : SaveResult {
        /** True when only non-blocking warnings stand in the way; the UI asks and resubmits. */
        val needsConfirmationOnly: Boolean get() = problems.none { it.blocking }
    }
}

/** Answers in the quick review flow «مرور سریع موجودی». */
sealed interface ReviewAnswer {
    data object StillHave : ReviewAnswer
    data class Less(val newQuantity: Quantity?) : ReviewAnswer
    data object Finished : ReviewAnswer
}

/**
 * All inventory writes go through here so that the same rules hold everywhere: one of
 * catalog or custom ingredient, honest optional quantities, dates entered by the user only,
 * and every confirmation by the user refreshing lastConfirmedEpochDay.
 */
class InventoryManager(
    private val inventory: InventoryRepository,
    private val catalog: CatalogRepository,
    private val search: IngredientSearch,
    private val clock: Clock,
) {

    suspend fun add(target: AddTarget, input: ItemInput): SaveResult {
        val problems = mutableListOf<InventoryProblem>()
        val today = clock.todayEpochDay()

        val dimension: Dimension
        val bridge: UnitBridge
        var newCustom: CustomIngredient? = null
        var ref: IngredientRef? = null

        when (target) {
            is AddTarget.Catalog -> {
                val ing = catalog.ingredient(target.ingredientId)
                if (ing == null || ing.isGroup || ing.isRetired) {
                    return SaveResult.Rejected(listOf(InventoryProblem.UNKNOWN_INGREDIENT))
                }
                dimension = ing.dimension
                bridge = ing.bridge
                ref = IngredientRef.Catalog(ing.id)
            }
            is AddTarget.ExistingCustom -> {
                val c = catalog.customIngredient(target.customId)
                    ?: return SaveResult.Rejected(listOf(InventoryProblem.UNKNOWN_INGREDIENT))
                dimension = c.dimension
                bridge = UnitBridge.NONE
                ref = IngredientRef.Custom(c.id)
            }
            is AddTarget.NewCustom -> {
                val name = target.name.trim().replace(Regex("\\s+"), " ")
                when {
                    name.isEmpty() -> problems += InventoryProblem.CUSTOM_NAME_BLANK
                    name.length > InventoryValidation.MAX_CUSTOM_NAME -> problems += InventoryProblem.CUSTOM_NAME_TOO_LONG
                    search.exactCatalogMatch(name) != null -> problems += InventoryProblem.CUSTOM_MATCHES_CATALOG
                    search.exactGroupMatch(name) != null -> problems += InventoryProblem.CUSTOM_IS_GROUP
                }
                val existing = if (problems.isEmpty()) search.exactCustomMatch(name) else null
                if (existing == null && catalog.category(target.categoryId) == null) {
                    problems += InventoryProblem.UNKNOWN_CATEGORY
                }
                // Reusing an existing custom item keeps its own dimension, whatever the form said.
                dimension = existing?.dimension ?: target.dimension
                bridge = UnitBridge.NONE
                if (problems.isEmpty()) {
                    if (existing != null) ref = IngredientRef.Custom(existing.id)
                    else newCustom = CustomIngredient(0, name, target.categoryId, target.dimension)
                }
            }
        }

        InventoryValidation.checkQuantity(input.quantity, dimension, bridge, problems)
        InventoryValidation.checkDates(
            input.purchaseEpochDay, input.openedEpochDay, input.expiryEpochDay, today, input.confirmExpired, problems,
        )
        InventoryValidation.checkNote(input.note, problems)
        if (problems.isNotEmpty()) return SaveResult.Rejected(problems.distinct())

        if (newCustom != null) {
            val id = catalog.insertCustom(newCustom)
            search.invalidate()
            ref = IngredientRef.Custom(id)
        }

        val now = clock.nowMillis()
        val id = inventory.insert(
            InventoryItem(
                ref = ref!!,
                quantity = input.quantity,
                storage = input.storage,
                purchaseEpochDay = input.purchaseEpochDay,
                expiryEpochDay = input.expiryEpochDay,
                openedEpochDay = input.openedEpochDay,
                lastConfirmedEpochDay = today,
                imagePath = input.imagePath,
                note = input.note?.trim()?.takeIf { it.isNotEmpty() },
                createdAtMillis = now,
                updatedAtMillis = now,
            ),
        )
        return SaveResult.Saved(id)
    }

    suspend fun edit(id: Long, input: ItemInput): SaveResult {
        val old = inventory.get(id) ?: return SaveResult.Rejected(listOf(InventoryProblem.ITEM_NOT_FOUND))
        val problems = mutableListOf<InventoryProblem>()
        val today = clock.todayEpochDay()
        val (dimension, bridge) = dimensionOf(old.ref)
            ?: return SaveResult.Rejected(listOf(InventoryProblem.UNKNOWN_INGREDIENT))

        if (input.storage != old.storage &&
            input.expiryEpochDay == old.expiryEpochDay &&
            !input.expiryReviewedAfterStorageChange
        ) {
            problems += InventoryProblem.STORAGE_CHANGED_CHECK_DATE
        }
        InventoryValidation.checkQuantity(input.quantity, dimension, bridge, problems)
        // An unchanged expiry date that has since passed does not need re-confirming on edit.
        val confirmExpired = input.confirmExpired || input.expiryEpochDay == old.expiryEpochDay
        InventoryValidation.checkDates(
            input.purchaseEpochDay, input.openedEpochDay, input.expiryEpochDay, today, confirmExpired, problems,
        )
        InventoryValidation.checkNote(input.note, problems)
        if (problems.isNotEmpty()) return SaveResult.Rejected(problems.distinct())

        inventory.update(
            old.copy(
                quantity = input.quantity,
                storage = input.storage,
                purchaseEpochDay = input.purchaseEpochDay,
                openedEpochDay = input.openedEpochDay,
                expiryEpochDay = input.expiryEpochDay,
                note = input.note?.trim()?.takeIf { it.isNotEmpty() },
                imagePath = input.imagePath,
                lastConfirmedEpochDay = today,
                updatedAtMillis = clock.nowMillis(),
            ),
        )
        return SaveResult.Saved(id)
    }

    /** Quantity only, from the item detail screen or the review flow. */
    suspend fun updateQuantity(id: Long, quantity: Quantity?): SaveResult {
        val old = inventory.get(id) ?: return SaveResult.Rejected(listOf(InventoryProblem.ITEM_NOT_FOUND))
        val (dimension, bridge) = dimensionOf(old.ref)
            ?: return SaveResult.Rejected(listOf(InventoryProblem.UNKNOWN_INGREDIENT))
        val problems = mutableListOf<InventoryProblem>()
        InventoryValidation.checkQuantity(quantity, dimension, bridge, problems)
        if (problems.isNotEmpty()) return SaveResult.Rejected(problems)
        inventory.update(
            old.copy(
                quantity = quantity,
                lastConfirmedEpochDay = clock.todayEpochDay(),
                updatedAtMillis = clock.nowMillis(),
            ),
        )
        return SaveResult.Saved(id)
    }

    /**
     * «تمام شد»، «دورش انداختم» and «اشتباه ثبت شده بود» all remove the row. The returned
     * snapshot feeds the undo snackbar; null if it was already gone.
     */
    suspend fun remove(id: Long): InventoryItem? = inventory.delete(id)

    suspend fun undoRemove(snapshot: InventoryItem) {
        if (inventory.get(snapshot.id) == null) inventory.restore(snapshot)
    }

    /** Removes every expired item at once (after the UI's confirmation dialog). */
    suspend fun removeExpired(): List<InventoryItem> {
        val today = clock.todayEpochDay()
        val expired = inventory.getAll().filter { it.expiryEpochDay != null && it.expiryEpochDay < today }
        return expired.mapNotNull { inventory.delete(it.id) }
    }

    suspend fun applyReview(id: Long, answer: ReviewAnswer): SaveResult = when (answer) {
        ReviewAnswer.StillHave -> {
            val old = inventory.get(id)
            if (old == null) {
                SaveResult.Rejected(listOf(InventoryProblem.ITEM_NOT_FOUND))
            } else {
                inventory.update(
                    old.copy(lastConfirmedEpochDay = clock.todayEpochDay(), updatedAtMillis = clock.nowMillis()),
                )
                SaveResult.Saved(id)
            }
        }
        is ReviewAnswer.Less -> updateQuantity(id, answer.newQuantity)
        ReviewAnswer.Finished ->
            if (remove(id) != null) SaveResult.Saved(id)
            else SaveResult.Rejected(listOf(InventoryProblem.ITEM_NOT_FOUND))
    }

    private suspend fun dimensionOf(ref: IngredientRef): Pair<Dimension, UnitBridge>? = when (ref) {
        is IngredientRef.Catalog -> catalog.ingredient(ref.ingredientId)?.let { it.dimension to it.bridge }
        is IngredientRef.Custom -> catalog.customIngredient(ref.customId)?.let { it.dimension to UnitBridge.NONE }
    }
}
