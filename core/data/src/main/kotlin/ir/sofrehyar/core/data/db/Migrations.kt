package ir.sofrehyar.core.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Every schema change gets a migration here; there is deliberately no destructive fallback.
 * Each one has a test in core/data (MigrationsTest).
 */
object Migrations {

    /** Phase 4: the cook's local calendar day, so «این هفته پخته‌اید» does not drift across midnight. */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE cooking_history ADD COLUMN cookedEpochDay INTEGER NOT NULL DEFAULT 0")
            // Backfill from the timestamp at Tehran's +3:30 offset (12 600 000 ms).
            db.execSQL("UPDATE cooking_history SET cookedEpochDay = (cookedAtMillis + 12600000) / 86400000")
        }
    }

    val ALL = arrayOf(MIGRATION_1_2)
}
