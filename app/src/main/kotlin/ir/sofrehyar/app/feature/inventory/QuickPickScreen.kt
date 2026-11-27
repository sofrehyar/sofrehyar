package ir.sofrehyar.app.feature.inventory

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import ir.sofrehyar.app.ui.components.TextAction
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.sofrehyar.app.ui.components.BottomActions
import ir.sofrehyar.app.ui.components.Hint
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.domain.inventory.InventoryManager
import ir.sofrehyar.domain.inventory.QuickPick
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.InventoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class QuickPickItem(val id: String, val name: String)
data class QuickPickGroup(val title: String, val items: List<QuickPickItem>)

data class QuickPickState(
    val groups: List<QuickPickGroup> = emptyList(),
    /** Already in the inventory: shown ticked and not added again. */
    val present: Set<String> = emptySet(),
    val picked: Set<String> = emptySet(),
    val saving: Boolean = false,
    /** Set when saving finished; the screen closes. */
    val savedCount: Int? = null,
)

@HiltViewModel
class QuickPickViewModel @Inject constructor(
    private val catalog: CatalogRepository,
    private val inventory: InventoryRepository,
    private val manager: InventoryManager,
) : ViewModel() {
    private val _state = MutableStateFlow(QuickPickState())
    val state: StateFlow<QuickPickState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val names = catalog.ingredients().associate { it.id to it.nameFa }
            val groups = QuickPick.GROUPS.map { g ->
                QuickPickGroup(g.title, g.ingredientIds.mapNotNull { id -> names[id]?.let { QuickPickItem(id, it) } })
            }
            _state.update { it.copy(groups = groups, present = QuickPick.present(inventory)) }
        }
    }

    fun toggle(id: String) = _state.update { s ->
        if (id in s.present) s else s.copy(picked = if (id in s.picked) s.picked - id else s.picked + id)
    }

    fun save() {
        val ids = _state.value.picked
        if (ids.isEmpty() || _state.value.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val n = QuickPick.addAll(ids, manager, catalog, inventory)
            _state.update { it.copy(saving = false, savedCount = n) }
        }
    }
}

/**
 * «انتخاب سریع»: tick what is at home, all at once, without amounts or dates.
 * The single biggest complaint about inventory apps is how tedious entry is.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickPickScreen(
    onDone: (Int) -> Unit,
    onBack: () -> Unit,
    onAddSingle: () -> Unit = {},
    vm: QuickPickViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.savedCount) { s.savedCount?.let(onDone) }
    var confirmLeave by remember { mutableStateOf(false) }
    // Picks are never dropped silently.
    val back = { if (s.picked.isNotEmpty()) confirmLeave = true else onBack() }
    BackHandler(enabled = s.picked.isNotEmpty()) { confirmLeave = true }

    Column(Modifier.fillMaxSize()) {
        TopBar("انتخاب سریع", onBack = back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Hint("هرچه در خانه دارید تیک بزنید؛ مقدار و تاریخ را بعداً هم می‌شود اضافه کرد.")
            Hint("نمک، فلفل، زردچوبه، روغن و آب را لازم نیست تیک بزنید.")
            for (g in s.groups) {
                Text(
                    g.title,
                    Modifier.padding(top = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (item in g.items) {
                        val have = item.id in s.present
                        val on = have || item.id in s.picked
                        FilterChip(
                            selected = on,
                            onClick = { vm.toggle(item.id) },
                            // A tick as well as the colour, so the choice is not carried by colour alone.
                            label = { Text(if (have) "✓ ${item.name} (ثبت شده)" else if (on) "✓ ${item.name}" else item.name) },
                            // Already owned: shown ticked in full contrast (not the grey disabled style), not toggleable.
                            modifier = if (have) Modifier.clearAndSetSemantics { contentDescription = "${item.name}، از قبل در موجودی" }
                            else Modifier.semantics { stateDescription = if (on) "انتخاب شده" else "انتخاب نشده" },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Palette.GreenSoft,
                                selectedLabelColor = Palette.Green,
                            ),
                        )
                    }
                }
            }
            TextAction("ماده‌ای که می‌خواهید نیست؟ افزودن تکی", onAddSingle)
            Text(" ", Modifier.padding(bottom = 8.dp))
        }
        BottomActions {
            val n = s.picked.size
            PrimaryButton(
                if (n == 0) "موادی را که دارید تیک بزنید" else "افزودن ${PersianDigits.toPersian(n)} ماده به موجودی",
                vm::save,
                Modifier.weight(1f),
                enabled = n > 0 && !s.saving,
            )
        }
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            text = { Text("انتخاب‌ها ثبت نشده‌اند. بدون ثبت برگردیم؟") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; vm.save() }) { Text("ثبت کن") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false; onBack() }) { Text("برگرد") } },
        )
    }
}
