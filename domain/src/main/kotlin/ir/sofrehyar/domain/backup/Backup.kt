package ir.sofrehyar.domain.backup

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.JsonException
import ir.sofrehyar.core.common.JsonReader
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.repository.CookingPreferences

/** One cooking-history row as kept in a backup. */
data class HistoryRow(val recipeId: String?, val recipeName: String, val servings: Int, val cookedAtMillis: Long, val cookedEpochDay: Long)

/**
 * Everything that is the user's own: the inventory, their own ingredients, favourites,
 * cooking history and cooking choices. Content (catalog, recipes) is not included; it ships
 * with the app. Nothing leaves the phone unless the user saves this file somewhere.
 */
data class BackupData(
    val createdAtMillis: Long,
    val customIngredients: List<CustomIngredient>,
    val inventory: List<InventoryItem>,
    val favorites: List<String>,
    val history: List<HistoryRow>,
    val preferences: CookingPreferences,
) {
    val summary get() = BackupSummary(inventory.size, customIngredients.size, favorites.size, history.size)
}

data class BackupSummary(val items: Int, val customIngredients: Int, val favorites: Int, val cooks: Int)

/** Reads and replaces the user's data in one transaction (data layer). */
interface BackupStore {
    suspend fun export(nowMillis: Long): BackupData

    /**
     * Replaces all user data with [data]; all or nothing. Items, favourites and history that
     * point at content this version doesn't have are skipped; returns how many items were skipped.
     */
    suspend fun replaceAll(data: BackupData): Int
}

/**
 * The backup file format, version 1. Plain JSON so a user can open it; strict on reading so a
 * wrong or damaged file is refused before anything changes.
 */
object BackupJson {
    const val APP = "sofrehyar"
    const val VERSION = 1

    fun encode(d: BackupData): String {
        val w = JsonWriter()
        w.obj {
            field("app", APP); field("backupVersion", VERSION); field("createdAtMillis", d.createdAtMillis)
            array("customIngredients", d.customIngredients) { c ->
                obj { field("id", c.id); field("name", c.name); field("category", c.categoryId); field("dimension", c.dimension.name) }
            }
            array("inventory", d.inventory) { i ->
                obj {
                    when (val r = i.ref) {
                        is IngredientRef.Catalog -> field("ingredient", r.ingredientId)
                        is IngredientRef.Custom -> field("custom", r.customId)
                    }
                    i.quantity?.let { field("amount", it.amount); field("unit", it.unit.code) }
                    field("storage", i.storage.name)
                    i.purchaseEpochDay?.let { field("purchaseDay", it) }
                    i.expiryEpochDay?.let { field("expiryDay", it) }
                    i.openedEpochDay?.let { field("openedDay", it) }
                    field("confirmedDay", i.lastConfirmedEpochDay)
                    i.note?.let { field("note", it) }
                    field("createdAtMillis", i.createdAtMillis); field("updatedAtMillis", i.updatedAtMillis)
                }
            }
            array("favorites", d.favorites) { value(it) }
            array("history", d.history) { h ->
                obj {
                    h.recipeId?.let { field("recipe", it) }
                    field("name", h.recipeName); field("servings", h.servings)
                    field("cookedAtMillis", h.cookedAtMillis); field("cookedDay", h.cookedEpochDay)
                }
            }
            objField("preferences") {
                field("servings", d.preferences.servings)
                d.preferences.maxMinutes?.let { field("maxMinutes", it) }
                array("staples", d.preferences.staples.sorted()) { value(it) }
                array("excluded", d.preferences.excluded.sorted()) { value(it) }
            }
        }
        return w.toString()
    }

