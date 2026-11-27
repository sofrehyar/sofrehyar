package ir.sofrehyar.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ir.sofrehyar.core.data.db.SofrehyarDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * Turns a fresh database back into the phase-3 shape (schema 1: cooking_history without
 * cookedEpochDay, user_version 1), then reopens it the way the app does. Room must run
 * MIGRATION_1_2 and then accept the whole schema, or it throws on open, which is exactly
 * the crash a phase-3 install would hit after updating.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @After fun cleanUp() {
        context.deleteDatabase(SofrehyarDatabase.NAME)
    }

    @Test
    fun phase3DatabaseOpensAfterUpdateAndKeepsHistory() = runTest {
        context.deleteDatabase(SofrehyarDatabase.NAME)
        val fresh = SofrehyarDatabase.build(context)
        val raw = fresh.openHelper.writableDatabase

        fun sqlOf(type: String, name: String): List<String> =
            raw.query("SELECT sql FROM sqlite_master WHERE type = '$type' AND tbl_name = '$name' AND sql IS NOT NULL").use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }

        val table = sqlOf("table", "cooking_history").single()
        val indices = sqlOf("index", "cooking_history")
        val v1 = table.replace(Regex(""",\s*`cookedEpochDay` INTEGER NOT NULL DEFAULT 0"""), "")
        check(v1 != table) { "could not find the column to remove in: $table" }

        raw.execSQL("PRAGMA foreign_keys = OFF")
        raw.execSQL("DROP TABLE cooking_history")
        raw.execSQL(v1)
        indices.forEach(raw::execSQL)
        // 2026-11-27 23:00 in Tehran = 19:30 UTC; the local day is 20 784.
        val millis = 20_784L * 86_400_000L + 19 * 3_600_000L + 30 * 60_000L
        raw.execSQL(
            "INSERT INTO cooking_history (recipeId, recipeNameSnapshot, servings, cookedAtMillis) VALUES (NULL, 'عدسی', 4, $millis)",
        )
        raw.execSQL("PRAGMA user_version = 1")
        fresh.close()

        val updated = SofrehyarDatabase.build(context)
        val rows = updated.historyDao().since(0)
        assertEquals(1, rows.size)
        assertEquals("عدسی", rows.single().recipeNameSnapshot)
        assertEquals(20_784L, rows.single().cookedEpochDay)
        assertEquals(2, updated.openHelper.readableDatabase.version)
        updated.close()
    }
}
