package ir.sofrehyar.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.core.data.content.ContentGate
import ir.sofrehyar.core.data.db.CookingHistoryEntity
import ir.sofrehyar.core.data.db.SofrehyarDatabase
import ir.sofrehyar.core.data.repository.RoomBackupStore
import ir.sofrehyar.core.data.repository.RoomCatalogRepository
import ir.sofrehyar.core.data.repository.RoomCatalogStore
import ir.sofrehyar.core.data.repository.RoomInventoryRepository
import ir.sofrehyar.domain.backup.BackupJson
import ir.sofrehyar.domain.content.CatalogJson
import ir.sofrehyar.domain.content.CatalogSync
import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.repository.CookingPreferences
import ir.sofrehyar.domain.repository.CookingPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Backup → change everything → restore gives back exactly the backed-up data, in one transaction. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: SofrehyarDatabase
    private lateinit var inventory: RoomInventoryRepository
    private lateinit var catalog: RoomCatalogRepository
    private lateinit var store: RoomBackupStore
    private val prefs = object : CookingPreferencesRepository {
        val state = MutableStateFlow(CookingPreferences())
        override fun observe(): Flow<CookingPreferences> = state
        override suspend fun setServings(servings: Int) { state.value = state.value.copy(servings = servings) }
        override suspend fun setMaxMinutes(minutes: Int?) { state.value = state.value.copy(maxMinutes = minutes) }
        override suspend fun setAll(prefs: CookingPreferences) { state.value = prefs }
    }

    @Before fun open() = runTest {
        db = SofrehyarDatabase.inMemory(context)
        inventory = RoomInventoryRepository(db)
        catalog = RoomCatalogRepository(db, ContentGate.alreadyOpen())
        CatalogSync(RoomCatalogStore(db, catalog)).sync(CatalogJson.parse(File("../../content/ingredients.json").readText()))
        store = RoomBackupStore(db, inventory, catalog, prefs)
    }

    @After fun close() = db.close()

    private fun item(ref: IngredientRef, q: Quantity?) = InventoryItem(
        ref = ref, quantity = q, storage = StorageType.FRIDGE, lastConfirmedEpochDay = 20_784, createdAtMillis = 1, updatedAtMillis = 2,
    )

    @Test fun restoreGivesBackExactlyWhatWasSaved() = runTest {
        val custom = catalog.insertCustom(CustomIngredient(0, "لواشک", "cat.other", Dimension.MASS))
        inventory.insert(item(IngredientRef.Catalog("ing.egg"), Quantity(6.0, MeasureUnit.PIECE)))
        inventory.insert(item(IngredientRef.Custom(custom), null))
        db.historyDao().insert(CookingHistoryEntity(0, null, "عدسی", 4, 1_000, 20_780))
        prefs.setAll(CookingPreferences(servings = 2, maxMinutes = 30))
        val saved = BackupJson.encode(store.export(nowMillis = 5_000))

        // Change everything.
        inventory.getAll().forEach { inventory.delete(it.id) }
        inventory.insert(item(IngredientRef.Catalog("ing.rice"), null))
        db.historyDao().clear()
        prefs.setAll(CookingPreferences())

        val skipped = store.replaceAll(BackupJson.decode(saved))
        assertEquals(0, skipped)
        val names = inventory.getAll().map { (it.ref as? IngredientRef.Catalog)?.ingredientId ?: catalog.customIngredient((it.ref as IngredientRef.Custom).customId)!!.name }
        assertEquals(setOf("ing.egg", "لواشک"), names.toSet())
        assertEquals(1, db.historyDao().all().size)
        assertEquals(CookingPreferences(servings = 2, maxMinutes = 30), prefs.state.value)
    }

    @Test fun unknownIngredientsAreSkippedNotFatal() = runTest {
        val data = store.export(1).copy(inventory = listOf(item(IngredientRef.Catalog("ing.from_a_newer_version"), null), item(IngredientRef.Catalog("ing.egg"), null)))
        assertEquals(1, store.replaceAll(data))
        assertTrue(inventory.getAll().single().ref == IngredientRef.Catalog("ing.egg"))
    }
}
