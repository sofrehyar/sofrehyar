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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spec test 4 (search) and 15 (expired items never count), plus the rules behind the screens. */
class InventoryReadTest {

    private val clock = FakeClock()
    private val inventory = InMemoryInventory()
    private val catalog = InMemoryCatalog()
    private val settings = FakeSettings()
    private val search = IngredientSearch(catalog)
    private val manager = InventoryManager(inventory, catalog, search, clock)
    private val overview = InventoryOverview(inventory, catalog, settings, clock)
    private val s = InventorySettings()

    private fun item(expiry: Long?, lastConfirmed: Long = TODAY, storage: StorageType = StorageType.FRIDGE) =
        InventoryItem(
            ref = IngredientRef.Catalog("ing.yogurt"), quantity = null, storage = storage,
            expiryEpochDay = expiry, lastConfirmedEpochDay = lastConfirmed, createdAtMillis = 0, updatedAtMillis = 0,
        )

    // ---- Expiry buckets (W = 3) ----

    @Test
    fun expiryBucketsAtEveryBoundary() {
        val cases = mapOf(
            null to ExpiryState.NO_DATE,
            TODAY - 1 to ExpiryState.EXPIRED,
            TODAY to ExpiryState.LAST_DAY,
            TODAY + 1 to ExpiryState.SOON,
            TODAY + 3 to ExpiryState.SOON,
            TODAY + 4 to ExpiryState.WATCH,
            TODAY + 6 to ExpiryState.WATCH,
            TODAY + 7 to ExpiryState.FINE,
        )
        for ((expiry, state) in cases) assertEquals(state, InventoryRules.expiryState(expiry, TODAY, s), "expiry $expiry")
        assertEquals(ExpiryState.SOON, InventoryRules.expiryState(TODAY + 5, TODAY, InventorySettings(warnDays = 5)))
    }

    @Test
    fun expiredItemsAreNeverUsableButTheLastDayIs() {
        assertFalse(InventoryRules.expiryState(item(TODAY - 1), TODAY, s).isUsable)
        assertTrue(InventoryRules.expiryState(item(TODAY), TODAY, s).isUsable)
        assertTrue(InventoryRules.expiryState(item(null), TODAY, s).isUsable)
    }

    @Test
    fun quantityBecomesUnknownAfterNDaysWithoutConfirmation() {
        val q = Quantity(500.0, MeasureUnit.GRAM)
        val fresh = item(null, lastConfirmed = TODAY - 13).copy(quantity = q)
        val stale = item(null, lastConfirmed = TODAY - 14).copy(quantity = q)
        assertEquals(q, InventoryRules.effectiveQuantity(fresh, TODAY, s))
        assertNull(InventoryRules.effectiveQuantity(stale, TODAY, s))
        assertTrue(InventoryRules.isStale(stale, TODAY, s))
    }

    @Test
    fun dateReminderOnlyForColdHighRiskItemsWithoutDate() = runBlocking<Unit> {
        val protein = catalog.category("cat.protein")
        val grain = catalog.category("cat.grain")
        assertTrue(InventoryRules.needsDateReminder(item(null), protein))
        assertFalse(InventoryRules.needsDateReminder(item(TODAY + 2), protein))
        assertFalse(InventoryRules.needsDateReminder(item(null, storage = StorageType.PANTRY), protein))
        assertFalse(InventoryRules.needsDateReminder(item(null), grain))
    }

    // ---- 4. Search ----

    @Test
    fun searchFindsByPrefixWordAliasAndKeyboardVariants() = runBlocking<Unit> {
        assertEquals("سیب‌زمینی", search.search("سیب").first().name)
        assertEquals("سیب‌زمینی", search.search("سیب زمینی").first().name)
        assertEquals(setOf("سینه مرغ", "تخم‌مرغ"), search.search("مرغ").map { it.name }.toSet())
        val alias = search.search("بادنجان").first()
        assertEquals("بادمجان", alias.name)
        assertEquals("بادنجان", alias.matchedAlias)
        assertEquals("کره", search.search("كره").first().name)
        assertEquals("گوجه‌فرنگی", search.search("گوجه").single().name, "name and alias hits merge into one row")
    }

    @Test
    fun searchHidesGroupsAndRetiredAndHandlesEmptyQuery() = runBlocking<Unit> {
        assertTrue(search.search("گوشت").none { it.name == "گوشت خورشتی" })
        assertTrue(search.search("گوشت").isNotEmpty())
        assertTrue(search.search("پنیر").isEmpty())
        assertTrue(search.search("").isEmpty())
        assertTrue(search.search("   ").isEmpty())
        assertTrue(search.search("زرشک").isEmpty())
    }

