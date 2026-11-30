package ir.sofrehyar.domain.recommend

import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.Clock
import ir.sofrehyar.domain.repository.CookingPreferences
import ir.sofrehyar.domain.repository.CookingPreferencesRepository
import ir.sofrehyar.domain.repository.InventoryRepository
import ir.sofrehyar.domain.repository.RecipeRepository
import ir.sofrehyar.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** Everything a screen needs to show suggestions for the current inventory and choices. */
data class SuggestionsState(
    val preferences: CookingPreferences,
    val recommendations: Recommendations,
    val inventoryIsEmpty: Boolean,
    /** Every recipe evaluated, for search and favourites, keyed by id. */
    val byId: Map<String, Suggestion>,
)

class SuggestionsService(
    private val recipes: RecipeRepository,
    private val catalog: CatalogRepository,
    private val inventory: InventoryRepository,
    private val settings: SettingsRepository,
    private val preferences: CookingPreferencesRepository,
    private val history: CookingHistoryRepository,
    private val clock: Clock,
    /** Emits now and then (production: every minute) so a date change re-evaluates expiry. */
    private val ticks: Flow<Unit> = flowOf(Unit),
    /** Where the evaluation runs; production passes Dispatchers.Default to keep it off the main thread. */
    private val computeOn: CoroutineContext = EmptyCoroutineContext,
) {
    private var engine: RecommendationEngine? = null

    suspend fun engine(): RecommendationEngine =
        engine ?: RecommendationEngine(catalog.ingredients().associateBy { it.id }, recipes.substitutions()).also { engine = it }

    fun observe(): Flow<SuggestionsState> =
        combine(
            inventory.observeAll(),
            settings.observeInventorySettings(),
            preferences.observe(),
            history.changes(),
            ticks.map { clock.todayEpochDay() }.distinctUntilChanged(),
        ) { items, inv, prefs, _, today ->
            val eng = engine()
            val all = recipes.recipes()
            val s = EngineSettings(
                servings = prefs.servings, maxMinutes = prefs.maxMinutes, inventory = inv,
                staples = prefs.staples, excluded = prefs.excluded,
            )
            val cooked = history.recent(today - 7)
            val rec = eng.recommend(all, items, s, cooked, today)
            val byId = (rec.main + rec.excluded + rec.unsuitable).associateBy { it.recipe.id }
            SuggestionsState(prefs, rec, items.isEmpty(), byId)
        }.flowOn(computeOn)

    /**
     * «با دم‌دستی‌ها بپز»: what can be cooked with just these ingredients, amounts unknown.
     * Nothing is read from or written to the inventory.
     */
    suspend fun tryWith(ingredientIds: Set<String>): Recommendations = withContext(computeOn) {
        val today = clock.todayEpochDay()
        val prefs = preferences.observe().first()
        val items = atHandItems(ingredientIds, today)
        val s = EngineSettings(
            servings = prefs.servings, maxMinutes = prefs.maxMinutes, inventory = settings.inventorySettings(),
            staples = prefs.staples, excluded = prefs.excluded,
        )
        engine().recommend(recipes.recipes(), items, s, history.recent(today - 7), today)
    }

    private fun atHandItems(ingredientIds: Set<String>, today: Long): List<InventoryItem> =
        ingredientIds.mapIndexed { i, id ->
            InventoryItem(
                id = -(i + 1).toLong(), ref = IngredientRef.Catalog(id), quantity = null, storage = StorageType.PANTRY,
                lastConfirmedEpochDay = today, createdAtMillis = 0, updatedAtMillis = 0,
            )
        }

    /** One recipe for a chosen number of servings (recipe detail screen). */
    suspend fun evaluate(recipe: Recipe, servings: Int, prefs: CookingPreferences, picked: Set<String>? = null): Suggestion {
        val today = clock.todayEpochDay()
        return engine().evaluate(
            recipe, servings, picked?.let { atHandItems(it, today) } ?: inventory.getAll(),
            EngineSettings(servings, prefs.maxMinutes, settings.inventorySettings(), prefs.staples, prefs.excluded),
            history.recent(today - 7), today,
        )
    }
}
