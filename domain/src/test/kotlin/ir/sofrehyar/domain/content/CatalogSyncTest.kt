package ir.sofrehyar.domain.content

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.domain.fakes.TestCatalog
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientAlias
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Phase 3 acceptance: a content update never removes the user's inventory or favourites. */
class CatalogSyncTest {

    private class FakeStore : CatalogStore {
        var version: Int? = null
        val ingredients = linkedMapOf<String, Ingredient>()
        var referenced: Set<String> = emptySet()
        val applied = mutableListOf<CatalogChanges>()

        override suspend fun installedContentVersion() = version
        override suspend fun installedIngredientIds() = ingredients.keys.toSet()
        override suspend fun ingredientIdsReferencedByUserData() = referenced
        override suspend fun apply(changes: CatalogChanges) {
            applied += changes
            changes.upsertIngredients.forEach { ingredients[it.id] = it }
            changes.deleteIngredientIds.forEach { ingredients.remove(it) }
            changes.retireIngredientIds.forEach { id -> ingredients[id] = ingredients.getValue(id).copy(isRetired = true) }
            version = changes.contentVersion
        }
    }

    private val v1 = CatalogBundle(
        contentVersion = 1,
        categories = TestCatalog.categories,
        ingredients = TestCatalog.ingredients.filter { !it.isRetired },
        aliases = TestCatalog.aliases,
    )

    @Test
    fun firstInstallAppliesEverything() = runBlocking<Unit> {
        val store = FakeStore()
        val r = assertIs<CatalogSync.Result.Applied>(CatalogSync(store).sync(v1))
        assertEquals(v1.ingredients.size, store.ingredients.size)
        assertTrue(r.changes.deleteIngredientIds.isEmpty())
        assertEquals(1, store.version)
    }

    @Test
    fun sameOrOlderVersionIsANoOp() = runBlocking<Unit> {
        val store = FakeStore()
        val sync = CatalogSync(store)
        sync.sync(v1)
        assertEquals(CatalogSync.Result.UpToDate, sync.sync(v1))
        assertEquals(1, store.applied.size)
    }

    @Test
    fun removedIngredientStillInInventoryIsRetiredNotDeleted() = runBlocking<Unit> {
        val store = FakeStore()
        val sync = CatalogSync(store)
        sync.sync(v1)
        store.referenced = setOf("ing.eggplant") // in the user's inventory
        val v2 = v1.copy(
            contentVersion = 2,
            ingredients = v1.ingredients.filter { it.id != "ing.eggplant" && it.id != "ing.butter" },
            aliases = v1.aliases.filter { it.ingredientId != "ing.eggplant" },
        )
        val r = assertIs<CatalogSync.Result.Applied>(sync.sync(v2))
        assertEquals(setOf("ing.butter"), r.changes.deleteIngredientIds)
        assertEquals(setOf("ing.eggplant"), r.changes.retireIngredientIds)
        assertTrue(store.ingredients.getValue("ing.eggplant").isRetired)
        assertTrue("ing.butter" !in store.ingredients)

        // If a later version brings it back, it is active again.
        sync.sync(v1.copy(contentVersion = 3))
        assertEquals(false, store.ingredients.getValue("ing.eggplant").isRetired)
    }

    @Test
    fun validationCatchesBrokenContent() {
        val good = CatalogSync.validate(v1)
        assertEquals(emptyList(), good)

        val broken = v1.copy(
            ingredients = v1.ingredients + listOf(
                Ingredient("ing.potato", "سیب‌زمینی دوم", "cat.veg", Dimension.MASS), // duplicate id
                Ingredient("ing.x", "نخود", "cat.nope", Dimension.MASS), // unknown category
                Ingredient("ing.cumin", "زيره", "cat.other", Dimension.MASS), // Arabic ي
                Ingredient("Bad-Id", "عدس", "cat.grain", Dimension.MASS), // id format
                Ingredient("ing.lentil", "عدس", "cat.grain", Dimension.MASS, parentId = "ing.rice"), // parent not a group
            ),
            aliases = v1.aliases + listOf(
                IngredientAlias("ing.onion", "سیب زمینی"), // collides with potato after normalisation
                IngredientAlias("ing.ghost", "شبح"),
            ),
        )
        val errors = CatalogSync.validate(broken)
        fun has(fragment: String) = assertTrue(errors.any { fragment in it }, "expected error containing «$fragment» in $errors")
        has("duplicate ingredient ing.potato")
        has("unknown category cat.nope")
        has("Arabic")
        has("bad id format Bad-Id")
        has("parent ing.rice is not a group")
        has("collides with ing.potato")
        has("unknown ing.ghost")
    }

    @Test
    fun syncRefusesInvalidContentAndLeavesTheStoreUntouched() = runBlocking<Unit> {
        val store = FakeStore()
        val bad = v1.copy(aliases = listOf(IngredientAlias("ing.ghost", "شبح")))
        assertFailsWith<CatalogValidationException> { CatalogSync(store).sync(bad) }
        assertTrue(store.applied.isEmpty())
    }
}
