package ir.sofrehyar.domain.inventory

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.PersianCollation
import ir.sofrehyar.core.common.PersianText
import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientAlias
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.repository.CatalogRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class IngredientHit(
    val ref: IngredientRef,
    val name: String,
    /** The alias that matched, if the match was not on the main name: «بادنجان → بادمجان». */
    val matchedAlias: String?,
    val categoryId: String,
    val dimension: Dimension,
    val isCustom: Boolean,
    val score: Int,
)

/**
 * Search over catalog names, aliases and the user's own custom items. Groups such as
 * «گوشت خورشتی» and retired items are not offered when adding to the inventory, because
 * a real item is always one specific thing.
 */
class IngredientSearch(private val catalog: CatalogRepository) {

    private class Entry(
        val ref: IngredientRef,
        val name: String,
        val alias: String?,
        val categoryId: String,
        val dimension: Dimension,
        val isCustom: Boolean,
        val key: String,
    )

    private val lock = Mutex()

    @Volatile private var cache: List<Entry>? = null

    /**
     * Call after the catalog or custom items change. Taking the lock means a load that was
     * already running finishes first, so its (possibly stale) result is the one discarded.
     */
    suspend fun invalidate() = lock.withLock { cache = null }

    suspend fun search(query: String, limit: Int = 20): List<IngredientHit> {
        if (PersianText.key(query).isEmpty()) return emptyList()
        val best = HashMap<IngredientRef, IngredientHit>()
        for (e in entries()) {
            var score = PersianText.matchScore(query, e.key)
            if (score == 0) continue
            if (e.alias != null) score -= 5 // a main-name match outranks an equal alias match
            val existing = best[e.ref]
            if (existing == null || score > existing.score) {
                best[e.ref] = IngredientHit(e.ref, e.name, e.alias, e.categoryId, e.dimension, e.isCustom, score)
            }
        }
        return best.values
            .sortedWith(
                compareByDescending<IngredientHit> { it.score }
                    .thenBy { it.name.length }
                    .thenBy { PersianCollation.sortKey(it.name) },
            )
            .take(limit)
    }

    /** Exact (normalised) match on a catalog name or alias, used to stop duplicate custom items. */
    suspend fun exactCatalogMatch(name: String): Ingredient? {
        val key = PersianText.key(name)
        if (key.isEmpty()) return null
        val compact = key.replace(" ", "")
        val entry = entries().firstOrNull {
            !it.isCustom && (it.key == key || it.key.replace(" ", "") == compact)
        } ?: return null
        return catalog.ingredient((entry.ref as IngredientRef.Catalog).ingredientId)
    }

    /** A group such as «گوشت خورشتی» is not a real item; the user should pick a member. */
    suspend fun exactGroupMatch(name: String): Ingredient? {
        val compact = PersianText.compactKey(name)
        if (compact.isEmpty()) return null
        return catalog.ingredients().firstOrNull { it.isGroup && PersianText.compactKey(it.nameFa) == compact }
    }

    suspend fun exactCustomMatch(name: String): CustomIngredient? {
        val compact = PersianText.compactKey(name)
        if (compact.isEmpty()) return null
        return catalog.customIngredients().firstOrNull { PersianText.compactKey(it.name) == compact }
    }

    private suspend fun entries(): List<Entry> {
        cache?.let { return it }
        return lock.withLock { cache ?: load().also { cache = it } }
    }

    private suspend fun load(): List<Entry> {
        val ingredients = catalog.ingredients().filter { !it.isGroup && !it.isRetired }
        val byId = ingredients.associateBy { it.id }
        val list = ArrayList<Entry>()
        for (i in ingredients) {
            list += Entry(IngredientRef.Catalog(i.id), i.nameFa, null, i.categoryId, i.dimension, false, PersianText.key(i.nameFa))
        }
        for (a: IngredientAlias in catalog.aliases()) {
            val i = byId[a.ingredientId] ?: continue
            list += Entry(IngredientRef.Catalog(i.id), i.nameFa, a.alias, i.categoryId, i.dimension, false, PersianText.key(a.alias))
        }
        for (c in catalog.customIngredients()) {
            list += Entry(IngredientRef.Custom(c.id), c.name, null, c.categoryId, c.dimension, true, PersianText.key(c.name))
        }
        return list
    }
}
