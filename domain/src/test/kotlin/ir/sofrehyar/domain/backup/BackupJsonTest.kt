package ir.sofrehyar.domain.backup

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.JsonException
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.repository.CookingPreferences
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BackupJsonTest {
    private val data = BackupData(
        createdAtMillis = 1_795_000_000_000,
        customIngredients = listOf(CustomIngredient(7, "لواشک \"خانگی\"\nترش", "cat.other", Dimension.MASS)),
        inventory = listOf(
            InventoryItem(
                ref = IngredientRef.Catalog("ing.egg"), quantity = Quantity(6.0, MeasureUnit.PIECE), storage = StorageType.FRIDGE,
                expiryEpochDay = 20_790, lastConfirmedEpochDay = 20_784, note = "برای کوکو", createdAtMillis = 1, updatedAtMillis = 2,
            ),
            InventoryItem(
                ref = IngredientRef.Custom(7), quantity = null, storage = StorageType.PANTRY, openedEpochDay = 20_780,
                lastConfirmedEpochDay = 20_784, createdAtMillis = 3, updatedAtMillis = 4,
            ),
            InventoryItem(
                ref = IngredientRef.Catalog("ing.rice"), quantity = Quantity(1.5, MeasureUnit.KILOGRAM), storage = StorageType.PANTRY,
                lastConfirmedEpochDay = 20_784, createdAtMillis = 5, updatedAtMillis = 6,
            ),
        ),
        favorites = listOf("rec.adasi", "rec.kuku_sibzamini"),
        history = listOf(HistoryRow("rec.adasi", "عدسی", 4, 1_794_000_000_000, 20_770), HistoryRow(null, "غذای حذف‌شده", 2, 5, 0)),
        preferences = CookingPreferences(servings = 3, maxMinutes = 45, staples = setOf("ing.salt", "ing.water"), excluded = setOf("ing.mushroom")),
    )

    @Test
    fun roundTripKeepsEverything() {
        val back = BackupJson.decode(BackupJson.encode(data))
        assertEquals(data, back)
        assertEquals(BackupSummary(3, 1, 2, 2), back.summary)
    }

    @Test
    fun refusesOtherFilesBeforeAnythingChanges() {
        assertFailsWith<JsonException> { BackupJson.decode("not json") }
        assertFailsWith<JsonException> { BackupJson.decode("""{"app":"other","backupVersion":1}""") }
        assertFailsWith<JsonException> { BackupJson.decode(BackupJson.encode(data).replace("\"backupVersion\":1", "\"backupVersion\":9")) }
        assertFailsWith<JsonException> { BackupJson.decode(BackupJson.encode(data).replace("\"custom\":7", "\"custom\":8")) }
    }
}
