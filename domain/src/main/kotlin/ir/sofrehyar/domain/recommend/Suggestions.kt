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
) {
    private var engine: RecommendationEngine? = null

    suspend fun engine(): RecommendationEngine =
        engine ?: RecommendationEngine(catalog.ingredients().associateBy { it.id }, recipes.substitutions()).also { engine = it }

    fun observe(): Flow<SuggestionsState> =
        combine(inventory.observeAll(), settings.observeInventorySettings(), preferences.observe()) { items, inv, prefs ->
            val today = clock.todayEpochDay()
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
        }

    /** One recipe for a chosen number of servings (recipe detail screen). */
    suspend fun evaluate(recipe: Recipe, servings: Int, prefs: CookingPreferences): Suggestion {
        val today = clock.todayEpochDay()
        return engine().evaluate(
            recipe, servings, inventory.getAll(),
            EngineSettings(servings, prefs.maxMinutes, settings.inventorySettings(), prefs.staples, prefs.excluded),
            history.recent(today - 7), today,
        )
    }
}
