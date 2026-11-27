package ir.sofrehyar.domain.recommend

import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.inventory.InventoryRules
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.InventorySettings
import ir.sofrehyar.domain.repository.Clock
import ir.sofrehyar.domain.repository.InventoryRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** One planned deduction, shown to the user before anything changes. */
data class Deduction(
    val item: InventoryItem,
    val name: String,
    /** In the item's own unit; null when the item has no known amount (then we ask). */
    val amount: Quantity?,
    /** The item will reach zero and be removed. */
    val finishes: Boolean,
)

data class CookingPlan(
    val recipeId: String,
    val recipeName: String,
    val servings: Int,
    val deductions: List<Deduction>,
    /** Items with unknown amount: «تمام شد یا هنوز دارید؟». */
    val ask: List<Deduction>,
)

/** What changed, so «بازگردانی» can put every item back exactly as it was. */
data class CookResult(val before: List<InventoryItem>, val historyId: Long)

interface CookingHistoryRepository {
    suspend fun record(recipeId: String, recipeName: String, servings: Int, cookedEpochDay: Long, nowMillis: Long): Long
    suspend fun delete(historyId: Long)
    suspend fun recent(sinceEpochDay: Long): List<CookRecord>
    /** Emits whenever a cook is recorded or undone. */
    fun changes(): Flow<Int>
}

/**
 * Turns a suggestion into a deduction plan and applies it in one go. Rules from the report:
 * deduct only from the items used in matching, earliest expiry first; never from expired items;
 * «به میزان لازم» and staples are not deducted; using more than recorded sets the item to zero.
 */
/** Runs a block atomically; the data layer backs it with a database transaction. */
interface TransactionRunner {
    suspend fun <T> run(block: suspend () -> T): T

    companion object {
        val NONE = object : TransactionRunner {
            override suspend fun <T> run(block: suspend () -> T): T = block()
        }
    }
}

class CookingService(
    private val inventory: InventoryRepository,
    private val history: CookingHistoryRepository,
    private val catalogRepository: ir.sofrehyar.domain.repository.CatalogRepository,
    private val clock: Clock,
    private val settings: suspend () -> InventorySettings = { InventorySettings() },
    private val transaction: TransactionRunner = TransactionRunner.NONE,
) {

    /**
     * One deduction per inventory item, however many recipe lines use it. Needs come from the
     * engine already summed per ingredient and converted for substitutes; each item's remaining
     * amount is tracked across ingredients so nothing is taken twice.
     */
    suspend fun plan(s: Suggestion): CookingPlan {
        val catalog: Map<String, Ingredient> = catalogRepository.ingredients().associateBy { it.id }
        val today = clock.todayEpochDay()
        val inv = settings()
        val items = inventory.getAll().associateBy { it.id }
        val remaining = mutableMapOf<Long, Double>() // item id → amount left, in the item's own unit
        val taken = linkedMapOf<Long, Double>()      // item id → amount to deduct, in the item's own unit
        val ask = linkedMapOf<Long, Deduction>()
        for (need in s.needs) {
            val deductible = need.status == LineStatus.Enough || need.status is LineStatus.Substituted ||
                need.status == LineStatus.Unknown || need.status is LineStatus.Short
            if (!deductible) continue
            var left = need.base ?: continue // «به میزان لازم»: nothing to deduct
            for (id in need.itemIds) {
                if (left <= 1e-9) break
                val item = items[id] ?: continue
                if (!InventoryRules.expiryState(item, today, inv).isUsable) continue
                val ing = catalog[(item.ref as IngredientRef.Catalog).ingredientId] ?: continue
                // Unknown or stale amount: ask instead of guessing.
                val q = InventoryRules.effectiveQuantity(item, today, inv)
                if (q == null) {
                    ask.getOrPut(id) { Deduction(item, ing.nameFa, null, finishes = false) }
                    left = 0.0
                    continue
                }
                val perUnit = (q.toBaseIn(need.dimension, ing.bridge) ?: continue) / q.amount
                val have = remaining.getOrPut(id) { q.amount }
                if (have <= 1e-9) continue
                val takeOwn = minOf(have, left / perUnit)
                remaining[id] = have - takeOwn
                taken[id] = (taken[id] ?: 0.0) + takeOwn
                left -= takeOwn * perUnit
            }
        }
        val deductions = taken.map { (id, amount) ->
            val item = items.getValue(id)
            val ing = catalog.getValue((item.ref as IngredientRef.Catalog).ingredientId)
            Deduction(item, ing.nameFa, Quantity(amount, item.quantity!!.unit), finishes = remaining.getValue(id) < 1e-6)
        }
        return CookingPlan(s.recipe.id, s.recipe.nameFa, s.servings, deductions, ask.values.filter { it.item.id !in taken })
    }

    /**
     * Applies the plan in one transaction, and is not cancelled half-way if the screen closes.
     * [finishedAsked] are the «ask» items the user said are finished. Returns what undo needs.
     */
    suspend fun cook(plan: CookingPlan, finishedAsked: Set<Long>): CookResult = withContext(NonCancellable) {
        transaction.run {
            val now = clock.nowMillis()
            val today = clock.todayEpochDay()
            val before = linkedMapOf<Long, InventoryItem>()
            val historyId = history.record(plan.recipeId, plan.recipeName, plan.servings, today, now)
            for (d in plan.deductions) {
                val current = inventory.get(d.item.id) ?: continue
                before.getOrPut(current.id) { current }
                val q = current.quantity ?: continue
                val amount = d.amount ?: continue
                if (amount.dimension != q.dimension) continue // unit changed since the plan was shown
                val left = q.minusClamped(amount)
                if (left.isZero()) inventory.delete(current.id)
                else inventory.update(current.copy(quantity = left, lastConfirmedEpochDay = today, updatedAtMillis = now))
            }
            for (d in plan.ask) {
                val current = inventory.get(d.item.id) ?: continue
                before.getOrPut(current.id) { current }
                if (current.id in finishedAsked) inventory.delete(current.id)
                else inventory.update(current.copy(lastConfirmedEpochDay = today, updatedAtMillis = now))
            }
            CookResult(before.values.toList(), historyId)
        }
    }

    suspend fun undo(result: CookResult) = withContext(NonCancellable) {
        transaction.run {
            for (item in result.before) {
                if (inventory.get(item.id) == null) inventory.restore(item) else inventory.update(item)
            }
            history.delete(result.historyId)
        }
    }
}
