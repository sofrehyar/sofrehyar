package ir.sofrehyar.app.feature.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import ir.sofrehyar.app.ui.FirstUseGuide
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.sofrehyar.app.feature.inventory.QuickPickGroup
import ir.sofrehyar.app.feature.inventory.QuickPickItem
import ir.sofrehyar.app.ui.components.BottomActions
import ir.sofrehyar.app.ui.components.Hint
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.SecondaryButton
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.domain.inventory.InventoryManager
import ir.sofrehyar.domain.inventory.QuickPick
import ir.sofrehyar.domain.recommend.Suggestion
import ir.sofrehyar.domain.recommend.SuggestionsService
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.InventoryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AtHandState(
    val groups: List<QuickPickGroup> = emptyList(),
    val picked: Set<String> = emptySet(),
    /** Dishes for the ticked items; null until something is ticked. */
    val results: List<Suggestion>? = null,
    /** How many ticked items were added to the inventory, once the user asks for it. */
    val addedCount: Int? = null,
)

@HiltViewModel
class AtHandViewModel @Inject constructor(
    private val service: SuggestionsService,
    private val catalog: CatalogRepository,
    private val inventory: InventoryRepository,
    private val manager: InventoryManager,
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val _state = MutableStateFlow(
        AtHandState(picked = savedState.get<ArrayList<String>>(PICKED_KEY).orEmpty().toSet()),
    )
    val state: StateFlow<AtHandState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        calculateResults(_state.value.picked)
        viewModelScope.launch {
            val names = catalog.ingredients().associate { it.id to it.nameFa }
            val groups = QuickPick.GROUPS.map { g ->
                QuickPickGroup(g.title, g.ingredientIds.mapNotNull { id -> names[id]?.let { QuickPickItem(id, it) } })
            }
            _state.update { it.copy(groups = groups) }
        }
    }

    fun toggle(id: String) {
        val previous = _state.value.picked
        val picked = if (id in previous) previous - id else previous + id
        savedState[PICKED_KEY] = ArrayList(picked)
        _state.update { it.copy(picked = picked, addedCount = null, results = null) }
        calculateResults(picked)
    }

    private fun calculateResults(picked: Set<String>) {
        job?.cancel()
        if (picked.isEmpty()) return
        job = viewModelScope.launch {
            val results = service.tryWith(picked).main
            _state.update { if (it.picked == picked) it.copy(results = results) else it }
        }
    }

    /** Optional: keep the ticked items in the inventory too (amounts unknown). */
    fun addToInventory() = viewModelScope.launch {
        val picked = _state.value.picked
        val n = QuickPick.addAll(picked, manager, catalog, inventory)
        _state.update { if (it.picked == picked) it.copy(addedCount = n) else it }
    }

    private companion object {
        const val PICKED_KEY = "at_hand_ingredients"
    }
}

/**
 * «با دم‌دستی‌ها بپز» (phase 2 design): tick what is at hand and see what can be cooked right now.
 * Nothing is saved unless the user asks for it at the end.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AtHandScreen(onBack: () -> Unit, onOpenRecipe: (String, Set<String>) -> Unit, vm: AtHandViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val results = s.results.orEmpty()
    val resultsIndex = 1 + s.groups.size // hint + groups come first

    Column(Modifier.fillMaxSize()) {
        TopBar("با دم‌دستی‌ها بپز", onBack = onBack)
        LazyColumn(
            Modifier.weight(1f),
            state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { FirstUseGuide("at_hand", "با مواد دم‌دستی چه می‌شود پخت؟", "مواد را تیک بزنید تا پیشنهاد بگیرید. ثبت در موجودی اختیاری است.") }
            items(s.groups, key = { it.title }) { g ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(g.title, Modifier.padding(top = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (item in g.items) {
                            val on = item.id in s.picked
                            FilterChip(
                                selected = on,
                                onClick = { vm.toggle(item.id) },
                                label = { Text(if (on) "✓ ${item.name}" else item.name) },
                                modifier = Modifier.semantics { stateDescription = if (on) "انتخاب شده" else "انتخاب نشده" },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Palette.GreenSoft,
                                    selectedLabelColor = Palette.Green,
                                ),
                            )
                        }
                    }
                }
            }
            if (s.results != null) {
                item(key = "results-header") {
                    Column(Modifier.padding(top = 12.dp)) {
                        Text(
                            if (results.isEmpty()) "فعلاً غذایی با همین‌ها جور نشد"
                            else "${PersianDigits.toPersian(results.size)} غذا با همین‌ها",
                            Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Hint(
                            if (results.isEmpty()) "چند ماده دیگر تیک بزنید."
                            else "چون مقدارها را نمی‌دانیم، پیش از پخت یک نگاه بیندازید.",
                        )
                    }
                }
                items(results, key = { "r-" + it.recipe.id }) { sug -> RecipeCard(sug, { onOpenRecipe(sug.recipe.id, s.picked) }) }
                if (s.picked.isNotEmpty()) {
                    item(key = "add") {
                        Column(Modifier.padding(top = 8.dp)) {
                            if (s.addedCount != null) {
                                Hint(
                                    if (s.addedCount == 0) "همه این‌ها از قبل در موجودی بودند."
                                    else "${PersianDigits.toPersian(s.addedCount!!)} ماده به موجودی اضافه شد.",
                                    color = Palette.Green,
                                )
                            } else {
                                SecondaryButton("این‌ها را به موجودی هم اضافه کنید", { vm.addToInventory() })
                            }
                        }
                    }
                }
            }
        }
        if (results.isNotEmpty()) {
            // The ticked list is long; this jumps to the dishes.
            BottomActions {
                PrimaryButton(
                    "دیدن ${PersianDigits.toPersian(results.size)} غذا",
                    { scope.launch { list.animateScrollToItem(resultsIndex) } },
                    Modifier.weight(1f),
                )
            }
        }
    }
}
