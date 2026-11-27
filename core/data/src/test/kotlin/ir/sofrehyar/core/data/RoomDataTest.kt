package ir.sofrehyar.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.core.data.content.ContentGate
import ir.sofrehyar.core.data.db.InventoryIntegrity
import ir.sofrehyar.core.data.db.InventoryItemEntity
import ir.sofrehyar.core.data.db.SofrehyarDatabase
import ir.sofrehyar.core.data.repository.RoomCatalogRepository
import ir.sofrehyar.core.data.repository.RoomCatalogStore
import ir.sofrehyar.core.data.repository.RoomInventoryRepository
import ir.sofrehyar.domain.content.CatalogJson
import ir.sofrehyar.domain.content.CatalogSync
import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.core.common.Dimension
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Room-level checks that the sandbox cannot run (no Android libraries there): real SQL,
 * foreign keys, triggers, and persistence across reopening the database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomDataTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: SofrehyarDatabase
    private lateinit var inventory: RoomInventoryRepository
    private lateinit var catalog: RoomCatalogRepository
    private lateinit var sync: CatalogSync

    private val bundled = CatalogJson.parse(File("../../content/ingredients.json").readText())

    @Before fun open() {
        db = SofrehyarDatabase.inMemory(context)
        wire()
    }

    private fun wire() {
        inventory = RoomInventoryRepository(db)
        catalog = RoomCatalogRepository(db, ContentGate.alreadyOpen())
        sync = CatalogSync(RoomCatalogStore(db, catalog))
    }

    @After fun close() = db.close()

    private fun item(id: String, q: Quantity? = null, expiry: Long? = null) = InventoryItem(
        ref = IngredientRef.Catalog(id), quantity = q, storage = StorageType.FRIDGE,
        expiryEpochDay = expiry, lastConfirmedEpochDay = 20_784, createdAtMillis = 1, updatedAtMillis = 1,
    )

    @Test fun bundledCatalogInstallsAndIsSortedInPersianOrder() = runTest {
        sync.sync(bundled)
        val names = db.catalogDao().ingredients().map { it.nameFa }
        assertEquals(bundled.ingredients.size, names.size)
        val firstPe = names.indexOfFirst { it.startsWith("پ") }
        val lastBe = names.indexOfLast { it.startsWith("ب") }
        val firstTe = names.indexOfFirst { it.startsWith("ت") }
        assertTrue(lastBe < firstPe && firstPe < firstTe, "ب < پ < ت in $names")
        assertTrue(names.indexOfLast { it.startsWith("ک") } < names.indexOfFirst { it.startsWith("گ") })
        assertEquals(CatalogSync.Result.UpToDate, sync.sync(bundled))
    }

    @Test fun inventoryCrudRoundTrip() = runTest {
        sync.sync(bundled)
        val id = inventory.insert(item("ing.chicken_breast", Quantity(800.0, MeasureUnit.GRAM), 20_786))
        assertEquals(Quantity(800.0, MeasureUnit.GRAM), inventory.get(id)!!.quantity)
        inventory.update(inventory.get(id)!!.copy(quantity = null))
        assertNull(inventory.get(id)!!.quantity)
        assertEquals(1, inventory.observeAll().first().size)
        val removed = assertNotNull(inventory.delete(id))
        assertNull(inventory.get(id))
        inventory.restore(removed)
        assertEquals(removed, inventory.get(id))
    }

    @Test fun triggersRejectRowsThatBreakTheRules() = runTest {
        sync.sync(bundled)
        val dao = db.inventoryDao()
        val base = InventoryItemEntity(
            ingredientId = "ing.egg", customIngredientId = null, quantityAmount = 6.0, quantityUnit = "pc",
            storage = "FRIDGE", purchaseEpochDay = null, expiryEpochDay = null, openedEpochDay = null,
            lastConfirmedEpochDay = 0, imagePath = null, note = null, createdAtMillis = 0, updatedAtMillis = 0,
        )
        dao.insert(base)
        assertFails { dao.insert(base.copy(ingredientId = null)) } // no ingredient at all
        assertFails { dao.insert(base.copy(quantityUnit = null)) } // half a quantity
        assertFails { dao.insert(base.copy(quantityAmount = -1.0)) }
        assertFails { dao.insert(base.copy(ingredientId = "ing.does_not_exist")) } // foreign key
        val customId = db.catalogDao().insertCustom(
            ir.sofrehyar.core.data.db.CustomIngredientEntity(name = "لواشک", nameKey = "لواشک", categoryId = "cat.other", dimension = "MASS"),
        )
        assertFails { dao.insert(base.copy(customIngredientId = customId)) } // both refs set
        // Update triggers too.
        val stored = dao.getAll().single()
        assertFails { dao.update(stored.copy(ingredientId = null)) }
        assertFails { dao.update(stored.copy(quantityAmount = null)) }
        assertEquals(stored, dao.get(stored.id), "rejected updates leave the row unchanged")
    }

    @Test fun contentUpdateNeverRemovesTheUsersInventory() = runTest {
        sync.sync(bundled)
        val id = inventory.insert(item("ing.eggplant", Quantity(2.0, MeasureUnit.PIECE)))
        val v2 = bundled.copy(
            contentVersion = bundled.contentVersion + 1,
            ingredients = bundled.ingredients.filter { it.id != "ing.eggplant" && it.id != "ing.beet" },
            aliases = bundled.aliases.filter { it.ingredientId != "ing.eggplant" },
        )
        val before = inventory.get(id)
        sync.sync(v2)
        assertEquals(before, inventory.get(id), "inventory row survives unchanged")
        assertTrue(catalog.ingredient("ing.eggplant")!!.isRetired)
        assertNull(catalog.ingredient("ing.beet"))
    }

    /** Council review: a search on first launch must not block installation, and vice versa. */
    // runBlocking, not runTest: virtual time would fire the timeout while Room works on its own threads.
    @Test fun searchDuringFirstInstallNeitherDeadlocksNorCachesAnEmptyCatalog() = kotlinx.coroutines.runBlocking<Unit> {
        val gate = ContentGate()
        val repo = RoomCatalogRepository(db, gate)
        val search = ir.sofrehyar.domain.inventory.IngredientSearch(repo)
        val installer = ir.sofrehyar.core.data.content.ContentInstaller(
            context, CatalogSync(RoomCatalogStore(db, repo)), search, gate, kotlinx.coroutines.Dispatchers.Unconfined,
        )
        val early = this.async(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { search.search("برنج") } // starts before content exists and waits on the gate
        kotlinx.coroutines.withTimeout(10_000) {
            installer.installFrom { File("../../content/ingredients.json").readText() }
            early.await()
        }
        assertNull(gate.lastError)
        assertEquals("برنج", search.search("برنج").first().name, "cache was refreshed after install")
    }

    @Test fun brokenContentStillOpensTheGate() = kotlinx.coroutines.runBlocking<Unit> {
        val gate = ContentGate()
        val repo = RoomCatalogRepository(db, gate)
        val installer = ir.sofrehyar.core.data.content.ContentInstaller(
            context, CatalogSync(RoomCatalogStore(db, repo)), ir.sofrehyar.domain.inventory.IngredientSearch(repo), gate,
            kotlinx.coroutines.Dispatchers.Unconfined,
        )
        assertNull(installer.installFrom { "{ not json" })
        assertNotNull(gate.lastError)
        kotlinx.coroutines.withTimeout(5_000) { assertTrue(repo.ingredients().isEmpty()) }
    }

    @Test fun customItemsSurviveTheirCategoryLeavingTheContent() = runTest {
        sync.sync(bundled)
        val customId = catalog.insertCustom(CustomIngredient(0, "سس مخصوص", "cat.nut", Dimension.MASS))
        val itemId = inventory.insert(
            item("ing.egg").copy(ref = IngredientRef.Custom(customId), quantity = Quantity(200.0, MeasureUnit.GRAM)),
        )
        val v2 = bundled.copy(
            contentVersion = bundled.contentVersion + 1,
            categories = bundled.categories.filter { it.id != "cat.nut" },
            ingredients = bundled.ingredients.filter { it.categoryId != "cat.nut" },
            aliases = bundled.aliases.filter { a -> bundled.ingredients.first { it.id == a.ingredientId }.categoryId != "cat.nut" },
        )
        sync.sync(v2)
        assertNotNull(inventory.get(itemId))
        assertNotNull(catalog.category("cat.nut"), "a category still used by a custom item is kept")
    }

    @Test fun customIngredientIsNotDuplicatedBySpellingVariants() = runTest {
        sync.sync(bundled)
        val a = catalog.insertCustom(CustomIngredient(0, "سس انار", "cat.other", Dimension.MASS))
        val b = catalog.insertCustom(CustomIngredient(0, "سس‌انار", "cat.other", Dimension.MASS))
        assertEquals(a, b)
        assertEquals(1, catalog.customIngredients().size)
    }

    @Test fun dataSurvivesClosingAndReopeningTheDatabase() = runTest {
        db.close()
        context.deleteDatabase("persist-test.db")
        fun build() = Room.databaseBuilder(context, SofrehyarDatabase::class.java, "persist-test.db")
            .addCallback(InventoryIntegrity).allowMainThreadQueries().build()
        db = build(); wire()
        sync.sync(bundled)
        val id = inventory.insert(item("ing.yogurt", Quantity(500.0, MeasureUnit.GRAM)))
        db.close()
        db = build(); wire()
        assertEquals(Quantity(500.0, MeasureUnit.GRAM), inventory.get(id)?.quantity)
    }
}
