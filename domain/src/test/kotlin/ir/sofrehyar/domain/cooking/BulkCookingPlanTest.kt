package ir.sofrehyar.domain.cooking

import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.domain.content.RecipeJson
import ir.sofrehyar.domain.model.AmountType
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BulkCookingPlanTest {
    private val bundle = RecipeJson.parse(
        checkNotNull(javaClass.getResourceAsStream("/recipes.json")).bufferedReader().use { it.readText() },
    )
    private val pilots = listOf("rec.gheymeh", "rec.adas_polo", "rec.ash_reshteh").map { id ->
        bundle.recipes.single { it.id == id }
    }

    @Test
    fun parsesAllSupportedCountsInBothScripts() {
        for (count in 20..200) {
            assertEquals(count, BulkCookingPlan.parseServings(count.toString()))
            assertEquals(count, BulkCookingPlan.parseServings(PersianDigits.toPersian(count)))
        }
        assertEquals(101, BulkCookingPlan.parseServings(" ۱0۱ "))
        listOf("", "۱۹", "201", "-20", "2 0", "۲٫۰", "0020").forEach {
            assertNull(BulkCookingPlan.parseServings(it), it)
        }
    }

    @Test
    fun everyPilotRepeatsBaseRecipeIncludingOptionalAndSublinearAmounts() {
        for (recipe in pilots) {
            assertEquals(4, recipe.baseServings)
            for (count in 20..200) {
                val plan = BulkCookingPlan(count, recipe.baseServings)
                val expectedBatches = (count + 3) / 4
                assertEquals(expectedBatches, plan.batches)
                assertEquals(expectedBatches * 4, plan.plannedServings)
                assertEquals((4 - count % 4) % 4, plan.extraServings)
                for (ingredient in recipe.ingredients) {
                    if (ingredient.baseQuantity == null) {
                        assertNull(plan.perBatch(ingredient))
                        assertNull(plan.total(ingredient))
                        continue
                    }
                    val base = assertNotNull(ingredient.baseQuantity)
                    assertEquals(base, plan.perBatch(ingredient)?.minimum)
                    assertEquals(base.copy(amount = base.amount * expectedBatches), plan.total(ingredient)?.minimum)
                }
            }
        }
        assertTrue(pilots.any { recipe -> recipe.ingredients.any { it.optional && it.baseQuantity != null } })
    }

    @Test
    fun scalesBothEndsOfAnOptionalRangeWithoutCombiningBatches() {
        val ranged = pilots.first().ingredients.first().copy(
            amountType = AmountType.RANGE,
            quantity = 100.0,
            quantityMax = 150.0,
            optional = true,
        )
        val plan = BulkCookingPlan(30, 4)
        assertEquals("۱۰۰ گرم تا ۱۵۰ گرم", plan.perBatch(ranged)?.format())
        assertEquals("۸۰۰ گرم تا ۱۲۰۰ گرم", plan.total(ranged)?.format())
    }
}
