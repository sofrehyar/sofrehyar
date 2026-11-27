package ir.sofrehyar.domain.inventory

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.fakes.FakeClock
import ir.sofrehyar.domain.fakes.FakeSettings
import ir.sofrehyar.domain.fakes.InMemoryCatalog
import ir.sofrehyar.domain.fakes.InMemoryInventory
import ir.sofrehyar.domain.fakes.TODAY
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.InventorySettings
import ir.sofrehyar.domain.model.StorageType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Council QA round 1: custom items through every operation, plus edge cases. */
class CustomAndEdgeCaseTest {

    private val clock = FakeClock()
    private val inventory = InMemoryInventory()
    private val catalog = InMemoryCatalog()
    private val settings = FakeSettings()
    private val search = IngredientSearch(catalog)
    private val manager = InventoryManager(inventory, catalog, search, clock)
    private val overview = InventoryOverview(inventory, catalog, settings, clock)

    private fun saved(r: SaveResult) = assertIs<SaveResult.Saved>(r).id
    private fun problems(r: SaveResult) = assertIs<SaveResult.Rejected>(r).problems

    private suspend fun addCustom(expiry: Long? = null): Long = saved(
        manager.add(
            AddTarget.NewCustom("سس انار", "cat.other", Dimension.VOLUME),
            ItemInput(Quantity(500.0, MeasureUnit.MILLILITER), StorageType.PANTRY, expiryEpochDay = expiry),
        ),
    )

    @Test
    fun customItemCanBeEditedAndKeepsItsOwnDimension() = runBlocking<Unit> {
        val id = addCustom()
        saved(manager.updateQuantity(id, Quantity(0.25, MeasureUnit.LITER)))
        assertEquals(Quantity(0.25, MeasureUnit.LITER), inventory.get(id)!!.quantity)
        // Custom items have no catalog bridge, so another dimension is refused.
        assertEquals(listOf(InventoryProblem.UNIT_INCOMPATIBLE), problems(manager.updateQuantity(id, Quantity(200.0, MeasureUnit.GRAM))))
        assertEquals(listOf(InventoryProblem.QUANTITY_ZERO), problems(manager.updateQuantity(id, Quantity(0.0, MeasureUnit.LITER))))
        saved(manager.edit(id, ItemInput(null, StorageType.PANTRY, expiryEpochDay = TODAY + 30, note = "باز شده")))
        val item = inventory.get(id)!!
        assertNull(item.quantity)
        assertEquals(TODAY + 30, item.expiryEpochDay)
        assertEquals("باز شده", item.note)
        assertIs<IngredientRef.Custom>(item.ref)
    }

    @Test
    fun customItemExpiryRulesAndRemovalWorkLikeCatalogItems() = runBlocking<Unit> {
        val id = addCustom(expiry = TODAY + 1)
        val row = overview.rows().single()
        assertTrue(row.isCustom)
        assertEquals("سس انار", row.name)
        assertEquals(ExpiryState.SOON, row.expiry)
        assertEquals(listOf("سس انار"), overview.observeExpiring().first().soon.map { it.name })
        val snapshot = manager.remove(id)!!
        assertTrue(inventory.items.isEmpty())
        manager.undoRemove(snapshot)
        assertEquals(snapshot, inventory.get(id))
        assertEquals(1, catalog.customs.size, "removing the item keeps the custom ingredient for next time")
    }

    @Test
    fun editRejectsMissingItemZeroAndNewlyPastDateUntilConfirmed() = runBlocking<Unit> {
        val q = Quantity(500.0, MeasureUnit.GRAM)
        assertEquals(listOf(InventoryProblem.ITEM_NOT_FOUND), problems(manager.edit(404, ItemInput(q, StorageType.FRIDGE))))
        val id = saved(manager.add(AddTarget.Catalog("ing.yogurt"), ItemInput(q, StorageType.FRIDGE, expiryEpochDay = TODAY + 3)))
        assertEquals(
            listOf(InventoryProblem.QUANTITY_ZERO),
            problems(manager.edit(id, ItemInput(Quantity(0.0, MeasureUnit.GRAM), StorageType.FRIDGE, expiryEpochDay = TODAY + 3))),
        )
        val pastDate = ItemInput(q, StorageType.FRIDGE, expiryEpochDay = TODAY - 2)
        assertEquals(listOf(InventoryProblem.ALREADY_EXPIRED), problems(manager.edit(id, pastDate)))
        saved(manager.edit(id, pastDate.copy(confirmExpired = true)))
    }

