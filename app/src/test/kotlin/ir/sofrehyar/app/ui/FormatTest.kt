package ir.sofrehyar.app.ui

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.inventory.ExpiryState
import ir.sofrehyar.domain.inventory.InventoryRow
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FormatTest {

    private fun row(
        state: ExpiryState,
        days: Long?,
        q: Quantity? = null,
        storage: StorageType = StorageType.FRIDGE,
        opened: Long? = null,
        reminder: Boolean = false,
    ) = InventoryRow(
        item = InventoryItem(
            ref = IngredientRef.Catalog("ing.x"), quantity = q, storage = storage,
            expiryEpochDay = days?.let { 100 + it }, lastConfirmedEpochDay = 100, createdAtMillis = 0, updatedAtMillis = 0,
        ),
        name = "ماست", categoryId = "cat.dairy", dimension = Dimension.MASS, isCustom = false,
        expiry = state, daysToExpiry = days, isStale = false, needsDateReminder = reminder, daysSinceOpened = opened,
    )

    @Test
    fun expiryChipsUsePlainWordsAndTheRightTone() {
        assertEquals(ChipText("تاریخش گذشته", Tone.RED), Format.expiryChip(row(ExpiryState.EXPIRED, -1)))
        assertEquals(ChipText("امروز روز آخر است", Tone.AMBER), Format.expiryChip(row(ExpiryState.LAST_DAY, 0)))
        assertEquals(ChipText("فردا", Tone.AMBER), Format.expiryChip(row(ExpiryState.SOON, 1)))
        assertEquals(ChipText("پس‌فردا", Tone.AMBER), Format.expiryChip(row(ExpiryState.SOON, 2)))
        assertEquals(ChipText("۵ روز مانده", Tone.NEUTRAL), Format.expiryChip(row(ExpiryState.WATCH, 5)))
        assertEquals(ChipText("۱۲ روز مانده", Tone.NEUTRAL), Format.expiryChip(row(ExpiryState.FINE, 12)))
        assertNull(Format.expiryChip(row(ExpiryState.NO_DATE, null)))
    }

    @Test
    fun subtitlesMatchTheDesign() {
        assertEquals("۵۰۰ گرم، یخچال", Format.subtitle(row(ExpiryState.SOON, 2, Quantity(500.0, MeasureUnit.GRAM))))
        assertEquals(
            "مقدار ثبت نشده، یخچال، باز شده از ۳ روز پیش",
            Format.subtitle(row(ExpiryState.NO_DATE, null, opened = 3)),
        )
        assertEquals(
            "۱ کیلوگرم، کابینت، بدون تاریخ انقضا",
            Format.subtitle(row(ExpiryState.NO_DATE, null, Quantity(1.0, MeasureUnit.KILOGRAM), StorageType.PANTRY)),
        )
        // A cold item that needs a date gets the reminder line instead of «بدون تاریخ انقضا».
        assertEquals("مقدار ثبت نشده، یخچال", Format.subtitle(row(ExpiryState.NO_DATE, null, reminder = true)))
    }

    @Test
    fun relativeDays() {
        assertEquals("از دیروز", Format.expiredSince(-1))
        assertEquals("از ۴ روز پیش", Format.expiredSince(-4))
        assertEquals("امروز", Format.daysAgo(0))
        assertEquals("دیروز", Format.daysAgo(1))
        assertEquals("۹ روز پیش", Format.daysAgo(9))
        assertEquals("جمعه ۶ آذر ۱۴۰۵", Format.date(20_784))
    }

    @Test
    fun backStackRoutesSurviveSaving() {
        val routes = listOf(
            Route.TabRoot(Tab.HOME), Route.TabRoot(Tab.INVENTORY), Route.AddItem,
            Route.ItemDetail(42), Route.Expiring, Route.Review, Route.RecipeDetail("rec.kuku_sibzamini"), Route.QuickPick, Route.AtHand, Route.Settings,
        )
        for (r in routes) assertEquals(r, Route.decode(r.encode()))
        assertNull(Route.decode("item:abc"))
        assertNull(Route.decode("something-else"))
    }
}
