package ir.sofrehyar.domain.inventory

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.fakes.FakeClock
import ir.sofrehyar.domain.fakes.InMemoryCatalog
import ir.sofrehyar.domain.fakes.InMemoryInventory
import ir.sofrehyar.domain.fakes.TODAY
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.StorageType
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spec tests 1 (add), 2 (edit quantity), 3 (delete), 5 (expiry date) plus error and empty cases. */
class InventoryManagerTest {

    private val clock = FakeClock()
    private val inventory = InMemoryInventory()
    private val catalog = InMemoryCatalog()
    private val search = IngredientSearch(catalog)
    private val manager = InventoryManager(inventory, catalog, search, clock)

    private fun grams(g: Double) = Quantity(g, MeasureUnit.GRAM)
    private fun fridge(q: Quantity?, expiry: Long? = null, purchase: Long? = null) =
        ItemInput(quantity = q, storage = StorageType.FRIDGE, expiryEpochDay = expiry, purchaseEpochDay = purchase)

    private fun saved(r: SaveResult): Long = assertIs<SaveResult.Saved>(r).id
    private fun problems(r: SaveResult): List<InventoryProblem> = assertIs<SaveResult.Rejected>(r).problems

    // ---- 1. Adding ----

    @Test
    fun addCatalogItemStoresWhatTheUserEnteredAndConfirmsToday() = runBlocking<Unit> {
        val id = saved(manager.add(AddTarget.Catalog("ing.chicken_breast"), fridge(grams(800.0), expiry = TODAY + 2)))
        val item = inventory.get(id)!!
        assertEquals(IngredientRef.Catalog("ing.chicken_breast"), item.ref)
        assertEquals(grams(800.0), item.quantity)
        assertEquals(TODAY + 2, item.expiryEpochDay)
        assertEquals(TODAY, item.lastConfirmedEpochDay)
        assertNull(item.purchaseEpochDay)
    }

    @Test
    fun quantityIsOptionalAndUnknownIsNotZero() = runBlocking<Unit> {
        val id = saved(manager.add(AddTarget.Catalog("ing.rice"), ItemInput(null, StorageType.PANTRY)))
        assertNull(inventory.get(id)!!.quantity)
    }

    @Test
    fun groupsRetiredAndUnknownIngredientsCannotBeAdded() = runBlocking<Unit> {
        for (id in listOf("grp.stew_meat", "ing.old_cheese", "ing.nope")) {
            assertEquals(listOf(InventoryProblem.UNKNOWN_INGREDIENT), problems(manager.add(AddTarget.Catalog(id), fridge(null))))
        }
        assertEquals(listOf(InventoryProblem.UNKNOWN_INGREDIENT), problems(manager.add(AddTarget.ExistingCustom(99), fridge(null))))
        assertTrue(inventory.items.isEmpty())
    }

    @Test
    fun newCustomIngredientIsCreatedOnceAndReused() = runBlocking<Unit> {
        val target = AddTarget.NewCustom("  سس   انار ", "cat.other", Dimension.MASS)
        val first = saved(manager.add(target, fridge(null)))
        val second = saved(manager.add(AddTarget.NewCustom("سس‌انار", "cat.other", Dimension.MASS), fridge(null)))
        assertEquals(1, catalog.customs.size)
        assertEquals("سس انار", catalog.customs.single().name)
        assertEquals(inventory.get(first)!!.ref, inventory.get(second)!!.ref)
        // The new custom item is searchable right away.
        assertTrue(search.search("سس").any { it.isCustom })
    }

    @Test
    fun customNameThatIsReallyInTheCatalogIsRedirected() = runBlocking<Unit> {
        // Typed on an Arabic keyboard, with a stray space: still «کره» from the catalog.
        val r = manager.add(AddTarget.NewCustom("كره ", "cat.dairy", Dimension.MASS), fridge(null))
        assertEquals(listOf(InventoryProblem.CUSTOM_MATCHES_CATALOG), problems(r))
        // An alias counts too.
        val r2 = manager.add(AddTarget.NewCustom("بادنجان", "cat.veg", Dimension.MASS), fridge(null))
        assertEquals(listOf(InventoryProblem.CUSTOM_MATCHES_CATALOG), problems(r2))
        assertTrue(catalog.customs.isEmpty())
    }

