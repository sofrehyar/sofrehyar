package ir.sofrehyar.domain.recommend

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.core.common.UnitBridge
import ir.sofrehyar.domain.fakes.FakeClock
import ir.sofrehyar.domain.fakes.InMemoryInventory
import ir.sofrehyar.domain.fakes.TODAY
import ir.sofrehyar.domain.model.AmountType
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.IngredientRole
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.model.RecipeIngredient
import ir.sofrehyar.domain.model.RecipeStep
import ir.sofrehyar.domain.model.StorageType
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spec test 10: deducting the inventory after cooking, with undo. */
class CookingServiceTest {

    private class FakeHistory : CookingHistoryRepository {
        val rows = mutableMapOf<Long, CookRecord>()
        private var next = 1L
        override suspend fun record(recipeId: String, recipeName: String, servings: Int, cookedEpochDay: Long, nowMillis: Long): Long {
            val id = next++; rows[id] = CookRecord(recipeId, cookedEpochDay); return id
        }
        override suspend fun delete(historyId: Long) { rows.remove(historyId) }
        override suspend fun recent(sinceEpochDay: Long) = rows.values.filter { it.cookedEpochDay >= sinceEpochDay }
    }

    private val catalog = listOf(
        Ingredient("ing.egg", "تخم‌مرغ", "c", Dimension.COUNT, bridge = UnitBridge(gramsPerPiece = 50.0)),
        Ingredient("ing.potato", "سیب‌زمینی", "c", Dimension.COUNT, bridge = UnitBridge(gramsPerPiece = 200.0)),
        Ingredient("ing.tomato_paste", "رب گوجه‌فرنگی", "c", Dimension.MASS, bridge = UnitBridge(gramsPerMl = 1.1)),
        Ingredient("ing.salt", "نمک", "c", Dimension.MASS),
    ).associateBy { it.id }

    private val recipe = Recipe(
        "r.kuku", "کوکو سیب‌زمینی", "", 4, 15, 25, dishType = "کوکو",
        ingredients = listOf(
            RecipeIngredient("ing.potato", AmountType.EXACT, 500.0, null, MeasureUnit.GRAM, role = IngredientRole.MAIN),
            RecipeIngredient("ing.egg", AmountType.EXACT, 4.0, null, MeasureUnit.PIECE, role = IngredientRole.MAIN),
            RecipeIngredient("ing.tomato_paste", AmountType.EXACT, 1.0, null, MeasureUnit.TABLESPOON),
            RecipeIngredient("ing.salt", AmountType.TO_TASTE),
        ),
        steps = listOf(RecipeStep("…")),
    )

    private val clock = FakeClock()
    private val inventory = InMemoryInventory()
    private val history = FakeHistory()
    private val service = CookingService(inventory, history, ir.sofrehyar.domain.fakes.InMemoryCatalog(ingredients = catalog.values.toList()), clock)
    private val engine = RecommendationEngine(catalog)
    private val settings = EngineSettings(servings = 4, staples = setOf("ing.salt"))

    private suspend fun add(id: String, q: Quantity?, expiry: Long? = null) = inventory.insert(
        InventoryItem(
            ref = IngredientRef.Catalog(id), quantity = q, storage = StorageType.FRIDGE, expiryEpochDay = expiry,
            lastConfirmedEpochDay = TODAY, createdAtMillis = 0, updatedAtMillis = 0,
        ),
    )

    @Test
    fun deductsUsedAmountsEarliestExpiryFirstAndUndoRestoresEverything() = runBlocking<Unit> {
        val eggsLate = add("ing.egg", Quantity(6.0, MeasureUnit.PIECE), expiry = TODAY + 10)
        val eggsSoon = add("ing.egg", Quantity(2.0, MeasureUnit.PIECE), expiry = TODAY + 1)
        val potato = add("ing.potato", Quantity(1.0, MeasureUnit.KILOGRAM))
        val paste = add("ing.tomato_paste", null)
        val before = inventory.items

        val s = engine.evaluate(recipe, 4, inventory.items, settings, emptyList(), TODAY)
        val plan = service.plan(s)
        // 2 soon-expiring eggs are used up first, then 2 of the later ones; 500 g of 1 kg potatoes.
        assertEquals(listOf(potato, eggsSoon, eggsLate), plan.deductions.map { it.item.id })
        val byItem = plan.deductions.associate { it.item.id to it }
        assertEquals(Quantity(2.0, MeasureUnit.PIECE), byItem.getValue(eggsSoon).amount)
        assertTrue(byItem.getValue(eggsSoon).finishes)
        assertEquals(Quantity(2.0, MeasureUnit.PIECE), byItem.getValue(eggsLate).amount)
        assertEquals(0.5, byItem.getValue(potato).amount!!.amount, 1e-9)
        assertEquals(listOf(paste), plan.ask.map { it.item.id }, "unknown amounts are asked, not guessed")

        val result = service.cook(plan, finishedAsked = setOf(paste))
        assertNull(inventory.get(eggsSoon), "finished item is removed")
        assertEquals(Quantity(4.0, MeasureUnit.PIECE), inventory.get(eggsLate)!!.quantity)
        assertEquals(Quantity(0.5, MeasureUnit.KILOGRAM), inventory.get(potato)!!.quantity)
        assertNull(inventory.get(paste))
        assertEquals(1, history.rows.size)

        service.undo(result)
        assertEquals(before.sortedBy { it.id }, inventory.items.sortedBy { it.id })
        assertTrue(history.rows.isEmpty())
    }

    @Test
    fun expiredItemsAndStaplesAreNeverDeducted() = runBlocking<Unit> {
        val expired = add("ing.egg", Quantity(10.0, MeasureUnit.PIECE), expiry = TODAY - 1)
        val fresh = add("ing.egg", Quantity(4.0, MeasureUnit.PIECE), expiry = TODAY + 5)
        add("ing.potato", Quantity(3.0, MeasureUnit.PIECE))
        add("ing.tomato_paste", Quantity(100.0, MeasureUnit.GRAM))
        add("ing.salt", Quantity(500.0, MeasureUnit.GRAM))
        val s = engine.evaluate(recipe, 4, inventory.items, settings, emptyList(), TODAY)
        val plan = service.plan(s)
        assertTrue(plan.deductions.none { it.item.id == expired })
        assertTrue(plan.deductions.none { (it.item.ref as IngredientRef.Catalog).ingredientId == "ing.salt" })
        service.cook(plan, emptySet())
        assertEquals(Quantity(10.0, MeasureUnit.PIECE), inventory.get(expired)!!.quantity)
        assertNull(inventory.get(fresh))
        // 1 tbsp paste = 15 ml × 1.1 g/ml = 16.5 g taken from 100 g.
        assertEquals(83.5, inventory.items.single { (it.ref as IngredientRef.Catalog).ingredientId == "ing.tomato_paste" }.quantity!!.amount, 1e-9)
    }
}
