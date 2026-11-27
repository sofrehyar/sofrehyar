package ir.sofrehyar.core.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    version = 2,
    exportSchema = true,
    entities = [
        IngredientCategoryEntity::class,
        IngredientEntity::class,
        IngredientAliasEntity::class,
        RecipeEntity::class,
        ContentMetaEntity::class,
        CustomIngredientEntity::class,
        InventoryItemEntity::class,
        UserIngredientPreferenceEntity::class,
        FavoriteRecipeEntity::class,
        CookingHistoryEntity::class,
        CookingConsumptionEntity::class,
    ],
)
abstract class SofrehyarDatabase : RoomDatabase() {
    abstract fun inventoryDao(): InventoryDao
    abstract fun catalogDao(): CatalogDao
    abstract fun recipeDao(): RecipeDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun historyDao(): CookingHistoryDao

    companion object {
        const val NAME = "sofrehyar.db"

        /**
         * No fallbackToDestructiveMigration: user tables must survive every update. A missing
         * migration crashes in testing instead of silently wiping someone's inventory.
         */
        fun build(context: Context): SofrehyarDatabase =
            Room.databaseBuilder(context.applicationContext, SofrehyarDatabase::class.java, NAME)
                .addCallback(InventoryIntegrity)
                .addMigrations(*Migrations.ALL)
                .build()

        fun inMemory(context: Context): SofrehyarDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, SofrehyarDatabase::class.java)
                .addCallback(InventoryIntegrity)
                .allowMainThreadQueries()
                .build()
    }
}

/**
 * Room cannot declare CHECK constraints, so the «exactly one of ingredientId or
 * customIngredientId» rule is also enforced by triggers, in case any future code path
 * bypasses the repository.
 */
internal object InventoryIntegrity : RoomDatabase.Callback() {
    val TRIGGERS = listOf(
        """
        CREATE TRIGGER IF NOT EXISTS inventory_item_one_ref_insert
        BEFORE INSERT ON inventory_item
        WHEN (NEW.ingredientId IS NULL) = (NEW.customIngredientId IS NULL)
        BEGIN SELECT RAISE(ABORT, 'inventory_item needs exactly one of ingredientId, customIngredientId'); END
        """.trimIndent(),
        """
        CREATE TRIGGER IF NOT EXISTS inventory_item_one_ref_update
        BEFORE UPDATE ON inventory_item
        WHEN (NEW.ingredientId IS NULL) = (NEW.customIngredientId IS NULL)
        BEGIN SELECT RAISE(ABORT, 'inventory_item needs exactly one of ingredientId, customIngredientId'); END
        """.trimIndent(),
        """
        CREATE TRIGGER IF NOT EXISTS inventory_item_quantity_insert
        BEFORE INSERT ON inventory_item
        WHEN (NEW.quantityAmount IS NULL) <> (NEW.quantityUnit IS NULL) OR NEW.quantityAmount < 0
        BEGIN SELECT RAISE(ABORT, 'inventory_item quantity must be amount+unit, non-negative, or both null'); END
        """.trimIndent(),
        """
        CREATE TRIGGER IF NOT EXISTS inventory_item_quantity_update
        BEFORE UPDATE ON inventory_item
        WHEN (NEW.quantityAmount IS NULL) <> (NEW.quantityUnit IS NULL) OR NEW.quantityAmount < 0
        BEGIN SELECT RAISE(ABORT, 'inventory_item quantity must be amount+unit, non-negative, or both null'); END
        """.trimIndent(),
    )

    override fun onCreate(db: SupportSQLiteDatabase) {
        TRIGGERS.forEach(db::execSQL)
    }

    override fun onOpen(db: SupportSQLiteDatabase) {
        // Idempotent; also covers databases restored from a backup made before the triggers existed.
        TRIGGERS.forEach(db::execSQL)
    }
}
