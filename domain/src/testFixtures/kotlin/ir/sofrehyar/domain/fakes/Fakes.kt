package ir.sofrehyar.domain.fakes

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.UnitBridge
import ir.sofrehyar.domain.model.CostTier
import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientAlias
import ir.sofrehyar.domain.model.IngredientCategory
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.InventorySettings
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.Clock
import ir.sofrehyar.domain.repository.InventoryRepository
import ir.sofrehyar.domain.repository.SettingsRepository
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.model.Substitution
import ir.sofrehyar.domain.recommend.CookRecord
import ir.sofrehyar.domain.recommend.CookingHistoryRepository
import ir.sofrehyar.domain.repository.CookingPreferences
import ir.sofrehyar.domain.repository.CookingPreferencesRepository
import ir.sofrehyar.domain.repository.FavoritesRepository
import ir.sofrehyar.domain.repository.RecipeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** 6 Azar 1405 (2026-11-27). */
const val TODAY = 20_784L

class FakeClock(var today: Long = TODAY) : Clock {
    override fun todayEpochDay() = today
    override fun nowMillis() = today * 86_400_000L + 12 * 3_600_000L
}

class InMemoryInventory : InventoryRepository {
    private val state = MutableStateFlow<List<InventoryItem>>(emptyList())
    private var nextId = 1L
    val items: List<InventoryItem> get() = state.value

    override fun observeAll(): Flow<List<InventoryItem>> = state
    override suspend fun getAll() = state.value
    override suspend fun get(id: Long) = state.value.firstOrNull { it.id == id }
    override suspend fun insert(item: InventoryItem): Long {
        require(item.id == 0L)
        val id = nextId++
        state.value = state.value + item.copy(id = id)
        return id
    }
    override suspend fun update(item: InventoryItem) {
        require(state.value.any { it.id == item.id }) { "no item ${item.id}" }
        state.value = state.value.map { if (it.id == item.id) item else it }
    }
    override suspend fun delete(id: Long): InventoryItem? {
        val old = get(id) ?: return null
        state.value = state.value.filter { it.id != id }
        return old
    }
    override suspend fun restore(item: InventoryItem) {
        require(get(item.id) == null)
        state.value = state.value + item
    }
}

class InMemoryCatalog(
    var categories: List<IngredientCategory> = TestCatalog.categories,
    var ingredients: List<Ingredient> = TestCatalog.ingredients,
    var aliases: List<IngredientAlias> = TestCatalog.aliases,
) : CatalogRepository {
    val customs = mutableListOf<CustomIngredient>()
    override suspend fun categories() = categories
    override suspend fun ingredients() = ingredients
    override suspend fun aliases() = aliases
    override suspend fun ingredient(id: String) = ingredients.firstOrNull { it.id == id }
    override suspend fun category(id: String) = categories.firstOrNull { it.id == id }
    override suspend fun customIngredients() = customs.toList()
    override suspend fun customIngredient(id: Long) = customs.firstOrNull { it.id == id }
    override suspend fun insertCustom(custom: CustomIngredient): Long {
        val id = (customs.maxOfOrNull { it.id } ?: 0) + 1
        customs += custom.copy(id = id)
        return id
    }
}

class FakeSettings(initial: InventorySettings = InventorySettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override fun observeInventorySettings(): Flow<InventorySettings> = state
    override suspend fun inventorySettings() = state.value
}

/** A small slice of the real catalog, enough to exercise every rule. */
object TestCatalog {
    val categories = listOf(
        IngredientCategory("cat.protein", "گوشت و مرغ", 1, isHighRisk = true),
        IngredientCategory("cat.dairy", "لبنیات و تخم‌مرغ", 2, isHighRisk = true),
        IngredientCategory("cat.veg", "سبزی و صیفی", 3),
        IngredientCategory("cat.grain", "غلات و حبوبات", 4),
        IngredientCategory("cat.other", "سایر", 9),
    )
    val ingredients = listOf(
        Ingredient("ing.chicken_breast", "سینه مرغ", "cat.protein", Dimension.MASS, costTier = CostTier.EXPENSIVE),
        Ingredient("grp.stew_meat", "گوشت خورشتی", "cat.protein", Dimension.MASS, isGroup = true),
        Ingredient("ing.beef_stew", "گوشت گوساله خورشتی", "cat.protein", Dimension.MASS, parentId = "grp.stew_meat"),
        Ingredient("ing.lamb_stew", "گوشت گوسفندی خورشتی", "cat.protein", Dimension.MASS, parentId = "grp.stew_meat"),
        Ingredient("ing.egg", "تخم‌مرغ", "cat.dairy", Dimension.COUNT, bridge = UnitBridge(gramsPerPiece = 50.0)),
        Ingredient("ing.yogurt", "ماست", "cat.dairy", Dimension.MASS),
        Ingredient("ing.butter", "کره", "cat.dairy", Dimension.MASS),
        Ingredient("ing.potato", "سیب‌زمینی", "cat.veg", Dimension.MASS),
        Ingredient("ing.eggplant", "بادمجان", "cat.veg", Dimension.MASS),
        Ingredient("ing.tomato", "گوجه‌فرنگی", "cat.veg", Dimension.COUNT),
        Ingredient("ing.onion", "پیاز", "cat.veg", Dimension.COUNT),
        Ingredient(
            "ing.rice", "برنج", "cat.grain", Dimension.MASS,
            isPerishable = false, defaultStorage = StorageType.PANTRY,
        ),
        Ingredient("ing.old_cheese", "پنیر قدیمی", "cat.dairy", Dimension.MASS, isRetired = true),
    )
    val aliases = listOf(
        IngredientAlias("ing.eggplant", "بادنجان"),
        IngredientAlias("ing.tomato", "گوجه"),
    )
}

class InMemoryRecipes(var list: List<Recipe>, var subs: List<Substitution> = emptyList()) : RecipeRepository {
    override suspend fun recipes() = list
    override suspend fun recipe(id: String) = list.firstOrNull { it.id == id }
    override suspend fun substitutions() = subs
}

class InMemoryFavorites(initial: Set<String> = emptySet()) : FavoritesRepository {
    val ids = MutableStateFlow(initial)
    override fun observeIds(): Flow<Set<String>> = ids
    override suspend fun setFavorite(recipeId: String, favorite: Boolean) {
        ids.value = if (favorite) ids.value + recipeId else ids.value - recipeId
    }
}

class FakeCookingPreferences(initial: CookingPreferences = CookingPreferences()) : CookingPreferencesRepository {
    val state = MutableStateFlow(initial)
    override fun observe(): Flow<CookingPreferences> = state
    override suspend fun setServings(servings: Int) { state.value = state.value.copy(servings = servings) }
    override suspend fun setMaxMinutes(minutes: Int?) { state.value = state.value.copy(maxMinutes = minutes) }
    override suspend fun setAll(prefs: CookingPreferences) { state.value = prefs }
}

class InMemoryHistory : CookingHistoryRepository {
    val rows = mutableMapOf<Long, CookRecord>()
    private val count = MutableStateFlow(0)
    private var next = 1L
    override suspend fun record(recipeId: String, recipeName: String, servings: Int, cookedEpochDay: Long, nowMillis: Long): Long {
        val id = next++; rows[id] = CookRecord(recipeId, cookedEpochDay); count.value = rows.size; return id
    }
    override suspend fun delete(historyId: Long) { rows.remove(historyId); count.value = rows.size }
    override fun changes(): Flow<Int> = count
    override suspend fun recent(sinceEpochDay: Long) = rows.values.filter { it.cookedEpochDay >= sinceEpochDay }
}
