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
import ir.sofrehyar.domain.model.Substitution
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spec test 10: deducting the inventory after cooking, with undo. */
class CookingServiceTest {


    private val catalog = listOf(
        Ingredient("ing.egg", "تخم‌مرغ", "c", Dimension.COUNT, bridge = UnitBridge(gramsPerPiece = 50.0)),
        Ingredient("ing.potato", "سیب‌زمینی", "c", Dimension.COUNT, bridge = UnitBridge(gramsPerPiece = 200.0)),
        Ingredient("ing.tomato_paste", "رب گوجه‌فرنگی", "c", Dimension.MASS, bridge = UnitBridge(gramsPerMl = 1.1)),
        Ingredient("ing.salt", "نمک", "c", Dimension.MASS),
        Ingredient("ing.onion", "پیاز", "c", Dimension.COUNT, bridge = UnitBridge(gramsPerPiece = 150.0)),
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
    private val history = ir.sofrehyar.domain.fakes.InMemoryHistory()
    private val service = CookingService(inventory, history, ir.sofrehyar.domain.fakes.InMemoryCatalog(ingredients = catalog.values.toList()), clock)
    private val engine = RecommendationEngine(catalog)
    private val settings = EngineSettings(servings = 4, staples = setOf("ing.salt"))

    private suspend fun add(
        id: String, q: Quantity?, expiry: Long? = null,
        storage: StorageType = StorageType.FRIDGE, confirmed: Long = TODAY,
    ) = inventory.insert(
        InventoryItem(
            ref = IngredientRef.Catalog(id), quantity = q, storage = storage, expiryEpochDay = expiry,
            lastConfirmedEpochDay = confirmed, createdAtMillis = 0, updatedAtMillis = 0,
        ),
    )

    private fun line(id: String, q: Double, unit: MeasureUnit, section: String? = null) =
        RecipeIngredient(id, AmountType.EXACT, q, null, unit, role = IngredientRole.MAIN, section = section)

    private fun dish(vararg lines: RecipeIngredient) =
        Recipe("r.x", "آزمایشی", "", 4, 10, 10, dishType = "خوراک", ingredients = lines.toList(), steps = listOf(RecipeStep("…")))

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

    /** Council phase 4: the same ingredient in two sections must not be planned twice from one snapshot. */
    @Test
    fun repeatedIngredientIsDeductedOnceAndUndoIsExact() = runBlocking<Unit> {
        val onions = add("ing.onion", Quantity(5.0, MeasureUnit.PIECE))
        val r = dish(line("ing.onion", 1.0, MeasureUnit.PIECE, "سس"), line("ing.onion", 1.0, MeasureUnit.PIECE, "پیاز داغ"))
        val plan = service.plan(engine.evaluate(r, 4, inventory.items, settings, emptyList(), TODAY))
        assertEquals(1, plan.deductions.size)
        assertEquals(Quantity(2.0, MeasureUnit.PIECE), plan.deductions.single().amount)
        val result = service.cook(plan, emptySet())
        assertEquals(Quantity(3.0, MeasureUnit.PIECE), inventory.get(onions)!!.quantity)
        service.undo(result)
        assertEquals(Quantity(5.0, MeasureUnit.PIECE), inventory.get(onions)!!.quantity)
    }

    @Test
    fun repeatedIngredientSpillsIntoTheNextItem() = runBlocking<Unit> {
        val a = add("ing.onion", Quantity(1.0, MeasureUnit.PIECE), expiry = TODAY + 1)
        val b = add("ing.onion", Quantity(1.0, MeasureUnit.PIECE), expiry = TODAY + 5)
        val r = dish(line("ing.onion", 1.0, MeasureUnit.PIECE, "سس"), line("ing.onion", 1.0, MeasureUnit.PIECE, "پیاز داغ"))
        service.cook(service.plan(engine.evaluate(r, 4, inventory.items, settings, emptyList(), TODAY)), emptySet())
        assertNull(inventory.get(a)); assertNull(inventory.get(b))
    }

    @Test
    fun substituteIsDeductedWithTheRuleRatio() = runBlocking<Unit> {
        val cat = catalog + listOf(
            Ingredient("ing.butter", "کره", "c", Dimension.MASS),
            Ingredient("ing.ghee", "روغن حیوانی", "c", Dimension.MASS),
        ).associateBy { it.id }
        val rule = Substitution("ing.butter", "ing.ghee", ratio = 0.5, recipeId = "r.x", effectNote = "")
        val eng = RecommendationEngine(cat, listOf(rule))
        val svc = CookingService(inventory, history, ir.sofrehyar.domain.fakes.InMemoryCatalog(ingredients = cat.values.toList()), clock)
        val ghee = add("ing.ghee", Quantity(200.0, MeasureUnit.GRAM))
        val s = eng.evaluate(dish(line("ing.butter", 100.0, MeasureUnit.GRAM)), 4, inventory.items, settings, emptyList(), TODAY)
        assertTrue(s.lines.single().status is LineStatus.Substituted)
        val plan = svc.plan(s)
        assertEquals(50.0, plan.deductions.single { it.item.id == ghee }.amount!!.amount, 1e-9)
    }

    @Test
    fun frozenItemOfUnknownAmountStillNeedsThawing() {
        runBlocking { add("ing.egg", null, storage = StorageType.FREEZER) }
        val s = engine.evaluate(dish(line("ing.egg", 2.0, MeasureUnit.PIECE)), 4, inventory.items, settings.copy(maxMinutes = 60), emptyList(), TODAY)
        assertEquals(RecipeStatus.PROBABLY, s.status)
        assertTrue(s.needsThawing)
        assertEquals(Exclusion.NEEDS_THAWING, s.exclusion)
    }

    @Test
    fun staleAmountIsAskedNotDeducted() = runBlocking<Unit> {
        val eggs = add("ing.egg", Quantity(6.0, MeasureUnit.PIECE), confirmed = TODAY - 30)
        val plan = service.plan(engine.evaluate(dish(line("ing.egg", 2.0, MeasureUnit.PIECE)), 4, inventory.items, settings, emptyList(), TODAY))
        assertTrue(plan.deductions.isEmpty())
        assertEquals(listOf(eggs), plan.ask.map { it.item.id })
    }

    @Test
    fun partialDishUsesUpWhatYouHave() = runBlocking<Unit> {
        val eggs = add("ing.egg", Quantity(1.0, MeasureUnit.PIECE))
        val s = engine.evaluate(dish(line("ing.egg", 3.0, MeasureUnit.PIECE)), 4, inventory.items, settings, emptyList(), TODAY)
        assertEquals(RecipeStatus.PARTIAL, s.status)
        service.cook(service.plan(s), emptySet())
        assertNull(inventory.get(eggs))
    }
}