    @Test
    fun availabilityCombinesExpiryAndStaleness() {
        val s = InventorySettings()
        val q = Quantity(500.0, MeasureUnit.GRAM)
        fun item(expiry: Long?, confirmed: Long) = InventoryItem(
            ref = IngredientRef.Catalog("ing.yogurt"), quantity = q, storage = StorageType.FRIDGE,
            expiryEpochDay = expiry, lastConfirmedEpochDay = confirmed, createdAtMillis = 0, updatedAtMillis = 0,
        )
        // Expired with a fresh quantity is still unusable: expiry wins.
        assertEquals(Availability.Unusable, InventoryRules.availability(item(TODAY - 1, TODAY), TODAY, s))
        assertEquals(Availability.UnknownAmount, InventoryRules.availability(item(TODAY + 30, TODAY - 14), TODAY, s))
        assertEquals(Availability.Known(q), InventoryRules.availability(item(TODAY, TODAY - 13), TODAY, s))
        assertEquals(Availability.UnknownAmount, InventoryRules.availability(item(null, TODAY).copy(quantity = null), TODAY, s))
    }

    @Test
    fun staleBoundaryFollowsTheSettingInTheReviewQueue() = runBlocking<Unit> {
        settings.state.value = InventorySettings(staleDays = 7)
        saved(manager.add(AddTarget.Catalog("ing.rice"), ItemInput(null, StorageType.PANTRY)))
        clock.today = TODAY + 6
        assertTrue(overview.reviewQueue().isEmpty())
        clock.today = TODAY + 7
        assertEquals(1, overview.reviewQueue().size)
    }

    @Test
    fun blankOrZwnjOnlyQueriesShowEverythingInTheListAndNothingInSearch() = runBlocking<Unit> {
        saved(manager.add(AddTarget.Catalog("ing.rice"), ItemInput(null, StorageType.PANTRY)))
        saved(manager.add(AddTarget.Catalog("ing.potato"), ItemInput(null, StorageType.PANTRY)))
        for (q in listOf("", "   ", "‌", " ‌ ")) {
            assertEquals(2, overview.observeRows(MutableStateFlow(InventoryFilter(query = q))).first().size, "list query «$q»")
            assertTrue(search.search(q).isEmpty(), "search query «$q»")
        }
    }

    @Test
    fun reusingACustomItemKeepsItsOwnDimension() = runBlocking<Unit> {
        addCustom() // «سس انار» as VOLUME
        // Same name typed again with the form left on MASS: the existing VOLUME item is reused,
        // so a quantity in grams is refused rather than stored against a volume item.
        val r = manager.add(
            AddTarget.NewCustom("سس‌انار", "cat.other", Dimension.MASS),
            ItemInput(Quantity(200.0, MeasureUnit.GRAM), StorageType.PANTRY),
        )
        assertEquals(listOf(InventoryProblem.UNIT_INCOMPATIBLE), problems(r))
        saved(
            manager.add(
                AddTarget.NewCustom("سس‌انار", "cat.other", Dimension.MASS),
                ItemInput(Quantity(1.0, MeasureUnit.CUP), StorageType.PANTRY),
            ),
        )
        assertEquals(1, catalog.customs.size)
    }

    @Test
    fun aGroupNameCannotBecomeACustomItem() = runBlocking<Unit> {
        val r = manager.add(AddTarget.NewCustom("گوشت خورشتی", "cat.protein", Dimension.MASS), ItemInput(null, StorageType.FRIDGE))
        assertEquals(listOf(InventoryProblem.CUSTOM_IS_GROUP), problems(r))
        assertTrue(catalog.customs.isEmpty())
    }

    @Test
    fun searchHitsCarryTheDimensionSoTheFormCanPickAUnit() = runBlocking<Unit> {
        assertEquals(Dimension.COUNT, search.search("تخم").first().dimension)
        assertEquals(Dimension.MASS, search.search("برنج").first().dimension)
    }
}