    /** Throws [JsonException] with a Persian-safe message on anything that is not our backup. */
    fun decode(text: String): BackupData {
        val r = try { JsonReader.root(text) } catch (e: JsonException) { throw JsonException("not a backup file: ${e.message}") }
        if (r.stringOrNull("app") != APP) throw JsonException("not a سفره‌یار backup")
        val version = r.int("backupVersion")
        if (version > VERSION) throw JsonException("backup from a newer version ($version)")
        val customs = r.objects("customIngredients").map { c ->
            CustomIngredient(c.long("id"), c.string("name"), c.string("category"), enumValueOf<Dimension>(c.string("dimension")))
        }
        val customIds = customs.map { it.id }.toSet()
        val items = r.objects("inventory").map { o ->
            val ref = when {
                o.has("ingredient") -> IngredientRef.Catalog(o.string("ingredient"))
                o.has("custom") -> IngredientRef.Custom(o.long("custom")).also {
                    if (it.customId !in customIds) throw JsonException("item refers to a missing custom ingredient")
                }
                else -> throw JsonException("item without ingredient")
            }
            val q = o.doubleOrNull("amount")?.let { a ->
                val unit = MeasureUnit.fromCode(o.string("unit")) ?: throw JsonException("unknown unit")
                if (a < 0) throw JsonException("negative amount")
                Quantity(a, unit)
            }
            InventoryItem(
                id = 0, ref = ref, quantity = q, storage = enumValueOf<StorageType>(o.string("storage")),
                purchaseEpochDay = o.longOrNull("purchaseDay"), expiryEpochDay = o.longOrNull("expiryDay"),
                openedEpochDay = o.longOrNull("openedDay"), lastConfirmedEpochDay = o.long("confirmedDay"),
                note = o.stringOrNull("note"), createdAtMillis = o.long("createdAtMillis"), updatedAtMillis = o.long("updatedAtMillis"),
            )
        }
        val history = r.objects("history").map { h ->
            HistoryRow(h.stringOrNull("recipe"), h.string("name"), h.int("servings"), h.long("cookedAtMillis"), h.long("cookedDay"))
        }
        val p = r.obj("preferences")
        val prefs = CookingPreferences(
            servings = p.int("servings").coerceIn(1, 12),
            maxMinutes = p.intOrNull("maxMinutes"),
            staples = p.strings("staples").toSet(),
            excluded = p.strings("excluded").toSet(),
        )
        return BackupData(r.long("createdAtMillis"), customs, items, r.strings("favorites"), history, prefs)
    }

    private fun JsonReader.long(field: String): Long =
        doubleOrNull(field)?.takeIf { it % 1.0 == 0.0 }?.toLong() ?: throw JsonException("$field: expected integer")
    private fun JsonReader.longOrNull(field: String): Long? = if (has(field)) long(field) else null
    private fun JsonReader.intOrNull(field: String): Int? = if (has(field)) int(field) else null
}

/** Minimal JSON writer for the backup file. */
internal class JsonWriter {
    private val sb = StringBuilder()
    private var first = true

    private fun comma() { if (!first) sb.append(','); first = false }
    private fun key(k: String) { comma(); str(k); sb.append(':') }
    private fun str(s: String) {
        sb.append('"')
        for (ch in s) when {
            ch == '"' -> sb.append("\\\"")
            ch == '\\' -> sb.append("\\\\")
            ch == '\n' -> sb.append("\\n")
            ch == '\r' -> sb.append("\\r")
            ch == '\t' -> sb.append("\\t")
            ch < ' ' -> sb.append("\\u%04x".format(ch.code))
            else -> sb.append(ch)
        }
        sb.append('"')
    }

    fun obj(body: JsonWriter.() -> Unit) { sb.append('{'); first = true; body(); sb.append('}'); first = false }
    fun objField(k: String, body: JsonWriter.() -> Unit) { key(k); obj(body) }
    fun field(k: String, v: String) { key(k); str(v) }
    fun field(k: String, v: Number) { key(k); sb.append(if (v is Double && v % 1.0 == 0.0) v.toLong().toString() else v.toString()) }
    fun value(v: String) { comma(); str(v) }
    fun <T> array(k: String, items: List<T>, each: JsonWriter.(T) -> Unit) {
        key(k); sb.append('[')
        var firstElement = true
        for (it in items) {
            if (!firstElement) sb.append(',')
            firstElement = false
            first = true
            each(it)
        }
        sb.append(']'); first = false
    }

    override fun toString() = sb.toString()
}
