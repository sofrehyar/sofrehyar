package ir.sofrehyar.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Schema version 1. Two kinds of tables:
 *  - content tables, filled from assets and replaceable by a content update;
 *  - user tables, written only by the user and included in backups.
 * Content ids are permanent strings («ing.chicken_breast») and are never reused.
 * Enums are stored by name; dates as epochDay; quantities as amount + unit code.
 */

// ---------------- Content ----------------

@Entity(tableName = "ingredient_category")
data class IngredientCategoryEntity(
    @PrimaryKey val id: String,
    val nameFa: String,
    val sortOrder: Int,
    val isHighRisk: Boolean,
)

@Entity(
    tableName = "ingredient",
    foreignKeys = [
        ForeignKey(
            entity = IngredientCategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = IngredientEntity::class, parentColumns = ["id"], childColumns = ["parentId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("categoryId"), Index("parentId"), Index("searchKey"), Index("sortKey")],
)
data class IngredientEntity(
    @PrimaryKey val id: String,
    val nameFa: String,
    val searchKey: String,
    val sortKey: String,
    val categoryId: String,
    val parentId: String?,
    val dimension: String,
    val gramsPerPiece: Double?,
    val gramsPerMl: Double?,
    val costTier: String,
    val isPerishable: Boolean,
    val defaultStorage: String,
    val isGroup: Boolean,
    @ColumnInfo(defaultValue = "0") val isRetired: Boolean,
)

@Entity(
    tableName = "ingredient_alias",
    primaryKeys = ["ingredientId", "aliasKey"],
    foreignKeys = [
        ForeignKey(
            entity = IngredientEntity::class, parentColumns = ["id"], childColumns = ["ingredientId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("aliasKey")],
)
data class IngredientAliasEntity(
    val ingredientId: String,
    val alias: String,
    val aliasKey: String,
)

/**
 * Recipes. Shipped recipes have source APP; recipes the user writes (v1.1, «دستورهای من»)
 * have source USER and a UUID-based id «user.<uuid>»; recipes sent in by users and cooked by
 * the owner before shipping have source CONTRIBUTED with [contributorName].
 * Recipe detail tables (ingredients, steps, tags, substitutions) arrive with phase 4.
 */
@Entity(
    tableName = "recipe",
    indices = [Index("searchText"), Index("sortKey"), Index("source")],
)
data class RecipeEntity(
    @PrimaryKey val id: String,
    val nameFa: String,
    val summary: String,
    val imageAsset: String?,
    val imageIsIllustrative: Boolean,
    val baseServings: Int,
    val prepMinutes: Int,
    val cookMinutes: Int,
    val passiveMinutes: Int,
    val advancePrepMinutes: Int,
    val difficulty: String,
    val dishType: String,
    val searchText: String,
    val sortKey: String,
    val source: String,
    val contributorName: String?,
    /** «پخت‌آزموده» or «بازبینی متنی»; user recipes have none. */
    val reviewLevel: String?,
    val contentVersion: Int,
    val updatedAtMillis: Long,
    /** Left the bundled content but kept, because favourites or history point to it. */
    @ColumnInfo(defaultValue = "0") val isRetired: Boolean,
)

@Entity(tableName = "content_meta")
data class ContentMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

// ---------------- User ----------------

@Entity(
    tableName = "custom_ingredient",
    foreignKeys = [
        ForeignKey(
            entity = IngredientCategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("categoryId"), Index(value = ["nameKey"], unique = true)],
)
data class CustomIngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** PersianText.compactKey(name); unique so the same item is never created twice. */
    val nameKey: String,
    val categoryId: String,
    val dimension: String,
)

/**
 * Exactly one of [ingredientId] and [customIngredientId] is set. Room cannot express a CHECK
 * constraint, so the repository enforces it and a repository test covers it.
 */
@Entity(
    tableName = "inventory_item",
    foreignKeys = [
        ForeignKey(
            entity = IngredientEntity::class, parentColumns = ["id"], childColumns = ["ingredientId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CustomIngredientEntity::class, parentColumns = ["id"], childColumns = ["customIngredientId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("ingredientId"), Index("customIngredientId"), Index("expiryEpochDay")],
)
data class InventoryItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ingredientId: String?,
    val customIngredientId: Long?,
    val quantityAmount: Double?,
    val quantityUnit: String?,
    val storage: String,
    val purchaseEpochDay: Long?,
    val expiryEpochDay: Long?,
    val openedEpochDay: Long?,
    val lastConfirmedEpochDay: Long,
    val imagePath: String?,
    val note: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

/** kind: STAPLE (only for non-perishables), EXCLUDED, DISLIKED. */
@Entity(
    tableName = "user_ingredient_preference",
    primaryKeys = ["ingredientId"],
    foreignKeys = [
        ForeignKey(
            entity = IngredientEntity::class, parentColumns = ["id"], childColumns = ["ingredientId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class UserIngredientPreferenceEntity(
    val ingredientId: String,
    val kind: String,
)

@Entity(
    tableName = "favorite_recipe",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class, parentColumns = ["id"], childColumns = ["recipeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class FavoriteRecipeEntity(
    @PrimaryKey val recipeId: String,
    val addedAtMillis: Long,
)

@Entity(
    tableName = "cooking_history",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class, parentColumns = ["id"], childColumns = ["recipeId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("recipeId"), Index("cookedAtMillis")],
)
data class CookingHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: String?,
    val recipeNameSnapshot: String,
    val servings: Int,
    val cookedAtMillis: Long,
    /** Local (Tehran) calendar day of the cook; added in schema 2. */
    @ColumnInfo(defaultValue = "0") val cookedEpochDay: Long,
)

@Entity(
    tableName = "cooking_consumption",
    foreignKeys = [
        ForeignKey(
            entity = CookingHistoryEntity::class, parentColumns = ["id"], childColumns = ["historyId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = InventoryItemEntity::class, parentColumns = ["id"], childColumns = ["inventoryItemId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = IngredientEntity::class, parentColumns = ["id"], childColumns = ["ingredientId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("historyId"), Index("inventoryItemId"), Index("ingredientId")],
)
data class CookingConsumptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val historyId: Long,
    val inventoryItemId: Long?,
    val ingredientId: String,
    val amount: Double,
    val unit: String,
)
