package ir.sofrehyar.app.feature.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.sofrehyar.core.common.PersianText
import ir.sofrehyar.domain.content.RecipeRules
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.inventory.AddTarget
import ir.sofrehyar.domain.inventory.InventoryManager
import ir.sofrehyar.domain.inventory.ItemInput
import ir.sofrehyar.domain.recommend.CookingPlan
import ir.sofrehyar.domain.recommend.CookingService
import ir.sofrehyar.domain.recommend.Suggestion
import ir.sofrehyar.domain.recommend.SuggestionsService
import ir.sofrehyar.domain.recommend.SuggestionsState
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.CookingPreferencesRepository
import ir.sofrehyar.domain.repository.FavoritesRepository
import ir.sofrehyar.domain.repository.InventoryRepository
import ir.sofrehyar.domain.repository.RecipeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

internal enum class RecipeOccasion(val label: String, val recipeIds: Set<String>) {
    NOWRUZ("نوروز", setOf("rec.sabzi_polo", "rec.mahi_tanori_gerdoo")),
    YALDA("یلدا", setOf("rec.ash_anar", "rec.salad_anar_kalam", "rec.anar_polo", "rec.morgh_anar_o_narenj")),
    RAMADAN("رمضان", setOf("rec.ash_reshteh", "rec.halim_gandom", "rec.ash_mash_shalgham")),
    MUHARRAM("محرم و نذری", setOf("rec.gheymeh", "rec.adas_polo", "rec.ash_reshteh", "rec.halim_gandom", "rec.sholeh_mashhadi")),
}

/** Home, recipe list and favourites all read the same evaluated suggestions. */
@HiltViewModel
class SuggestionsViewModel @Inject constructor(
    service: SuggestionsService,
    private val preferences: CookingPreferencesRepository,
    favorites: FavoritesRepository,
    private val catalog: CatalogRepository,
) : ViewModel() {

    val state: StateFlow<SuggestionsState?> =
        service.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val favoriteIds: StateFlow<Set<String>> =
        favorites.observeIds().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val _tag = MutableStateFlow<String?>(null)
    val tag: StateFlow<String?> = _tag.asStateFlow()

    private val _dishType = MutableStateFlow<String?>(null)
    val dishType: StateFlow<String?> = _dishType.asStateFlow()

    private val _occasion = MutableStateFlow<RecipeOccasion?>(null)
    internal val occasion = _occasion.asStateFlow()

    private val _tagsById = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    /** Recipe list: every recipe, filtered by search text (name or ingredient) and computed tag. */
    val searchResults: StateFlow<List<Suggestion>?> =
        combine(state.filterNotNull(), _query, _tag, _tagsById, combine(_dishType, _occasion, ::Pair)) { s, q, tag, tags, (type, occasion) ->
            val key = PersianText.key(q)
            val all = (s.recommendations.main + s.recommendations.excluded + s.recommendations.unsuitable)
            val matched = all.filter { sug ->
                (tag == null || tag in tags[sug.recipe.id].orEmpty()) &&
                    (type == null || sug.recipe.dishType == type) &&
                    (occasion == null || sug.recipe.id in occasion.recipeIds) &&
                    (key.isEmpty() || matches(sug, key))
            }
            if (occasion == null) matched else matched.sortedBy { it.status }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            state.filterNotNull().collect { s ->
                if (_tagsById.value.isEmpty()) {
                    val cat = catalog.ingredients().associateBy { it.id }
                    _tagsById.value = s.byId.mapValues { (_, sug) -> RecipeRules.computedTags(sug.recipe, cat) + sug.recipe.tags }
                }
            }
        }
    }

    private fun matches(s: Suggestion, key: String): Boolean =
        PersianText.matchScore(key, PersianText.key(s.recipe.nameFa)) > 0 ||
            s.lines.any { !it.ingredient.optional && PersianText.matchScore(key, PersianText.key(it.name)) > 0 }

    fun setQuery(q: String) = _query.update { q }
    fun setTag(t: String?) = _tag.update { t }
    internal fun setOccasion(value: RecipeOccasion?) { _occasion.value = value }
    fun setDishType(t: String?) = _dishType.update { t }
    fun tagsOf(id: String): Set<String> = _tagsById.value[id].orEmpty()

    fun setServings(n: Int) = viewModelScope.launch { preferences.setServings(n.coerceIn(1, 12)) }
    fun setMaxMinutes(m: Int?) = viewModelScope.launch { preferences.setMaxMinutes(m) }
}

data class RecipeDetailState(
    val recipe: Recipe? = null,
    val missing: Boolean = false,
    val servings: Int = 4,
    val suggestion: Suggestion? = null,
    val favorite: Boolean = false,
    /** «تخم‌مرغ، لبنیات»; empty when none of the listed groups is used. */
    val allergens: List<String> = emptyList(),
    /** Set while the «پختم» confirmation is open. */
    val plan: CookingPlan? = null,
)

@HiltViewModel
class RecipeDetailViewModel @Inject constructor(
    private val recipes: RecipeRepository,
    private val service: SuggestionsService,
    private val cooking: CookingService,
    private val favorites: FavoritesRepository,
    private val preferences: CookingPreferencesRepository,
    private val inventory: InventoryRepository,
    private val manager: InventoryManager,
    private val catalog: CatalogRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(RecipeDetailState())
    val state: StateFlow<RecipeDetailState> = _state.asStateFlow()
    private val servings = MutableStateFlow<Int?>(null)
    private var loadedId: String? = null

    private var picked: Set<String>? = null

    fun load(id: String, picked: Set<String>? = null) {
        if (id == loadedId) return
        loadedId = id
        this.picked = picked
        viewModelScope.launch {
            val recipe = recipes.recipe(id)
            if (recipe == null) { _state.update { it.copy(missing = true) }; return@launch }
            val cat = catalog.ingredients().associateBy { it.id }
            val allergens = RecipeRules.allergens(recipe, cat).sortedBy { it.ordinal }.map { it.faName }
            _state.update { it.copy(recipe = recipe, allergens = allergens) }
            // Re-evaluate whenever the inventory, the preferences or the servings change.
            combine(inventory.observeAll(), preferences.observe(), servings) { _, prefs, n -> prefs to (n ?: prefs.servings) }
                .collect { (prefs, n) ->
                    val s = service.evaluate(recipe, n, prefs, picked)
                    _state.update { it.copy(servings = n, suggestion = s) }
                }
        }
        viewModelScope.launch {
            favorites.observeIds().map { id in it }.collect { f -> _state.update { it.copy(favorite = f) } }
        }
    }

    fun changeServings(delta: Int) = servings.update { ((it ?: _state.value.servings) + delta).coerceIn(1, 12) }

    fun toggleFavorite() = viewModelScope.launch {
        val id = loadedId ?: return@launch
        favorites.setFavorite(id, !_state.value.favorite)
    }

    fun startCooking() = viewModelScope.launch {
        val s = _state.value.suggestion ?: return@launch
        val plan = if (picked == null) cooking.plan(s)
        else CookingPlan(s.recipe.id, s.recipe.nameFa, s.servings, emptyList(), emptyList())
        _state.update { it.copy(plan = plan) }
    }

    fun dismissPlan() = _state.update { it.copy(plan = null) }

    /** «دارم» on a line that is not in the inventory: add it with an unknown amount and no date. */
    fun markHave(ingredientId: String) = viewModelScope.launch {
        val ing = catalog.ingredient(ingredientId) ?: return@launch
        manager.add(AddTarget.Catalog(ingredientId), ItemInput(quantity = null, storage = ing.defaultStorage))
    }
}
