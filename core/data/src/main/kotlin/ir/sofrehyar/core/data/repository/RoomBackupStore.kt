package ir.sofrehyar.core.data.repository

import androidx.room.withTransaction
import ir.sofrehyar.core.data.db.CookingHistoryEntity
import ir.sofrehyar.core.data.db.FavoriteRecipeEntity
import ir.sofrehyar.core.data.db.SofrehyarDatabase
import ir.sofrehyar.domain.backup.BackupData
import ir.sofrehyar.domain.backup.BackupStore
import ir.sofrehyar.domain.backup.HistoryRow
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.repository.CookingPreferencesRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Backup and restore of the user's own data. Restore runs in one transaction: a damaged file
 * or a failure part-way leaves the current data exactly as it was. Preferences live in
 * DataStore and are written only after the database part succeeded.
 */
@Singleton
class RoomBackupStore @Inject constructor(
    private val db: SofrehyarDatabase,
    private val inventory: RoomInventoryRepository,
    private val catalog: RoomCatalogRepository,
    private val preferences: CookingPreferencesRepository,
) : BackupStore {

    override suspend fun export(nowMillis: Long): BackupData = db.withTransaction {
        BackupData(
            createdAtMillis = nowMillis,
            customIngredients = catalog.customIngredients(),
            inventory = inventory.getAll(),
            favorites = db.favoriteDao().all().map { it.recipeId },
            history = db.historyDao().all().map { HistoryRow(it.recipeId, it.recipeNameSnapshot, it.servings, it.cookedAtMillis, it.cookedEpochDay) },
            preferences = preferences.observe().first(),
        )
    }

    override suspend fun replaceAll(data: BackupData): Int {
        val skipped = db.withTransaction {
            val knownIngredients = db.catalogDao().ingredientIds().toSet()
            val knownRecipes = db.recipeDao().ids().toSet()
            db.inventoryDao().clear()
            db.catalogDao().clearCustoms()
            db.favoriteDao().clear()
            db.historyDao().clear()

            val customIds = data.customIngredients.associate { c -> c.id to catalog.insertCustom(c) }
            var skipped = 0
            for (item in data.inventory) {
                val ref = when (val r = item.ref) {
                    is IngredientRef.Catalog -> r.takeIf { it.ingredientId in knownIngredients }
                    is IngredientRef.Custom -> customIds[r.customId]?.let { IngredientRef.Custom(it) }
                }
                if (ref == null) { skipped++; continue }
                inventory.insert(item.copy(id = 0, ref = ref))
            }
            data.favorites.filter { it in knownRecipes }.forEachIndexed { i, id ->
                db.favoriteDao().add(FavoriteRecipeEntity(id, data.createdAtMillis + i))
            }
            for (h in data.history) {
                db.historyDao().insert(
                    CookingHistoryEntity(0, h.recipeId?.takeIf { it in knownRecipes }, h.recipeName, h.servings, h.cookedAtMillis, h.cookedEpochDay),
                )
            }
            skipped
        }
        preferences.setAll(data.preferences)
        return skipped
    }
}
