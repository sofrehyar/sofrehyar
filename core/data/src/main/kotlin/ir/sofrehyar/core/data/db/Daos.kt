package ir.sofrehyar.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryDao {
    @Query("SELECT * FROM inventory_item")
    fun observeAll(): Flow<List<InventoryItemEntity>>

    @Query("SELECT * FROM inventory_item")
    suspend fun getAll(): List<InventoryItemEntity>

    @Query("SELECT * FROM inventory_item WHERE id = :id")
    suspend fun get(id: Long): InventoryItemEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: InventoryItemEntity): Long

    @Update
    suspend fun update(item: InventoryItemEntity): Int

    @Query("DELETE FROM inventory_item WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("DELETE FROM inventory_item")
    suspend fun clear()

    @Query("SELECT DISTINCT ingredientId FROM inventory_item WHERE ingredientId IS NOT NULL")
    suspend fun referencedIngredientIds(): List<String>
}

@Dao
interface CatalogDao {
    @Query("SELECT * FROM ingredient_category ORDER BY sortOrder")
    suspend fun categories(): List<IngredientCategoryEntity>

    @Query("SELECT * FROM ingredient_category WHERE id = :id")
    suspend fun category(id: String): IngredientCategoryEntity?

    @Query("SELECT * FROM ingredient ORDER BY sortKey")
    suspend fun ingredients(): List<IngredientEntity>

    @Query("SELECT * FROM ingredient WHERE id = :id")
    suspend fun ingredient(id: String): IngredientEntity?

    @Query("SELECT * FROM ingredient_alias")
    suspend fun aliases(): List<IngredientAliasEntity>

    @Query("SELECT id FROM ingredient")
    suspend fun ingredientIds(): List<String>

    @Query("SELECT * FROM custom_ingredient ORDER BY name")
    suspend fun customIngredients(): List<CustomIngredientEntity>

    @Query("SELECT * FROM custom_ingredient WHERE id = :id")
    suspend fun customIngredient(id: Long): CustomIngredientEntity?

    @Query("SELECT * FROM custom_ingredient WHERE nameKey = :nameKey")
    suspend fun customIngredientByKey(nameKey: String): CustomIngredientEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustom(custom: CustomIngredientEntity): Long

    /** Only safe after the inventory, the one table that references custom ingredients, is empty. */
    @Query("DELETE FROM custom_ingredient")
    suspend fun clearCustoms()

    @Query("SELECT ingredientId FROM user_ingredient_preference")
    suspend fun preferenceIngredientIds(): List<String>

    @Query("SELECT DISTINCT ingredientId FROM cooking_consumption")
    suspend fun consumptionIngredientIds(): List<String>

    // ---- content update; called only from RoomCatalogStore.apply inside one transaction ----

    @Upsert
    suspend fun upsertCategories(categories: List<IngredientCategoryEntity>)

    @Upsert
    suspend fun upsertIngredients(ingredients: List<IngredientEntity>)

    @Query("DELETE FROM ingredient WHERE id IN (:ids)")
    suspend fun deleteIngredients(ids: List<String>)

    @Query("UPDATE ingredient SET parentId = NULL WHERE parentId IN (:ids)")
    suspend fun detachFromParents(ids: List<String>)

    @Query("UPDATE ingredient SET isRetired = 1 WHERE id IN (:ids)")
    suspend fun retireIngredients(ids: List<String>)

    @Query("DELETE FROM ingredient_alias")
    suspend fun clearAliases()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAliases(aliases: List<IngredientAliasEntity>)

    @Query("DELETE FROM ingredient_category WHERE id NOT IN (:keep) AND id NOT IN (SELECT categoryId FROM ingredient) AND id NOT IN (SELECT categoryId FROM custom_ingredient)")
    suspend fun deleteUnusedCategories(keep: List<String>)

    @Query("SELECT value FROM content_meta WHERE `key` = :key")
    suspend fun meta(key: String): String?

    @Upsert
    suspend fun putMeta(meta: ContentMetaEntity)
}

@Dao
interface RecipeDao {
    @Query("SELECT id FROM recipe")
    suspend fun ids(): List<String>

    @Upsert
    suspend fun upsert(recipes: List<RecipeEntity>)

    @Query("UPDATE recipe SET isRetired = 1 WHERE id IN (:ids)")
    suspend fun retire(ids: List<String>)

    @Query("DELETE FROM recipe WHERE id IN (:ids)")
    suspend fun delete(ids: List<String>)

    @Query("SELECT recipeId FROM favorite_recipe UNION SELECT recipeId FROM cooking_history WHERE recipeId IS NOT NULL")
    suspend fun referencedIds(): List<String>

    @Query("SELECT value FROM content_meta WHERE `key` = :key")
    suspend fun meta(key: String): String?

    @Upsert
    suspend fun putMeta(meta: ContentMetaEntity)
}

@Dao
interface FavoriteDao {
    @Query("SELECT recipeId FROM favorite_recipe ORDER BY addedAtMillis DESC")
    fun observeIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(f: FavoriteRecipeEntity)

    @Query("DELETE FROM favorite_recipe WHERE recipeId = :recipeId")
    suspend fun remove(recipeId: String)

    @Query("SELECT * FROM favorite_recipe ORDER BY addedAtMillis")
    suspend fun all(): List<FavoriteRecipeEntity>

    @Query("DELETE FROM favorite_recipe")
    suspend fun clear()
}

@Dao
interface CookingHistoryDao {
    @Insert
    suspend fun insert(h: CookingHistoryEntity): Long

    @Query("DELETE FROM cooking_history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM cooking_history ORDER BY cookedAtMillis")
    suspend fun all(): List<CookingHistoryEntity>

    @Query("DELETE FROM cooking_history")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM cooking_history")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM cooking_history WHERE cookedAtMillis >= :sinceMillis")
    suspend fun since(sinceMillis: Long): List<CookingHistoryEntity>
}
