package ir.sofrehyar.core.data.repository

import android.content.Context
import androidx.room.withTransaction
import ir.sofrehyar.core.common.PersianCollation
import ir.sofrehyar.core.common.PersianText
import ir.sofrehyar.core.data.db.ContentMetaEntity
import ir.sofrehyar.core.data.db.CookingHistoryEntity
import ir.sofrehyar.core.data.db.FavoriteRecipeEntity
import ir.sofrehyar.core.data.db.RecipeEntity
import ir.sofrehyar.core.data.db.SofrehyarDatabase
import ir.sofrehyar.domain.content.RecipeBundle
import ir.sofrehyar.domain.content.RecipeJson
import ir.sofrehyar.domain.content.RecipeRules
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.model.Substitution
import ir.sofrehyar.domain.recommend.CookRecord
import ir.sofrehyar.domain.recommend.CookingHistoryRepository
import ir.sofrehyar.domain.repository.FavoritesRepository
import ir.sofrehyar.domain.repository.RecipeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recipes are read-only content shipped in the APK, so they are read once from assets and kept
 * in memory; the engine needs them all anyway. The database holds one row per recipe only so
 * that favourites and cooking history can reference it and survive content updates.
 */
@Singleton
class AssetRecipeRepository @Inject constructor(
    private val context: Context,
    private val db: SofrehyarDatabase,
) : RecipeRepository {
    private val lock = Mutex()
    @Volatile private var bundle: RecipeBundle? = null

    private suspend fun load(): RecipeBundle = bundle ?: lock.withLock {
        bundle ?: run {
            val text = context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
            // Validated against the catalog in CI (BundledRecipesTest); not re-checked here, because
            // this runs during installation, before catalog reads are allowed.
            val debuggable = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
            RecipeRules.shippable(RecipeJson.parse(text), includeDrafts = debuggable).also { bundle = it }
        }
    }

    override suspend fun recipes(): List<Recipe> = load().recipes
    override suspend fun recipe(id: String): Recipe? = load().recipes.firstOrNull { it.id == id }
    override suspend fun substitutions(): List<Substitution> = load().substitutions

    /** Keeps the recipe rows in step with the bundle; recipes still referenced are retired, not deleted. */
    suspend fun syncRows(nowMillis: Long) {
        val b = load()
        val dao = db.recipeDao()
        // Skip only when the version AND the id set match: a recipe added without a version bump
        // must still get its row, or favouriting or cooking it would fail its foreign key.
        if (dao.meta(KEY_VERSION)?.toIntOrNull() == b.contentVersion && dao.ids().toSet() == b.recipes.map { it.id }.toSet()) return
        db.withTransaction {
            dao.upsert(b.recipes.map { it.toRow(b.contentVersion, nowMillis) })
            val gone = dao.ids().toSet() - b.recipes.map { it.id }.toSet()
            val referenced = dao.referencedIds().toSet()
            if ((gone intersect referenced).isNotEmpty()) dao.retire((gone intersect referenced).toList())
            if ((gone - referenced).isNotEmpty()) dao.delete((gone - referenced).toList())
            dao.putMeta(ContentMetaEntity(KEY_VERSION, b.contentVersion.toString()))
        }
    }

    private fun Recipe.toRow(version: Int, now: Long) = RecipeEntity(
        id = id, nameFa = nameFa, summary = summary, imageAsset = imageAsset, imageIsIllustrative = imageIllustrative,
        baseServings = baseServings, prepMinutes = prepMinutes, cookMinutes = cookMinutes, passiveMinutes = passiveMinutes,
        advancePrepMinutes = advancePrepMinutes, difficulty = difficulty.name, dishType = dishType,
        searchText = PersianText.key(nameFa), sortKey = PersianCollation.sortKey(nameFa), source = source.name,
        contributorName = contributorName, reviewLevel = reviewLevel.name, contentVersion = version,
        updatedAtMillis = now, isRetired = false,
    )

    companion object {
        const val ASSET = "recipes.json"
        const val KEY_VERSION = "recipeContentVersion"
    }
}

@Singleton
class RoomFavoritesRepository @Inject constructor(private val db: SofrehyarDatabase) : FavoritesRepository {
    override fun observeIds(): Flow<Set<String>> = db.favoriteDao().observeIds().map { it.toSet() }
    override suspend fun setFavorite(recipeId: String, favorite: Boolean) {
        if (favorite) db.favoriteDao().add(FavoriteRecipeEntity(recipeId, System.currentTimeMillis()))
        else db.favoriteDao().remove(recipeId)
    }
}

@Singleton
class RoomCookingHistoryRepository @Inject constructor(private val db: SofrehyarDatabase) : CookingHistoryRepository {
    override suspend fun record(recipeId: String, recipeName: String, servings: Int, cookedEpochDay: Long, nowMillis: Long): Long =
        db.historyDao().insert(CookingHistoryEntity(0, recipeId, recipeName, servings, nowMillis, cookedEpochDay))

    override suspend fun delete(historyId: Long) = db.historyDao().delete(historyId)

    override fun changes(): Flow<Int> = db.historyDao().observeCount()

    override suspend fun recent(sinceEpochDay: Long): List<CookRecord> =
        db.historyDao().since((sinceEpochDay - 1) * 86_400_000L)
            .filter { it.cookedEpochDay >= sinceEpochDay && it.recipeId != null }
            .map { CookRecord(it.recipeId!!, it.cookedEpochDay) }
}