    @Test
    fun customNameAndCategoryAreValidated() = runBlocking<Unit> {
        assertEquals(
            listOf(InventoryProblem.CUSTOM_NAME_BLANK),
            problems(manager.add(AddTarget.NewCustom("   ", "cat.other", Dimension.MASS), fridge(null))),
        )
        assertEquals(
            listOf(InventoryProblem.CUSTOM_NAME_TOO_LONG),
            problems(manager.add(AddTarget.NewCustom("ا".repeat(41), "cat.other", Dimension.MASS), fridge(null))),
        )
        assertEquals(
            listOf(InventoryProblem.UNKNOWN_CATEGORY),
            problems(manager.add(AddTarget.NewCustom("سماق", "cat.missing", Dimension.MASS), fridge(null))),
        )
    }

    // ---- 2. Editing quantity ----

    @Test
    fun updateQuantityRefreshesConfirmation() = runBlocking<Unit> {
        val id = saved(manager.add(AddTarget.Catalog("ing.potato"), fridge(grams(1000.0))))
        clock.today = TODAY + 5
        saved(manager.updateQuantity(id, Quantity(0.5, MeasureUnit.KILOGRAM)))
        val item = inventory.get(id)!!
        assertEquals(Quantity(0.5, MeasureUnit.KILOGRAM), item.quantity)
        assertEquals(TODAY + 5, item.lastConfirmedEpochDay)
        // Back to unknown is allowed.
        saved(manager.updateQuantity(id, null))
        assertNull(inventory.get(id)!!.quantity)
    }

    @Test
    fun zeroTooLargeAndWrongUnitAreRejected() = runBlocking<Unit> {
        val id = saved(manager.add(AddTarget.Catalog("ing.potato"), fridge(grams(1000.0))))
        assertEquals(listOf(InventoryProblem.QUANTITY_ZERO), problems(manager.updateQuantity(id, grams(0.0))))
        assertEquals(
            listOf(InventoryProblem.QUANTITY_TOO_LARGE),
            problems(manager.updateQuantity(id, Quantity(500.0, MeasureUnit.KILOGRAM))),
        )
        assertEquals(
            listOf(InventoryProblem.UNIT_INCOMPATIBLE),
            problems(manager.updateQuantity(id, Quantity(3.0, MeasureUnit.PIECE))),
        )
        assertEquals(grams(1000.0), inventory.get(id)!!.quantity, "failed edits leave the item untouched")
        assertEquals(listOf(InventoryProblem.ITEM_NOT_FOUND), problems(manager.updateQuantity(404, grams(1.0))))
    }

    @Test
    fun otherDimensionIsAcceptedOnlyWithACatalogBridge() = runBlocking<Unit> {
        // Eggs have gramsPerPiece in the catalog, so grams are usable.
        saved(manager.add(AddTarget.Catalog("ing.egg"), fridge(grams(300.0))))
        // Onions have no bridge: grams would be useless for matching.
        assertEquals(
            listOf(InventoryProblem.UNIT_INCOMPATIBLE),
            problems(manager.add(AddTarget.Catalog("ing.onion"), fridge(grams(500.0)))),
        )
    }

    // ---- 3. Deleting ----

    @Test
    fun removeReturnsSnapshotAndUndoRestoresTheSameItem() = runBlocking<Unit> {
        val id = saved(manager.add(AddTarget.Catalog("ing.yogurt"), fridge(grams(500.0), expiry = TODAY + 1)))
        val snapshot = assertNotNull(manager.remove(id))
        assertNull(inventory.get(id))
        manager.undoRemove(snapshot)
        assertEquals(snapshot, inventory.get(id))
        manager.undoRemove(snapshot) // a double tap on «بازگردانی» does not duplicate
        assertEquals(1, inventory.items.size)
        assertNull(manager.remove(404))
    }

    // ---- 5. Expiry dates ----

    @Test
    fun expiryBeforePurchaseIsRejected() = runBlocking<Unit> {
        val r = manager.add(AddTarget.Catalog("ing.yogurt"), fridge(null, expiry = TODAY - 3, purchase = TODAY - 1))
        assertEquals(listOf(InventoryProblem.EXPIRY_BEFORE_PURCHASE), problems(r))
    }

    @Test
    fun alreadyExpiredItemNeedsConfirmationThenSaves() = runBlocking<Unit> {
        val input = fridge(grams(500.0), expiry = TODAY - 1)
        val r = assertIs<SaveResult.Rejected>(manager.add(AddTarget.Catalog("ing.yogurt"), input))
        assertEquals(listOf(InventoryProblem.ALREADY_EXPIRED), r.problems)
        assertTrue(r.needsConfirmationOnly)
        saved(manager.add(AddTarget.Catalog("ing.yogurt"), input.copy(confirmExpired = true)))
    }

