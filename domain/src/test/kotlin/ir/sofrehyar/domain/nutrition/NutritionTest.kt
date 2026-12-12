package ir.sofrehyar.domain.nutrition

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.UnitBridge
import ir.sofrehyar.domain.content.CatalogJson
import ir.sofrehyar.domain.content.RecipeJson
import ir.sofrehyar.domain.model.AmountType
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.model.RecipeIngredient
import ir.sofrehyar.domain.recommend.EngineSettings
import ir.sofrehyar.domain.recommend.RecommendationEngine
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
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
    fun unsupportedRequiredIngredientProducesAnExplicitSubtotal() {
        val eggs = RecipeIngredient("ing.egg", AmountType.EXACT, 2.0, unit = MeasureUnit.PIECE)
        val unknown = RecipeIngredient("ing.unknown", AmountType.EXACT, 30.0, unit = MeasureUnit.GRAM)
        val partial = assertNotNull(Nutrition.estimate(evaluate(listOf(eggs, unknown), 2), catalog))
        assertFalse(partial.isComplete)
        assertEquals(143.0, partial.total.kcal)
        assertEquals(listOf(NutritionGap("ing.unknown", NutritionGapReason.MISSING_REFERENCE)), partial.missingIngredients)
        assertTrue(assertNotNull(Nutrition.estimate(evaluate(listOf(eggs, unknown.copy(optional = true)), 2), catalog)).isComplete)

        val unavailable = Nutrition.assess(evaluate(listOf(unknown), 2), catalog)
        assertNull(unavailable.estimate)
        assertEquals(partial.missingIngredients, unavailable.missingIngredients)
    }

    @Test
    fun mastKhiarIncludesTheYogurtCucumberAndMeasuredMint() {
        val bundle = RecipeJson.parse(readResource("recipes.json"))
        val bundledCatalog = CatalogJson.parse(readResource("ingredients.json")).ingredients.associateBy(Ingredient::id)
        val recipe = bundle.recipes.single { it.id == "rec.mast_khiar" }
        val suggestion = RecommendationEngine(bundledCatalog, bundle.substitutions).evaluate(
            recipe, recipe.baseServings, emptyList(), EngineSettings(recipe.baseServings), emptyList(), 0,
        )
        val estimate = assertNotNull(Nutrition.estimate(suggestion, bundledCatalog))
        // 500 g yogurt, three 200 g reference cucumbers, and one 1.6 g tablespoon of dried mint.
        assertEquals(399.56, estimate.total.kcal, 0.0001)
        assertEquals(99.89, estimate.portion.kcal, 0.0001)
        assertEquals(listOf(NutritionGap("ing.black_pepper", NutritionGapReason.MISSING_AMOUNT)), estimate.missingIngredients)
    }

    @Test
    fun everyBundledRecipeReturnsAvailableDataOrExplicitGaps() {
        val bundle = RecipeJson.parse(readResource("recipes.json"))
        val bundledCatalog = CatalogJson.parse(readResource("ingredients.json")).ingredients.associateBy(Ingredient::id)
        val engine = RecommendationEngine(bundledCatalog, bundle.substitutions)
        val assessments = bundle.recipes.associate { recipe ->
            val servings = recipe.baseServings
            val suggestion = engine.evaluate(recipe, servings, emptyList(), EngineSettings(servings), emptyList(), 0)
            recipe.id to Nutrition.assess(suggestion, bundledCatalog)
        }
        assertTrue(assessments.size >= 500)
        for ((id, assessment) in assessments) {
            val estimate = assessment.estimate
            if (estimate == null) {
                assertTrue(assessment.missingIngredients.isNotEmpty(), id)
            } else {
                assertTrue(estimate.total.kcal.isFinite(), id)
                assertEquals(assessment.missingIngredients, estimate.missingIngredients, id)
            }
        }
    }

    private fun readResource(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/$name")).bufferedReader().use { it.readText() }
}
