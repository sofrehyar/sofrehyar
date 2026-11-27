package ir.sofrehyar.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ir.sofrehyar.core.data.content.ContentGate
import ir.sofrehyar.core.data.content.ContentInstaller
import ir.sofrehyar.core.data.db.SofrehyarDatabase
import ir.sofrehyar.core.data.repository.RoomCatalogRepository
import ir.sofrehyar.core.data.repository.RoomCatalogStore
import ir.sofrehyar.domain.content.CatalogSync
import ir.sofrehyar.domain.inventory.IngredientSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The real first-launch path: bundled assets of the app → ContentInstaller → Room → search.
 * Added after the owner reported search not working on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class FirstLaunchSearchTest {

    @Test
    fun searchFindsCatalogItemsAfterFirstLaunchInstall() = runBlocking<Unit> {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = SofrehyarDatabase.inMemory(context)
        val gate = ContentGate()
        val repo = RoomCatalogRepository(db, gate)
        val search = IngredientSearch(repo)
        val recipes = ir.sofrehyar.core.data.repository.AssetRecipeRepository(context, db)
        val installer = ContentInstaller(context, CatalogSync(RoomCatalogStore(db, repo)), search, gate, Dispatchers.IO, recipes)

        val early = async(Dispatchers.IO) { search.search("مرغ") } // typed before installing finished
        withTimeout(20_000) { installer.installBundledContent() }
        assertNull(gate.lastError, "install failed: ${gate.lastError}")
        withTimeout(20_000) { early.await() }

        for ((query, expected) in listOf("مرغ" to "سینه مرغ", "پیاز" to "پیاز", "برنج" to "برنج", "گوجه" to "گوجه‌فرنگی", "سیب" to "سیب")) {
            val names = search.search(query).map { it.name }
            assertTrue(expected in names, "«$query» → $names")
        }
        assertEquals(true, search.search("ماست").isNotEmpty())
        // Recipes load from the same APK assets and their rows exist for favourites to reference.
        assertTrue(recipes.recipes().size >= 12)
        assertEquals(recipes.recipes().size, db.recipeDao().ids().size)
        db.close()
    }
}
