package ir.sofrehyar.app.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import ir.sofrehyar.app.feature.recipes.FavoritesScreen
import ir.sofrehyar.app.feature.recipes.HomeScreen
import ir.sofrehyar.app.feature.recipes.RecipeDetailScreen
import ir.sofrehyar.app.feature.recipes.RecipeDetailViewModel
import ir.sofrehyar.app.feature.recipes.RecipesScreen
import ir.sofrehyar.app.feature.recipes.SuggestionsViewModel
import ir.sofrehyar.app.ui.theme.SofrehyarTheme
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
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
import ir.sofrehyar.domain.fakes.TODAY
import ir.sofrehyar.domain.inventory.IngredientSearch
import ir.sofrehyar.domain.inventory.InventoryManager
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.recommend.CookingService
import ir.sofrehyar.domain.recommend.SuggestionsService
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Home, recipe list, favourites, recipe detail and the «پختم» dialog, rendered with the real
 * bundled catalog and recipes against a sample inventory that exists only in this test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class RecipeScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun asset(name: String) = context.assets.open(name).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private val bundle = CatalogJson.parse(asset("ingredients.json"))
    private val recipeBundle = RecipeJson.parse(asset("recipes.json"))
    private val catalog = InMemoryCatalog(bundle.categories, bundle.ingredients, bundle.aliases)
    private val recipes = InMemoryRecipes(recipeBundle.recipes, recipeBundle.substitutions)
    private val clock = FakeClock(TODAY)
    private val inventory = InMemoryInventory()
    private val settings = FakeSettings()
    private val prefs = FakeCookingPreferences()
    private val favorites = InMemoryFavorites(setOf("rec.kuku_sibzamini", "rec.adasi"))
    private val history = InMemoryHistory()
    private val service = SuggestionsService(recipes, catalog, inventory, settings, prefs, history, clock)
    private val cooking = CookingService(inventory, history, catalog, clock)
    private val manager = InventoryManager(inventory, catalog, IngredientSearch(catalog), clock)

    private fun add(id: String, q: Quantity?, storage: StorageType, expiry: Long? = null) = runBlocking {
        inventory.insert(
            InventoryItem(
                id = 0, ref = IngredientRef.Catalog(id), quantity = q, storage = storage,
                expiryEpochDay = expiry, lastConfirmedEpochDay = TODAY,
                createdAtMillis = clock.nowMillis(), updatedAtMillis = clock.nowMillis(),
            ),
        )
    }

    private fun seed() {
        add("ing.egg", Quantity(6.0, MeasureUnit.PIECE), StorageType.FRIDGE, TODAY + 10)
        add("ing.potato", Quantity(5.0, MeasureUnit.PIECE), StorageType.PANTRY)
        add("ing.tomato", Quantity(3.0, MeasureUnit.PIECE), StorageType.FRIDGE, TODAY + 2)
        add("ing.onion", Quantity(4.0, MeasureUnit.PIECE), StorageType.PANTRY)
        add("ing.eggplant", Quantity(3.0, MeasureUnit.PIECE), StorageType.FRIDGE, TODAY + 1)
        add("ing.garlic", null, StorageType.PANTRY)
        add("ing.kashk", Quantity(250.0, MeasureUnit.MILLILITER), StorageType.FRIDGE, TODAY + 20)
        add("ing.lentil", Quantity(500.0, MeasureUnit.GRAM), StorageType.PANTRY)
        add("ing.rice", Quantity(2.0, MeasureUnit.KILOGRAM), StorageType.PANTRY)
        add("ing.tomato_paste", null, StorageType.FRIDGE)
        add("ing.chicken_thigh", Quantity(600.0, MeasureUnit.GRAM), StorageType.FREEZER)
    }

    private fun save(name: String, dialog: Boolean = false) {
        compose.waitForIdle()
        val node = if (dialog) compose.onNode(isDialog()) else compose.onRoot()
        val bmp = node.captureToImage().asAndroidBitmap()
        val dir = File(if (name == "13_recipes") "build/reports/store-screenshots" else "build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun suggestionsVm() = SuggestionsViewModel(service, prefs, favorites, catalog)
    private fun detailVm() = RecipeDetailViewModel(recipes, service, cooking, favorites, prefs, inventory, manager, catalog)

    @Test fun home() {
        seed()
        val vm = suggestionsVm()
        compose.setContent { SofrehyarTheme { HomeScreen({}, {}, {}, {}, contentError = null, vm = vm) } }
        save("10_home")
    }

    @Test fun homeEmpty() {
        val vm = suggestionsVm()
        compose.setContent { SofrehyarTheme { HomeScreen({}, {}, {}, {}, contentError = null, vm = vm) } }
        save("11_home_empty")
    }

    @Test fun homeShortOnTime() {
        seed()
        prefs.state.value = prefs.state.value.copy(maxMinutes = 30, servings = 2)
        val vm = suggestionsVm()
        compose.setContent { SofrehyarTheme { HomeScreen({}, {}, {}, {}, contentError = null, vm = vm) } }
        save("12_home_30_minutes")
    }

    @Test fun recipeList() {
        seed()
        val vm = suggestionsVm()
        compose.setContent { SofrehyarTheme { RecipesScreen(onOpenRecipe = {}, vm = vm) } }
        save("13_recipes")
    }

    @Test fun favourites() {
        seed()
        val vm = suggestionsVm()
        compose.setContent { SofrehyarTheme { FavoritesScreen(onOpenRecipe = {}, onBrowse = {}, vm = vm) } }
        save("14_favorites")
    }

    @Test fun recipeDetail() {
        seed()
        val vm = detailVm()
        compose.setContent { SofrehyarTheme { RecipeDetailScreen("rec.kashk_bademjan", {}, { _, _, _ -> }, {}, vm = vm) } }
        save("15_recipe_detail")
    }

    @Test fun recipeDetailPartial() {
        seed()
        val vm = detailVm()
        compose.setContent { SofrehyarTheme { RecipeDetailScreen("rec.gheymeh", {}, { _, _, _ -> }, {}, vm = vm) } }
        save("16_recipe_detail_partial")
    }

    @Test fun cookDialog() {
        seed()
        val vm = detailVm()
        compose.setContent { SofrehyarTheme { RecipeDetailScreen("rec.kuku_sibzamini", {}, { _, _, _ -> }, {}, vm = vm) } }
        compose.waitForIdle()
        vm.startCooking()
        save("17_cook_dialog", dialog = true)
    }

    /** «دارم» adds the missing item with an unknown amount, and the line updates. */
    @Test fun haveButtonAddsTheItem() {
        seed()
        val vm = detailVm()
        compose.setContent { SofrehyarTheme { RecipeDetailScreen("rec.kashk_bademjan", {}, { _, _, _ -> }, {}, vm = vm) } }
        compose.waitForIdle()
        vm.markHave("ing.mint_dried")
        compose.waitForIdle()
        val added = inventory.items.single { (it.ref as IngredientRef.Catalog).ingredientId == "ing.mint_dried" }
        kotlin.test.assertNull(added.quantity)
        save("18_recipe_detail_after_have")
    }

    @Test fun quickPick() {
        runBlocking { inventory.insert(InventoryItem(ref = IngredientRef.Catalog("ing.egg"), quantity = null, storage = StorageType.FRIDGE, lastConfirmedEpochDay = TODAY, createdAtMillis = 0, updatedAtMillis = 0)) }
        val vm = ir.sofrehyar.app.feature.inventory.QuickPickViewModel(catalog, inventory, manager)
        compose.setContent { SofrehyarTheme { ir.sofrehyar.app.feature.inventory.QuickPickScreen(onDone = {}, onBack = {}, vm = vm) } }
        compose.waitForIdle()
        vm.toggle("ing.onion"); vm.toggle("ing.rice"); vm.toggle("ing.tomato")
        save("19_quick_pick")
        vm.save()
        compose.waitForIdle()
        kotlin.test.assertEquals(4, inventory.items.size)
    }

    @Test fun homeEmptyOffersQuickPick() {
        val vm = suggestionsVm()
        compose.setContent { SofrehyarTheme { HomeScreen({}, {}, {}, {}, contentError = null, vm = vm) } }
        compose.onNodeWithText("انتخاب سریع مواد").assertExists()
    }

    @Test fun addItemShowsQuickPickCard() {
        val vm = ir.sofrehyar.app.feature.inventory.AddItemViewModel(IngredientSearch(catalog), manager, catalog, clock)
        compose.setContent { SofrehyarTheme { ir.sofrehyar.app.feature.inventory.AddItemScreen(onDone = {}, vm = vm, onQuickPick = {}) } }
        compose.onNodeWithText("انتخاب سریع چند ماده").assertExists()
        save("20_add_item_quick_pick_card")
    }

    @Test fun atHand() {
        val vm = ir.sofrehyar.app.feature.recipes.AtHandViewModel(service, catalog, inventory, manager)
        compose.setContent { SofrehyarTheme { ir.sofrehyar.app.feature.recipes.AtHandScreen(onBack = {}, onOpenRecipe = { _, _ -> }, vm = vm) } }
        compose.waitForIdle()
        listOf("ing.egg", "ing.tomato", "ing.onion", "ing.potato").forEach(vm::toggle)
        compose.waitUntil(5_000) { vm.state.value.results != null && vm.state.value.picked.size == 4 }
        compose.waitForIdle()
        kotlin.test.assertTrue(vm.state.value.results!!.isNotEmpty())
        kotlin.test.assertTrue(inventory.items.isEmpty(), "nothing is saved")
        save("21_at_hand")
    }

    @Test fun settings() {
        val store = object : ir.sofrehyar.domain.backup.BackupStore {
            override suspend fun export(nowMillis: Long) = throw UnsupportedOperationException()
            override suspend fun replaceAll(data: ir.sofrehyar.domain.backup.BackupData) = 0
        }
        val vm = ir.sofrehyar.app.feature.settings.SettingsViewModel(store, clock)
        compose.setContent { SofrehyarTheme { ir.sofrehyar.app.feature.settings.SettingsScreen(onBack = {}, vm = vm) } }
        compose.onNodeWithText("ذخیره پشتیبان در فایل").assertExists()
        save("22_settings")
    }
}
