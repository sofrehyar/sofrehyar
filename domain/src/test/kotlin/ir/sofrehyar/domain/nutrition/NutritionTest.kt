package ir.sofrehyar.domain.nutrition

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.UnitBridge
import ir.sofrehyar.domain.model.AmountType
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.model.RecipeIngredient
import ir.sofrehyar.domain.recommend.EngineSettings
import ir.sofrehyar.domain.recommend.RecommendationEngine
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Test

class NutritionTest {
    private val catalog = mapOf(
        "grp.chicken" to Ingredient("grp.chicken", "مرغ", "cat.meat", Dimension.MASS, isGroup = true),
        "ing.chicken_breast" to Ingredient("ing.chicken_breast", "سینه مرغ", "cat.meat", Dimension.MASS, parentId = "grp.chicken"),
        "ing.egg" to Ingredient("ing.egg", "تخم‌مرغ", "cat.eggs", Dimension.COUNT, bridge = UnitBridge(gramsPerPiece = 50.0)),
    )

    private fun evaluate(ingredients: List<RecipeIngredient>, servings: Int) =
        RecommendationEngine(catalog, emptyList()).evaluate(
            Recipe("r.test", "نمونه", "", 2, 1, 1, dishType = "غذای تخم‌مرغی", ingredients = ingredients, steps = emptyList()),
            servings, emptyList(), EngineSettings(servings), emptyList(), 0,
        )

    @Test
    fun scaledRecipeShowsBothWholeDishAndPerServingNutrition() {
        val eggs = RecipeIngredient("ing.egg", AmountType.EXACT, 2.0, unit = MeasureUnit.PIECE)
        val two = assertNotNull(Nutrition.estimate(evaluate(listOf(eggs), 2), catalog))
        val four = assertNotNull(Nutrition.estimate(evaluate(listOf(eggs), 4), catalog))

        assertEquals(143.0, two.total.kcal, 0.0001)
        assertEquals(286.0, four.total.kcal, 0.0001)
        assertEquals(two.portion.protein, four.portion.protein, 0.0001)
        assertEquals(four.total.protein / 4, four.portion.protein, 0.0001)
    }

    @Test
    fun ingredientGroupRequiresAnExplicitSupportedMember() {
        val chicken = RecipeIngredient("grp.chicken", AmountType.EXACT, 200.0, unit = MeasureUnit.GRAM)
        val suggestion = evaluate(listOf(chicken), 2)
        assertEquals(
            listOf("ing.chicken_breast"),
            Nutrition.groupOptions(suggestion, catalog).getValue(catalog.getValue("grp.chicken")).map { it.id },
        )
        assertNull(Nutrition.estimate(suggestion, catalog))
        assertNull(Nutrition.estimate(suggestion, catalog, mapOf("grp.chicken" to "ing.egg")))
        val estimate = assertNotNull(Nutrition.estimate(suggestion, catalog, mapOf("grp.chicken" to "ing.chicken_breast")))
        assertEquals(120.0, estimate.portion.kcal, 0.0001)
    }

    @Test
    fun unsupportedRequiredIngredientPreventsShowingPartialTotal() {
        val eggs = RecipeIngredient("ing.egg", AmountType.EXACT, 2.0, unit = MeasureUnit.PIECE)
        val unknown = RecipeIngredient("ing.unknown", AmountType.EXACT, 30.0, unit = MeasureUnit.GRAM)
        assertNull(Nutrition.estimate(evaluate(listOf(eggs, unknown), 2), catalog))
        assertNotNull(Nutrition.estimate(evaluate(listOf(eggs, unknown.copy(optional = true)), 2), catalog))
    }
}
