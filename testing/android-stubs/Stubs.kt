@file:Suppress("unused", "UNUSED_PARAMETER")

package androidx.room

import kotlin.reflect.KClass

annotation class Entity(
    val tableName: String = "",
    val indices: Array<Index> = [],
    val primaryKeys: Array<String> = [],
    val foreignKeys: Array<ForeignKey> = [],
)
annotation class PrimaryKey(val autoGenerate: Boolean = false)
annotation class ColumnInfo(val name: String = "", val defaultValue: String = "")
annotation class Index(vararg val value: String, val unique: Boolean = false)
annotation class ForeignKey(
    val entity: KClass<*>,
    val parentColumns: Array<String>,
    val childColumns: Array<String>,
    val onDelete: Int = NO_ACTION,
) {
    companion object {
        const val NO_ACTION = 1; const val RESTRICT = 2; const val SET_NULL = 3; const val CASCADE = 5
    }
}
annotation class Dao
annotation class Query(val value: String)
annotation class Insert(val onConflict: Int = OnConflictStrategy.ABORT)
annotation class Update
annotation class Upsert
annotation class Transaction
annotation class Database(val entities: Array<KClass<*>>, val version: Int, val exportSchema: Boolean = true)

object OnConflictStrategy { const val REPLACE = 1; const val ABORT = 3; const val IGNORE = 5 }

abstract class RoomDatabase {
    open class Callback {
        open fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
        open fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
    }
    class Builder<T : RoomDatabase> {
        fun addCallback(cb: Callback): Builder<T> = this
        fun allowMainThreadQueries(): Builder<T> = this
        fun addMigrations(vararg m: androidx.room.migration.Migration): Builder<T> = this
        fun build(): T = TODO()
    }
}

object Room {
    fun <T : RoomDatabase> databaseBuilder(c: android.content.Context, k: Class<T>, name: String): RoomDatabase.Builder<T> = TODO()
    fun <T : RoomDatabase> inMemoryDatabaseBuilder(c: android.content.Context, k: Class<T>): RoomDatabase.Builder<T> = TODO()
}

suspend fun <R> RoomDatabase.withTransaction(block: suspend () -> R): R = block()
