package ir.sofrehyar.core.data.content

import android.content.Context
import android.util.Log
import ir.sofrehyar.domain.content.CatalogJson
import ir.sofrehyar.domain.content.CatalogSync
import ir.sofrehyar.domain.inventory.IngredientSearch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Opens once the bundled content has been checked at startup. Catalog reads wait on it.
 * It opens even if installing failed, so the app keeps working with what is installed;
 * [lastError] tells the about screen (and tests) what went wrong.
 */
@Singleton
class ContentGate @Inject constructor() {
    private val ready = CompletableDeferred<Unit>()

    @Volatile var lastError: Throwable? = null
        internal set

    suspend fun await() = ready.await()

    internal fun open() {
        ready.complete(Unit)
    }

    companion object {
        /** For tests and tools that install content themselves. */
        fun alreadyOpen() = ContentGate().apply { open() }
    }
}

/**
 * Runs at every app start. Cheap when the installed content is current (one meta row read);
 * otherwise applies the bundled catalog in a single transaction that never touches user tables.
 */
/** Created by DataModule (not @Inject) so the recipe repository can be passed in. */
class ContentInstaller(
    private val context: Context,
    private val sync: CatalogSync,
    private val search: IngredientSearch,
    private val gate: ContentGate,
    private val io: CoroutineDispatcher,
    private val recipes: ir.sofrehyar.core.data.repository.AssetRecipeRepository? = null,
) {
    suspend fun installBundledContent(): CatalogSync.Result? = withContext(io) {
        installFrom { context.assets.open(ASSET_INGREDIENTS).bufferedReader(Charsets.UTF_8).use { it.readText() } }
    }

    /**
     * The gate opens before the search cache is invalidated: a search started during
     * installation holds the search lock while it waits for the gate, so invalidating first
     * would deadlock (found in council review).
     */
    internal suspend fun installFrom(readText: suspend () -> String): CatalogSync.Result? {
        val result = try {
            sync.sync(CatalogJson.parse(readText())).also {
                // Recipe rows reference catalog ids, so they follow the catalog.
                recipes?.syncRows(System.currentTimeMillis())
            }
        } catch (e: Exception) {
            // CI validates the same file, so this means a broken build or a damaged install.
            gate.lastError = e
            Log.e(TAG, "Installing bundled content failed", e)
            null
        } finally {
            gate.open()
        }
        if (result is CatalogSync.Result.Applied) search.invalidate()
        return result
    }

    companion object {
        const val ASSET_INGREDIENTS = "ingredients.json"
        private const val TAG = "ContentInstaller"
    }
}
