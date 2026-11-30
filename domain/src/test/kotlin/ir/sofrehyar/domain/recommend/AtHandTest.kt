package ir.sofrehyar.domain.recommend

import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.domain.fakes.FakeClock
import ir.sofrehyar.domain.fakes.FakeCookingPreferences
import ir.sofrehyar.domain.fakes.FakeSettings
import ir.sofrehyar.domain.fakes.InMemoryCatalog
import ir.sofrehyar.domain.fakes.InMemoryHistory
import ir.sofrehyar.domain.fakes.InMemoryInventory
import ir.sofrehyar.domain.fakes.InMemoryRecipes
import ir.sofrehyar.domain.model.AmountType
import ir.sofrehyar.domain.model.IngredientRole
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.model.RecipeIngredient
import ir.sofrehyar.domain.model.RecipeStep
import ir.sofrehyar.domain.repository.CookingPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** «با دم‌دستی‌ها بپز»: results from ticked items only; the inventory is never touched. */
class AtHandTest {
    private fun line(id: String, q: Double, unit: MeasureUnit) =
        RecipeIngredient(id, AmountType.EXACT, q, null, unit, role = IngredientRole.MAIN)

    private val omelette = Recipe(
        "r.omlet", "املت", "", 2, 5, 15, dishType = "غذای تخم‌مرغی",
        ingredients = listOf(line("ing.egg", 3.0, MeasureUnit.PIECE), line("ing.tomato", 2.0, MeasureUnit.PIECE)),
        steps = listOf(RecipeStep("…")),
    )
    private val polo = Recipe(
        "r.polo", "پلو", "", 4, 10, 40, dishType = "پلو",
        ingredients = listOf(line("ing.rice", 400.0, MeasureUnit.GRAM)),
        steps = listOf(RecipeStep("…")),
    )

    @Test
    fun tickedItemsGiveProbableDishesAndTheInventoryStaysEmpty() = runBlocking<Unit> {
        val inventory = InMemoryInventory()
        val service = SuggestionsService(
            InMemoryRecipes(listOf(omelette, polo)), InMemoryCatalog(), inventory, FakeSettings(),
            FakeCookingPreferences(), InMemoryHistory(), FakeClock(),
        )
        val r = service.tryWith(setOf("ing.egg", "ing.tomato"))
        assertEquals(listOf("املت"), r.main.map { it.recipe.nameFa })
        assertEquals(RecipeStatus.PROBABLY, r.main.single().status, "amounts are unknown")
        assertTrue(inventory.items.isEmpty())
        assertTrue(service.tryWith(emptySet()).main.isEmpty())
    }

    @Test
    fun detailReusesTickedIngredientsAfterChangingServings() = runBlocking<Unit> {
        val service = SuggestionsService(
            InMemoryRecipes(listOf(omelette)), InMemoryCatalog(), InMemoryInventory(), FakeSettings(),
            FakeCookingPreferences(), InMemoryHistory(), FakeClock(),
        )
        val picked = setOf("ing.egg", "ing.tomato")
        val prefs = CookingPreferences()

        assertEquals(RecipeStatus.UNSUITABLE, service.evaluate(omelette, 4, prefs).status)
        val result = service.evaluate(omelette, 4, prefs, picked)
        assertEquals(RecipeStatus.PROBABLY, result.status)
        assertEquals(4, result.servings)
        assertEquals(listOf(6.0, 4.0), result.lines.map { it.need?.amount })
    }
}
