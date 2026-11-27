package ir.sofrehyar.core.data.repository

import androidx.room.withTransaction
import ir.sofrehyar.core.common.PersianText
import ir.sofrehyar.core.data.content.ContentGate
import ir.sofrehyar.core.data.db.ContentMetaEntity
import ir.sofrehyar.core.data.db.SofrehyarDatabase
import ir.sofrehyar.core.data.db.toDomain
import ir.sofrehyar.core.data.db.toEntity
import ir.sofrehyar.domain.content.CatalogChanges
import ir.sofrehyar.domain.content.CatalogStore
import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientAlias
import ir.sofrehyar.domain.model.IngredientCategory
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.InventoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomInventoryRepository @Inject constructor(private val db: SofrehyarDatabase) : InventoryRepository {
    private val dao = db.inventoryDao()

    override fun observeAll(): Flow<List<InventoryItem>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getAll(): List<InventoryItem> = dao.getAll().map { it.toDomain() }

    override suspend fun get(id: Long): InventoryItem? = dao.get(id)?.toDomain()

    override suspend fun insert(item: InventoryItem): Long {
        require(item.id == 0L) { "insert expects a new item (id 0), got ${item.id}" }
        return dao.insert(item.toEntity())
    }

    override suspend fun update(item: InventoryItem) {
        val changed = dao.update(item.toEntity())
        check(changed == 1) { "inventory item ${item.id} does not exist" }
    }

    override suspend fun delete(id: Long): InventoryItem? = db.withTransaction {
        val old = dao.get(id) ?: return@withTransaction null
        dao.delete(id)
        old.toDomain()
    }

    override suspend fun restore(item: InventoryItem) {
        require(item.id != 0L) { "restore expects the id of a deleted item" }
        dao.insert(item.toEntity())
    }
}

/**
 * Catalog reads are cached in memory: the catalog only changes with a content update, and
 * search runs on every keystroke. Custom ingredients are small and read through.
 */
@Singleton
class RoomCatalogRepository @Inject constructor(
    private val db: SofrehyarDatabase,
    private val gate: ContentGate,
) : CatalogRepository {
    private val dao = db.catalogDao()
    private val lock = Mutex()

    @Volatile private var categories: List<IngredientCategory>? = null
    @Volatile private var ingredients: Map<String, Ingredient>? = null
    @Volatile private var aliases: List<IngredientAlias>? = null

    /** Under the same lock as loading, so a load that started before a content update cannot win. */
    suspend fun invalidate() = lock.withLock {
        categories = null
        ingredients = null
        aliases = null
    }

    // Catalog reads wait for the bundled content to be installed, so the first launch never
    // caches an empty catalog.

    override suspend fun categories(): List<IngredientCategory> =
        categories ?: run {
            gate.await()
            lock.withLock { categories ?: dao.categories().map { it.toDomain() }.also { categories = it } }
        }

    private suspend fun ingredientMap(): Map<String, Ingredient> =
        ingredients ?: run {
            gate.await()
            lock.withLock {
                ingredients ?: dao.ingredients().map { it.toDomain() }.associateBy { it.id }.also { ingredients = it }
            }
        }

    override suspend fun ingredients(): List<Ingredient> = ingredientMap().values.toList()

    override suspend fun aliases(): List<IngredientAlias> =
        aliases ?: run {
            gate.await()
            lock.withLock { aliases ?: dao.aliases().map { it.toDomain() }.also { aliases = it } }
        }

    override suspend fun ingredient(id: String): Ingredient? = ingredientMap()[id]

    override suspend fun category(id: String): IngredientCategory? = categories().firstOrNull { it.id == id }

    override suspend fun customIngredients(): List<CustomIngredient> = dao.customIngredients().map { it.toDomain() }

    override suspend fun customIngredient(id: Long): CustomIngredient? = dao.customIngredient(id)?.toDomain()

    /** Returns the existing id if an item with the same normalised name already exists. */
    override suspend fun insertCustom(custom: CustomIngredient): Long = db.withTransaction {
        dao.customIngredientByKey(PersianText.compactKey(custom.name))?.id
            ?: dao.insertCustom(custom.copy(id = 0).toEntity())
    }
}

@Singleton
class RoomCatalogStore @Inject constructor(
    private val db: SofrehyarDatabase,
    private val catalogRepository: RoomCatalogRepository,
) : CatalogStore {
    private val catalog = db.catalogDao()
    private val inventory = db.inventoryDao()

    override suspend fun installedContentVersion(): Int? = catalog.meta(KEY_CATALOG_VERSION)?.toIntOrNull()

    override suspend fun installedIngredientIds(): Set<String> = catalog.ingredientIds().toSet()

    override suspend fun ingredientIdsReferencedByUserData(): Set<String> =
        (inventory.referencedIngredientIds() + catalog.preferenceIngredientIds() + catalog.consumptionIngredientIds()).toSet()

    override suspend fun apply(changes: CatalogChanges) {
        db.withTransaction {
            catalog.upsertCategories(changes.upsertCategories.map { it.toEntity() })
            // Groups first, so that members' parentId foreign keys resolve.
            catalog.upsertIngredients(changes.upsertIngredients.sortedByDescending { it.isGroup }.map { it.toEntity() })
            catalog.clearAliases()
            if (changes.retireIngredientIds.isNotEmpty()) catalog.retireIngredients(changes.retireIngredientIds.toList())
            if (changes.deleteIngredientIds.isNotEmpty()) {
                val ids = changes.deleteIngredientIds.toList()
                // Retired members may still point at a group that is going away.
                catalog.detachFromParents(ids)
                catalog.deleteIngredients(ids)
            }
            catalog.insertAliases(changes.aliases.map { it.toEntity() })
            catalog.deleteUnusedCategories(changes.upsertCategories.map { it.id })
            catalog.putMeta(ContentMetaEntity(KEY_CATALOG_VERSION, changes.contentVersion.toString()))
        }
        catalogRepository.invalidate()
    }

    companion object {
        const val KEY_CATALOG_VERSION = "catalogContentVersion"
    }
}
