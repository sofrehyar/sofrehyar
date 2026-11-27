package ir.sofrehyar.app.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import ir.sofrehyar.app.feature.inventory.AddItemScreen
import ir.sofrehyar.app.feature.inventory.AddItemViewModel
import ir.sofrehyar.app.feature.inventory.ExpiringScreen
import ir.sofrehyar.app.feature.inventory.InventoryScreen
import ir.sofrehyar.app.feature.inventory.InventoryViewModel
import ir.sofrehyar.app.feature.inventory.ItemDetailScreen
import ir.sofrehyar.app.feature.inventory.ItemDetailViewModel
import ir.sofrehyar.app.feature.inventory.ReviewScreen
import ir.sofrehyar.app.feature.inventory.ReviewViewModel
import ir.sofrehyar.app.ui.components.JalaliDatePickerDialog
import ir.sofrehyar.app.ui.theme.SofrehyarTheme
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.fakes.FakeClock
import ir.sofrehyar.domain.fakes.FakeSettings
import ir.sofrehyar.domain.fakes.InMemoryCatalog
import ir.sofrehyar.domain.fakes.InMemoryInventory
import ir.sofrehyar.domain.fakes.TODAY
import ir.sofrehyar.domain.inventory.AddTarget
import ir.sofrehyar.domain.inventory.IngredientSearch
import ir.sofrehyar.domain.inventory.InventoryManager
import ir.sofrehyar.domain.inventory.InventoryOverview
import ir.sofrehyar.domain.inventory.ItemInput
import ir.sofrehyar.domain.inventory.SaveResult
import ir.sofrehyar.domain.model.StorageType
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders each inventory screen with sample data into app/build/screenshots so the council
 * can review the real UI. CI publishes the images to the `screenshots` branch.
 * The sample items exist only in this test; the app never ships demo data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val clock = FakeClock(TODAY - 20)
    private val inventory = InMemoryInventory()
    private val catalog = InMemoryCatalog()
    private val settings = FakeSettings()
    private val search = IngredientSearch(catalog)
    private val manager = InventoryManager(inventory, catalog, search, clock)
    private val overview = InventoryOverview(inventory, catalog, settings, clock)
    private val ids = mutableMapOf<String, Long>()

    private fun add(key: String, id: String, q: Quantity?, storage: StorageType, expiry: Long?, opened: Long? = null) = runBlocking {
        val r = manager.add(
            AddTarget.Catalog(id),
            ItemInput(q, storage, expiryEpochDay = expiry, openedEpochDay = opened, confirmExpired = true),
        )
        ids[key] = (r as SaveResult.Saved).id
    }

    private fun seed() {
        // Two items confirmed 20 days ago, so the review card appears.
        add("onion", "ing.onion", Quantity(4.0, MeasureUnit.PIECE), StorageType.PANTRY, null)
        add("rice", "ing.rice", Quantity(2.0, MeasureUnit.KILOGRAM), StorageType.PANTRY, null)
        clock.today = TODAY
        add("yogurt", "ing.yogurt", Quantity(500.0, MeasureUnit.GRAM), StorageType.FRIDGE, TODAY - 1)
        add("chicken", "ing.chicken_breast", Quantity(800.0, MeasureUnit.GRAM), StorageType.FRIDGE, TODAY + 2)
        add("tomato", "ing.tomato", Quantity(5.0, MeasureUnit.PIECE), StorageType.FRIDGE, TODAY + 3)
        add("egg", "ing.egg", Quantity(6.0, MeasureUnit.PIECE), StorageType.FRIDGE, TODAY + 12)
        add("beef", "ing.beef_stew", null, StorageType.FRIDGE, null, opened = TODAY - 3)
        add("potato", "ing.potato", Quantity(1.0, MeasureUnit.KILOGRAM), StorageType.PANTRY, null)
    }

    private fun save(name: String, dialog: Boolean = false) {
        compose.waitForIdle()
        val node = if (dialog) compose.onNode(isDialog()) else compose.onRoot()
        val bmp = node.captureToImage().asAndroidBitmap()
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun inventory() {
        seed()
        val vm = InventoryViewModel(overview, manager)
        compose.setContent { SofrehyarTheme { InventoryScreen({}, {}, {}, {}, onRemove = {}, onQuickPick = {}, vm = vm) } }
        save("01_inventory")
    }

    @Test fun inventoryEmpty() {
        clock.today = TODAY
        val vm = InventoryViewModel(overview, manager)
        compose.setContent { SofrehyarTheme { InventoryScreen({}, {}, {}, {}, onRemove = {}, onQuickPick = {}, vm = vm) } }
        save("02_inventory_empty")
    }

    @Test fun addItemSearch() {
        clock.today = TODAY
        val vm = AddItemViewModel(search, manager, catalog, clock)
        compose.setContent { SofrehyarTheme { AddItemScreen(onDone = {}, vm = vm) } }
        vm.onQuery("مرغ")
        save("03_add_item_search")
    }

    @Test fun addItemCustom() {
        clock.today = TODAY
        val vm = AddItemViewModel(search, manager, catalog, clock)
        compose.setContent { SofrehyarTheme { AddItemScreen(onDone = {}, vm = vm) } }
        vm.onQuery("لواشک")
        save("04_add_item_custom")
    }

    @Test fun itemDetail() {
        seed()
        val vm = ItemDetailViewModel(overview, manager, catalog, clock)
        compose.setContent { SofrehyarTheme { ItemDetailScreen(ids.getValue("chicken"), onBack = {}, onRemove = {}, vm = vm) } }
        save("05_item_detail")
    }

    @Test fun expiring() {
        seed()
        val vm = InventoryViewModel(overview, manager)
        compose.setContent { SofrehyarTheme { ExpiringScreen({}, {}, {}, {}, vm = vm) } }
        save("06_expiring")
    }

    @Test fun review() {
        seed()
        val vm = ReviewViewModel(overview, manager)
        compose.setContent { SofrehyarTheme { ReviewScreen(onBack = {}, onRemove = {}, vm = vm) } }
        save("07_review")
    }

    @Test fun datePicker() {
        compose.setContent {
            SofrehyarTheme {
                JalaliDatePickerDialog("تاریخ انقضا", TODAY + 3, TODAY, TODAY - 365, TODAY + 3650, {}, {})
            }
        }
        save("08_date_picker", dialog = true)
    }
}
