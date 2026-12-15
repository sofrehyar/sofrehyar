package ir.sofrehyar.domain.nutrition

import ir.sofrehyar.domain.content.CatalogJson
import ir.sofrehyar.domain.content.RecipeJson
import ir.sofrehyar.domain.recommend.EngineSettings
import ir.sofrehyar.domain.recommend.RecipeStatus
import ir.sofrehyar.domain.recommend.RecommendationEngine
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SportsRankingTest {
    private fun read(name: String) =
        checkNotNull(javaClass.getResourceAsStream("/$name")).bufferedReader().use { it.readText() }

    private val catalog = CatalogJson.parse(read("ingredients.json")).ingredients.associateBy { it.id }
    private val bundle = RecipeJson.parse(read("recipes.json"))
    private val engine = RecommendationEngine(catalog, bundle.substitutions)

    private fun suggestion(id: String) = engine.evaluate(
        bundle.recipes.single { it.id == id },
        4, emptyList(), EngineSettings(4), emptyList(), 0,
    ).copy(status = RecipeStatus.PROBABLY)

    @Test fun changingGoalReordersTheSameBundledRecipes() {
        val suggestions = listOf("rec.nimroo", "rec.omlet", "rec.mast_khiar").map(::suggestion)
        val gain = rankForSports(suggestions, catalog, SportsGoal.GAIN)
        val loss = rankForSports(suggestions, catalog, SportsGoal.LOSS)
        val maintain = rankForSports(suggestions, catalog, SportsGoal.MAINTAIN)

        assertEquals(listOf("rec.omlet", "rec.nimroo", "rec.mast_khiar"), gain.ranked.map { it.first.recipe.id })
        assertEquals(listOf("rec.mast_khiar", "rec.nimroo", "rec.omlet"), loss.ranked.map { it.first.recipe.id })
        assertTrue(gain.ranked.all { !it.second.isComplete })
        assertEquals(suggestions, maintain.remaining)
    }

    @Test fun missingMainIngredientsDontMakeADishLookLowCalorie() {
        val gheymeh = suggestion("rec.gheymeh")
        assertTrue(Nutrition.assess(gheymeh, catalog).missingIngredients.any { it.ingredientId == "grp.stew_meat" })

        val result = rankForSports(listOf(gheymeh, suggestion("rec.nimroo")), catalog, SportsGoal.LOSS)
        assertEquals(listOf("rec.nimroo"), result.ranked.map { it.first.recipe.id })
        assertEquals(listOf(gheymeh), result.remaining)
    }
}
