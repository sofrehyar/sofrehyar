package ir.sofrehyar.domain.content

import ir.sofrehyar.core.common.PersianText
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientAlias
import ir.sofrehyar.domain.model.IngredientCategory

/** The catalog part of the content shipped in assets (ingredients.json). */
data class CatalogBundle(
    val contentVersion: Int,
    val categories: List<IngredientCategory>,
    val ingredients: List<Ingredient>,
    val aliases: List<IngredientAlias>,
)

/** The changes one content update makes, applied by the data layer in a single transaction. */
data class CatalogChanges(
    val contentVersion: Int,
    val upsertCategories: List<IngredientCategory>,
    val upsertIngredients: List<Ingredient>,
    /** Gone from the new catalog and not referenced by user data: safe to delete. */
    val deleteIngredientIds: Set<String>,
    /** Gone from the new catalog but still used by the user's inventory or preferences: kept, hidden. */
    val retireIngredientIds: Set<String>,
    /** Aliases are replaced wholesale. */
    val aliases: List<IngredientAlias>,
)

interface CatalogStore {
    suspend fun installedContentVersion(): Int?
    suspend fun installedIngredientIds(): Set<String>

    /** Ingredient ids referenced by inventory items, preferences or substitutions the user made. */
    suspend fun ingredientIdsReferencedByUserData(): Set<String>

    /** Must run in one transaction and never touch user tables. */
    suspend fun apply(changes: CatalogChanges)
}

class CatalogValidationException(val errors: List<String>) : IllegalStateException(errors.joinToString("\n"))

/**
 * Brings the installed catalog up to the bundled version. Content ids are permanent, so a
 * content update can never wipe the user's inventory: an ingredient that left the catalog
 * but is still referenced is retired (kept and hidden from search), not deleted.
 */
class CatalogSync(private val store: CatalogStore) {

    sealed interface Result {
        data object UpToDate : Result
        data class Applied(val changes: CatalogChanges) : Result
    }

    suspend fun sync(bundle: CatalogBundle): Result {
        val errors = validate(bundle)
        if (errors.isNotEmpty()) throw CatalogValidationException(errors)
        val installed = store.installedContentVersion()
        if (installed != null && installed >= bundle.contentVersion) return Result.UpToDate

        val newIds = bundle.ingredients.map { it.id }.toSet()
        val gone = store.installedIngredientIds() - newIds
        val referenced = store.ingredientIdsReferencedByUserData()
        val changes = CatalogChanges(
            contentVersion = bundle.contentVersion,
            upsertCategories = bundle.categories,
            upsertIngredients = bundle.ingredients.map { it.copy(isRetired = false) },
            deleteIngredientIds = gone - referenced,
            retireIngredientIds = gone intersect referenced,
            aliases = bundle.aliases,
        )
        store.apply(changes)
        return Result.Applied(changes)
    }

    companion object {
        private val ID_PATTERN = Regex("^[a-z]+(\\.[a-z0-9_]+)+$")
        private val ARABIC_LETTERS = Regex("[يكىة]")

        /** The same checks run in CI on the content JSON before it can ship. */
        fun validate(bundle: CatalogBundle): List<String> {
            val errors = mutableListOf<String>()
            if (bundle.contentVersion < 1) errors += "contentVersion must be >= 1"

            val categoryIds = bundle.categories.map { it.id }
            categoryIds.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { errors += "duplicate category $it" }

            val byId = bundle.ingredients.groupBy { it.id }
            byId.filter { it.value.size > 1 }.keys.forEach { errors += "duplicate ingredient $it" }
            val ids = byId.keys

            for (i in bundle.ingredients) {
                if (!ID_PATTERN.matches(i.id)) errors += "bad id format ${i.id}"
                if (i.categoryId !in categoryIds) errors += "${i.id}: unknown category ${i.categoryId}"
                if (i.nameFa.isBlank()) errors += "${i.id}: empty name"
                if (ARABIC_LETTERS.containsMatchIn(i.nameFa)) errors += "${i.id}: Arabic ي/ك/ى/ة in name"
                if (i.nameFa != i.nameFa.trim()) errors += "${i.id}: surrounding spaces in name"
                i.parentId?.let { p ->
                    when {
                        p !in ids -> errors += "${i.id}: unknown parent $p"
                        byId[p]?.first()?.isGroup != true -> errors += "${i.id}: parent $p is not a group"
                    }
                }
                if (i.isGroup && i.parentId != null) errors += "${i.id}: groups cannot be nested"
                i.bridge.gramsPerPiece?.let { if (it <= 0) errors += "${i.id}: gramsPerPiece must be > 0" }
                i.bridge.gramsPerMl?.let { if (it <= 0) errors += "${i.id}: gramsPerMl must be > 0" }
            }

            // Names and aliases must not collide after normalisation, or search would be ambiguous.
            val keyOwner = HashMap<String, String>()
            fun claim(key: String, owner: String, label: String) {
                val prev = keyOwner.putIfAbsent(key, owner)
                if (prev != null && prev != owner) errors += "«$label» of $owner collides with $prev"
            }
            for (i in bundle.ingredients) claim(PersianText.compactKey(i.nameFa), i.id, i.nameFa)
            for (a in bundle.aliases) {
                if (a.ingredientId !in ids) errors += "alias «${a.alias}» points to unknown ${a.ingredientId}"
                if (ARABIC_LETTERS.containsMatchIn(a.alias)) errors += "alias «${a.alias}»: Arabic letters"
                claim(PersianText.compactKey(a.alias), a.ingredientId, a.alias)
            }
            return errors
        }
    }
}
