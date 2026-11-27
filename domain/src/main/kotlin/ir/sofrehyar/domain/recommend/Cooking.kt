package ir.sofrehyar.domain.recommend

import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.inventory.InventoryRules
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.InventorySettings
import ir.sofrehyar.domain.repository.Clock
import ir.sofrehyar.domain.repository.InventoryRepository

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
}

/**
 * Turns a suggestion into a deduction plan and applies it in one go. Rules from the report:
 * deduct only from the items used in matching, earliest expiry first; never from expired items;
 * «به میزان لازم» and staples are not deducted; using more than recorded sets the item to zero.
 */
class CookingService(
    private val inventory: InventoryRepository,
    private val history: CookingHistoryRepository,
    private val catalogRepository: ir.sofrehyar.domain.repository.CatalogRepository,
    private val clock: Clock,
    private val settings: InventorySettings = InventorySettings(),
) {

    suspend fun plan(s: Suggestion): CookingPlan {
        val catalog: Map<String, Ingredient> = catalogRepository.ingredients().associateBy { it.id }
        val today = clock.todayEpochDay()
        val items = inventory.getAll().associateBy { it.id }
        val deductions = mutableListOf<Deduction>()
        val ask = mutableListOf<Deduction>()
        for (line in s.lines) {
            val usable = line.status == LineStatus.Enough || line.status is LineStatus.Substituted || line.status == LineStatus.Unknown
            if (!usable || line.itemIds.isEmpty()) continue
            val ingredientId = (line.status as? LineStatus.Substituted)?.rule?.toIngredientId ?: line.ingredient.ingredientId
            val need = line.need
            val dim = catalog[ingredientId]?.dimension ?: continue
            val recipeIngredient = catalog[line.ingredient.ingredientId] ?: continue
            // The need is in the recipe line's unit; for a substitute, convert with the original's bridge.
            val needBase = need?.toBaseIn(dim, recipeIngredient.bridge)
            var left = needBase ?: continue // «به میزان لازم»: nothing to deduct
            for (id in line.itemIds) {
                if (left <= 1e-9) break
                val item = items[id] ?: continue
                if (!InventoryRules.expiryState(item, today, settings).isUsable) continue
                val itemIngredient = catalog[(item.ref as IngredientRef.Catalog).ingredientId] ?: continue
                val q = item.quantity
                val name = itemIngredient.nameFa
                if (q == null) {
                    ask += Deduction(item, name, null, finishes = false)
                    left = 0.0
                    continue
                }
                val haveBase = q.toBaseIn(dim, itemIngredient.bridge) ?: continue
                val takeBase = minOf(haveBase, left)
                // Express the deduction in the item's own unit.
                val take = Quantity(takeBase * (q.amount / haveBase), q.unit)
                deductions += Deduction(item, name, take, finishes = haveBase - takeBase < 1e-6)
                left -= takeBase
            }
        }
        return CookingPlan(s.recipe.id, s.recipe.nameFa, s.servings, deductions, ask.distinctBy { it.item.id })
    }

    /**
     * Applies the plan. [finishedAsked] are the «ask» items the user said are finished.
     * Returns what is needed to undo.
     */
    suspend fun cook(plan: CookingPlan, finishedAsked: Set<Long>): CookResult {
        val before = mutableListOf<InventoryItem>()
        val now = clock.nowMillis()
        val today = clock.todayEpochDay()
        for (d in plan.deductions) {
            val current = inventory.get(d.item.id) ?: continue
            before += current
            val q = current.quantity ?: continue
            val left = q.minusClamped(d.amount!!)
            if (left.isZero()) inventory.delete(current.id)
            else inventory.update(current.copy(quantity = left, lastConfirmedEpochDay = today, updatedAtMillis = now))
        }
        for (d in plan.ask) {
            val current = inventory.get(d.item.id) ?: continue
            before += current
            if (current.id in finishedAsked) inventory.delete(current.id)
            else inventory.update(current.copy(lastConfirmedEpochDay = today, updatedAtMillis = now))
        }
        val historyId = history.record(plan.recipeId, plan.recipeName, plan.servings, today, now)
        return CookResult(before, historyId)
    }

    suspend fun undo(result: CookResult) {
        for (item in result.before) {
            if (inventory.get(item.id) == null) inventory.restore(item) else inventory.update(item)
        }
        history.delete(result.historyId)
    }
}
