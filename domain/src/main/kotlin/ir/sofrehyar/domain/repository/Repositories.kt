package ir.sofrehyar.domain.repository

import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientAlias
import ir.sofrehyar.domain.model.IngredientCategory
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.InventorySettings
import kotlinx.coroutines.flow.Flow

/** Today's date as epochDay in the device's local time zone, and wall-clock millis. */
interface Clock {
    fun todayEpochDay(): Long
    fun nowMillis(): Long
}

interface InventoryRepository {
    fun observeAll(): Flow<List<InventoryItem>>
    suspend fun getAll(): List<InventoryItem>
    suspend fun get(id: Long): InventoryItem?

    /** Inserts an item whose id is 0 and returns the new id. */
    suspend fun insert(item: InventoryItem): Long
    suspend fun update(item: InventoryItem)

    /** Deletes and returns the removed row so the UI can offer «بازگردانی». */
    suspend fun delete(id: Long): InventoryItem?

    /** Puts back an item removed by [delete], keeping its id. */
    suspend fun restore(item: InventoryItem)
}

interface CatalogRepository {
    suspend fun categories(): List<IngredientCategory>
    suspend fun ingredients(): List<Ingredient>
    suspend fun aliases(): List<IngredientAlias>
    suspend fun ingredient(id: String): Ingredient?
    suspend fun category(id: String): IngredientCategory?

    suspend fun customIngredients(): List<CustomIngredient>
    suspend fun customIngredient(id: Long): CustomIngredient?
    suspend fun insertCustom(custom: CustomIngredient): Long
}

interface SettingsRepository {
    fun observeInventorySettings(): Flow<InventorySettings>
    suspend fun inventorySettings(): InventorySettings
}
