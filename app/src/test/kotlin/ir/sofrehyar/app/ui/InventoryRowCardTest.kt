package ir.sofrehyar.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ir.sofrehyar.app.feature.inventory.InventoryRowCard
import ir.sofrehyar.app.ui.theme.SofrehyarTheme
import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.inventory.ExpiryState
import ir.sofrehyar.domain.inventory.InventoryRow
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
// A plain Application: this test needs no Hilt graph or database.
@Config(sdk = [35], application = android.app.Application::class)
class InventoryRowCardTest {
    @get:Rule val compose = createComposeRule()

    private val expiredYogurt = InventoryRow(
        item = InventoryItem(
            id = 7, ref = IngredientRef.Catalog("ing.yogurt"), quantity = Quantity(500.0, MeasureUnit.GRAM),
            storage = StorageType.FRIDGE, expiryEpochDay = 99, lastConfirmedEpochDay = 100, createdAtMillis = 0, updatedAtMillis = 0,
        ),
        name = "ماست", categoryId = "cat.dairy", dimension = Dimension.MASS, isCustom = false,
        expiry = ExpiryState.EXPIRED, daysToExpiry = -1, isStale = false, needsDateReminder = false, daysSinceOpened = null,
    )

    @Test
    fun expiredItemShowsWordsNotJustColourAndBothActionsRemoveIt() {
        var removed = 0
        compose.setContent { SofrehyarTheme { InventoryRowCard(expiredYogurt, onOpen = {}, onRemove = { removed++ }) } }
        compose.onNodeWithText("ماست").assertIsDisplayed()
        compose.onNodeWithText("۵۰۰ گرم · یخچال").assertIsDisplayed()
        compose.onNodeWithText("تاریخش گذشته").assertIsDisplayed()
        compose.onNodeWithText("دورش انداختم").performClick()
        compose.onNodeWithText("تمام شد").performClick()
        assertEquals(2, removed)
    }
}
