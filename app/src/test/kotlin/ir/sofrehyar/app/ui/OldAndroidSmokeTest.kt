package ir.sofrehyar.app.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import ir.sofrehyar.app.feature.inventory.QuickPickScreen
import ir.sofrehyar.app.feature.inventory.QuickPickViewModel
import ir.sofrehyar.app.feature.recipes.BulkCookingCard
import ir.sofrehyar.app.feature.recipes.HomeScreen
import ir.sofrehyar.app.feature.recipes.RecipeDetailScreen
import ir.sofrehyar.app.feature.recipes.RecipeDetailViewModel
import ir.sofrehyar.app.feature.recipes.SuggestionsViewModel
import ir.sofrehyar.app.ui.theme.SofrehyarTheme
import ir.sofrehyar.domain.content.CatalogJson
import ir.sofrehyar.domain.content.RecipeJson
import ir.sofrehyar.domain.fakes.FakeClock
import ir.sofrehyar.domain.fakes.FakeCookingPreferences
import ir.sofrehyar.domain.fakes.FakeSettings
import ir.sofrehyar.domain.fakes.InMemoryCatalog
import ir.sofrehyar.domain.fakes.InMemoryFavorites
import ir.sofrehyar.domain.fakes.InMemoryHistory
import ir.sofrehyar.domain.fakes.InMemoryInventory
import ir.sofrehyar.domain.fakes.InMemoryRecipes
import ir.sofrehyar.domain.inventory.IngredientSearch
import ir.sofrehyar.domain.inventory.InventoryManager
import ir.sofrehyar.domain.recommend.CookingService
import ir.sofrehyar.domain.recommend.EngineSettings
import ir.sofrehyar.domain.recommend.RecommendationEngine
import ir.sofrehyar.domain.recommend.SuggestionsService
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * minSdk is 23. Reviews of similar apps name crashes on older or unusual phones; this renders
 * the main screens on Android 6.0, 7.0 and 8.0 with the real content to catch API-level crashes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23, 24, 26], application = android.app.Application::class)
class OldAndroidSmokeTest {
    @get:Rule val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun asset(name: String) = context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }
    private val bundle = CatalogJson.parse(asset("ingredients.json"))
    private val recipeBundle = RecipeJson.parse(asset("recipes.json"))
    private val catalog = InMemoryCatalog(bundle.categories, bundle.ingredients, bundle.aliases)
    private val recipes = InMemoryRecipes(recipeBundle.recipes, recipeBundle.substitutions)
    private val clock = FakeClock()
    private val inventory = InMemoryInventory()
    private val prefs = FakeCookingPreferences()
    private val favorites = InMemoryFavorites()
    private val history = InMemoryHistory()
    private val service = SuggestionsService(recipes, catalog, inventory, FakeSettings(), prefs, history, clock)
    private val manager = InventoryManager(inventory, catalog, IngredientSearch(catalog), clock)

    @Test fun homeAndQuickPickRender() {
        val home = SuggestionsViewModel(service, prefs, favorites, catalog)
        compose.setContent { SofrehyarTheme { HomeScreen({}, {}, {}, {}, contentError = null, vm = home) } }
        compose.onNodeWithText("انتخاب سریع مواد").assertExists()
        compose.onNodeWithText("بخش ورزشی").assertDoesNotExist()
    }

    @Test fun quickPickRenders() {
        val vm = QuickPickViewModel(catalog, inventory, manager)
        compose.setContent { SofrehyarTheme { QuickPickScreen(onDone = {}, onBack = {}, vm = vm) } }
        compose.onNodeWithText("انتخاب سریع").assertExists()
    }

    @Test fun recipeDetailRenders() {
        val vm = RecipeDetailViewModel(recipes, service, CookingService(inventory, history, catalog, clock), favorites, prefs, inventory, manager, catalog)
        compose.setContent { SofrehyarTheme { RecipeDetailScreen("rec.ghormeh_sabzi", {}, { _, _, _ -> }, {}, vm = vm) } }
        compose.waitForIdle()
        compose.onNodeWithText("مواد لازم").assertExists()
        compose.onNodeWithText("دیدن برآورد ارزش غذایی").assertExists()
        compose.onNodeWithText("دیدن راهنمای دیگ بزرگ").assertDoesNotExist()
    }

    @Test fun cookAndShareRegistersOnceAndOpensCard() {
        val vm = RecipeDetailViewModel(recipes, service, CookingService(inventory, history, catalog, clock), favorites, prefs, inventory, manager, catalog)
        var registrations = 0
        compose.setContent {
            SofrehyarTheme { RecipeDetailScreen("rec.ghormeh_sabzi", {}, { _, _, recorded -> registrations++; recorded() }, {}, vm = vm) }
        }
        compose.onNodeWithText("پختم").performClick()
        compose.onNodeWithText("ثبت پخت و اشتراک‌گذاری کارت").performScrollTo().performClick()
        compose.onNodeWithText("کاسهٔ همسایه").assertExists()
        compose.runOnIdle { assertEquals(1, registrations) }
    }

    @Test fun bulkPilotsShowServingControlsAndSinglePotSteps() {
        val pilots = mapOf(
            "rec.gheymeh" to "خورش قیمه در دیگ بزرگ",
            "rec.adas_polo" to "عدس‌پلو در دیگ بزرگ",
            "rec.ash_reshteh" to "آش رشته در دیگ بزرگ",
        )
        val recipeId = mutableStateOf(pilots.keys.first())
        val engine = RecommendationEngine(bundle.ingredients.associateBy { it.id }, recipeBundle.substitutions)
        val suggestions = recipeBundle.recipes.filter { it.id in pilots }.associate { recipe ->
            recipe.id to engine.evaluate(
                recipe, recipe.baseServings, emptyList(), EngineSettings(recipe.baseServings), emptyList(), 0,
            )
        }
        compose.setContent {
            SofrehyarTheme {
                val suggestion = suggestions.getValue(recipeId.value)
                BulkCookingCard(suggestion.recipe, suggestion.lines)
            }
        }

        for ((id, title) in pilots) {
            compose.runOnIdle { recipeId.value = id }
            compose.onNodeWithText("دیدن راهنمای دیگ بزرگ").performClick()
            compose.onNodeWithText(title).assertExists()
            compose.onNodeWithText("مراحل پیشنهادی برای آزمون در یک دیگ").assertExists()
            compose.onNodeWithText("تعداد نفرات").assertExists()
            compose.onNodeWithText("برآورد خرید برای ۵۰ نفر").assertExists()
            compose.onNodeWithText("۳۰").performClick()
            compose.onNodeWithText("برآورد خرید برای ۳۰ نفر").assertExists()
            compose.onNodeWithText("بستن").performClick()
        }
    }
}