    @Test
    fun impossibleDatesAreRejected() = runBlocking<Unit> {
        fun p(input: ItemInput) = runBlocking { problems(manager.add(AddTarget.Catalog("ing.yogurt"), input)) }
        assertEquals(listOf(InventoryProblem.PURCHASE_IN_FUTURE), p(fridge(null, purchase = TODAY + 1)))
        assertEquals(listOf(InventoryProblem.EXPIRY_TOO_FAR), p(fridge(null, expiry = TODAY + 4000)))
        assertEquals(
            listOf(InventoryProblem.OPENED_BEFORE_PURCHASE),
            p(fridge(null, purchase = TODAY - 1).copy(openedEpochDay = TODAY - 2)),
        )
        assertEquals(listOf(InventoryProblem.OPENED_IN_FUTURE), p(fridge(null).copy(openedEpochDay = TODAY + 1)))
        assertEquals(
            listOf(InventoryProblem.NOTE_TOO_LONG),
            p(fridge(null).copy(note = "ی".repeat(201))),
        )
    }

    @Test
    fun editingAnItemWhoseDateHasSincePassedDoesNotAskAgain() = runBlocking<Unit> {
        val id = saved(manager.add(AddTarget.Catalog("ing.yogurt"), fridge(grams(500.0), expiry = TODAY + 1)))
        clock.today = TODAY + 3
        saved(manager.edit(id, fridge(grams(250.0), expiry = TODAY + 1)))
        assertEquals(grams(250.0), inventory.get(id)!!.quantity)
    }

    @Test
    fun movingBetweenFridgeAndFreezerAsksForTheDateAgain() = runBlocking<Unit> {
        val id = saved(manager.add(AddTarget.Catalog("ing.chicken_breast"), fridge(grams(800.0), expiry = TODAY + 2)))
        val toFreezer = ItemInput(grams(800.0), StorageType.FREEZER, expiryEpochDay = TODAY + 2)
        assertEquals(listOf(InventoryProblem.STORAGE_CHANGED_CHECK_DATE), problems(manager.edit(id, toFreezer)))
        // The user may keep the date, or clear it, once they have looked at it.
        saved(manager.edit(id, toFreezer.copy(expiryEpochDay = null, expiryReviewedAfterStorageChange = true)))
        val item = inventory.get(id)!!
        assertEquals(StorageType.FREEZER, item.storage)
        assertNull(item.expiryEpochDay, "the app never invents a freezer date")
    }

    // ---- 15. Expired items ----

    @Test
    fun removeExpiredRemovesOnlyItemsPastTheirDate() = runBlocking<Unit> {
        val yogurt = saved(manager.add(AddTarget.Catalog("ing.yogurt"), fridge(grams(500.0), expiry = TODAY - 1).copy(confirmExpired = true)))
        val lastDay = saved(manager.add(AddTarget.Catalog("ing.chicken_breast"), fridge(grams(800.0), expiry = TODAY)))
        val noDate = saved(manager.add(AddTarget.Catalog("ing.rice"), ItemInput(null, StorageType.PANTRY)))
        val removed = manager.removeExpired()
        assertEquals(listOf(yogurt), removed.map { it.id })
        assertEquals(setOf(lastDay, noDate), inventory.items.map { it.id }.toSet())
    }

    // ---- Review flow ----

    @Test
    fun reviewAnswersUpdateConfirmQuantityOrRemove() = runBlocking<Unit> {
        val a = saved(manager.add(AddTarget.Catalog("ing.potato"), fridge(grams(1000.0))))
        val b = saved(manager.add(AddTarget.Catalog("ing.onion"), fridge(Quantity(4.0, MeasureUnit.PIECE))))
        val c = saved(manager.add(AddTarget.Catalog("ing.rice"), ItemInput(grams(2000.0), StorageType.PANTRY)))
        clock.today = TODAY + 20
        saved(manager.applyReview(a, ReviewAnswer.StillHave))
        saved(manager.applyReview(b, ReviewAnswer.Less(Quantity(1.0, MeasureUnit.PIECE))))
        saved(manager.applyReview(c, ReviewAnswer.Finished))
        assertEquals(TODAY + 20, inventory.get(a)!!.lastConfirmedEpochDay)
        assertEquals(grams(1000.0), inventory.get(a)!!.quantity)
        assertEquals(Quantity(1.0, MeasureUnit.PIECE), inventory.get(b)!!.quantity)
        assertNull(inventory.get(c))
        assertEquals(listOf(InventoryProblem.ITEM_NOT_FOUND), problems(manager.applyReview(c, ReviewAnswer.Finished)))
    }
}