    @Test
    fun searchIncludesCustomItemsAfterTheyAreAdded() = runBlocking<Unit> {
        assertTrue(search.search("لواشک").isEmpty())
        manager.add(AddTarget.NewCustom("لواشک", "cat.other", Dimension.MASS), ItemInput(null, StorageType.PANTRY))
        val hit = search.search("لواش").single()
        assertTrue(hit.isCustom)
    }

    // ---- Screens ----

    private suspend fun seed(): Map<String, Long> {
        suspend fun add(id: String, expiry: Long?, storage: StorageType = StorageType.FRIDGE, q: Quantity? = null) =
            (
                manager.add(
                    AddTarget.Catalog(id),
                    ItemInput(q, storage, expiryEpochDay = expiry, confirmExpired = true),
                ) as SaveResult.Saved
                ).id
        return mapOf(
            "yogurt" to add("ing.yogurt", TODAY - 1),
            "chicken" to add("ing.chicken_breast", TODAY + 2),
            "butter" to add("ing.butter", TODAY),
            "potato" to add("ing.potato", null),
            "rice" to add("ing.rice", null, StorageType.PANTRY),
            "eggs" to add("ing.egg", TODAY + 10),
            "beef" to add("ing.beef_stew", TODAY + 60, StorageType.FREEZER),
        )
    }

    @Test
    fun rowsAreOrderedByUrgencyThenAlphabetically() = runBlocking<Unit> {
        seed()
        val names = overview.observeRows(MutableStateFlow(InventoryFilter())).first().map { it.name }
        assertEquals(
            listOf("ماست", "کره", "سینه مرغ", "تخم‌مرغ", "گوشت گوساله خورشتی", "برنج", "سیب‌زمینی"),
            names,
        )
    }

    @Test
    fun filtersByStorageQueryAndExpiring() = runBlocking<Unit> {
        seed()
        suspend fun names(f: InventoryFilter) = overview.observeRows(MutableStateFlow(f)).first().map { it.name }
        assertEquals(listOf("گوشت گوساله خورشتی"), names(InventoryFilter(storage = StorageType.FREEZER)))
        assertEquals(listOf("سینه مرغ", "تخم‌مرغ"), names(InventoryFilter(query = "مرغ")))
        assertEquals(listOf("ماست", "کره", "سینه مرغ"), names(InventoryFilter(expiringOnly = true)))
        assertEquals(emptyList(), names(InventoryFilter(query = "زعفران")))
    }

    @Test
    fun expiringScreenGroups() = runBlocking<Unit> {
        seed()
        val g = overview.observeExpiring().first()
        assertEquals(listOf("ماست"), g.expired.map { it.name })
        assertEquals(listOf("کره"), g.lastDay.map { it.name })
        assertEquals(listOf("سینه مرغ"), g.soon.map { it.name })
    }

    @Test
    fun expiringGroupsFollowTheWarnSetting() = runBlocking<Unit> {
        seed()
        settings.state.value = InventorySettings(warnDays = 10)
        assertEquals(listOf("سینه مرغ", "تخم‌مرغ"), overview.observeExpiring().first().soon.map { it.name })
    }

    @Test
    fun emptyInventoryGivesEmptyScreens() = runBlocking<Unit> {
        assertTrue(overview.observeRows(MutableStateFlow(InventoryFilter())).first().isEmpty())
        assertTrue(overview.observeExpiring().first().isEmpty)
        assertTrue(overview.reviewQueue().isEmpty())
    }

    @Test
    fun reviewQueueHasStaleUnexpiredItemsRiskyFirst() = runBlocking<Unit> {
        val ids = seed()
        clock.today = TODAY + 15
        val queue = overview.reviewQueue().map { it.item.id }
        // By now yogurt, butter, chicken and eggs have expired and live on their own card.
        // Left: beef (protein, high risk) first, then rice and potato alphabetically.
        assertEquals(listOf(ids["beef"], ids["rice"], ids["potato"]), queue)
        manager.applyReview(ids["beef"]!!, ReviewAnswer.StillHave)
        assertEquals(listOf(ids["rice"], ids["potato"]), overview.reviewQueue().map { it.item.id })
    }

    @Test
    fun rowsShowReminderStalenessAndOpenedDays() = runBlocking<Unit> {
        val id = (
            manager.add(
                AddTarget.Catalog("ing.chicken_breast"),
                ItemInput(null, StorageType.FRIDGE, openedEpochDay = TODAY - 3),
            ) as SaveResult.Saved
            ).id
        val row = overview.rows().single { it.item.id == id }
        assertTrue(row.needsDateReminder)
        assertEquals(3L, row.daysSinceOpened)
        assertFalse(row.isStale)
        assertNull(row.daysToExpiry)
    }
}
