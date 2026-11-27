package ir.sofrehyar.app.feature.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.inventory.AddTarget
import ir.sofrehyar.domain.inventory.ExpiringGroups
import ir.sofrehyar.domain.inventory.IngredientHit
import ir.sofrehyar.domain.inventory.IngredientSearch
import ir.sofrehyar.domain.inventory.InventoryFilter
import ir.sofrehyar.domain.inventory.InventoryManager
import ir.sofrehyar.domain.inventory.InventoryOverview
import ir.sofrehyar.domain.inventory.InventoryProblem
import ir.sofrehyar.domain.inventory.InventoryRow
import ir.sofrehyar.domain.inventory.ItemInput
import ir.sofrehyar.domain.inventory.ReviewAnswer
import ir.sofrehyar.domain.inventory.SaveResult
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One-shot messages for the snackbar. */
sealed interface InventoryEvent {
    data class Removed(val name: String, val snapshot: InventoryItem) : InventoryEvent
    data class RemovedMany(val count: Int, val snapshots: List<InventoryItem>) : InventoryEvent
}

@HiltViewModel
class InventoryViewModel @Inject constructor(
    overview: InventoryOverview,
    private val manager: InventoryManager,
) : ViewModel() {

    private val filter = MutableStateFlow(InventoryFilter())
    val currentFilter: StateFlow<InventoryFilter> = filter.asStateFlow()

    /** null until the first load, so the screen can tell «loading» from «empty». */
    val rows: StateFlow<List<InventoryRow>?> =
        overview.observeRows(filter).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val expiring: StateFlow<ExpiringGroups?> =
        overview.observeExpiring().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = Channel<InventoryEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun setQuery(query: String) = filter.update { it.copy(query = query) }
    fun setStorage(storage: StorageType?) = filter.update { it.copy(storage = storage) }
    fun setExpiringOnly(on: Boolean) = filter.update { it.copy(expiringOnly = on) }

    /** «تمام شد»، «دورش انداختم»، «اشتباه ثبت شده بود». */
    fun remove(row: InventoryRow) = viewModelScope.launch {
        manager.remove(row.item.id)?.let { _events.send(InventoryEvent.Removed(row.name, it)) }
    }

    /** Only after the screen's confirmation dialog. */
    fun removeAllExpired() = viewModelScope.launch {
        val removed = manager.removeExpired()
        if (removed.isNotEmpty()) _events.send(InventoryEvent.RemovedMany(removed.size, removed))
    }

    fun undo(event: InventoryEvent) = viewModelScope.launch {
        when (event) {
            is InventoryEvent.Removed -> manager.undoRemove(event.snapshot)
            is InventoryEvent.RemovedMany -> event.snapshots.forEach { manager.undoRemove(it) }
        }
    }
}

/** State of «افزودن ماده». Amount is kept as typed text so Persian digits survive editing. */
data class AddItemState(
    val query: String = "",
    val hits: List<IngredientHit> = emptyList(),
    val selected: IngredientHit? = null,
    val newCustomCategoryId: String? = null,
    val newCustomDimension: Dimension = Dimension.MASS,
    val amountText: String = "",
    val unit: MeasureUnit = MeasureUnit.GRAM,
    val storage: StorageType = StorageType.FRIDGE,
    val purchaseEpochDay: Long? = null,
    val expiryEpochDay: Long? = null,
    val note: String = "",
    val problems: List<InventoryProblem> = emptyList(),
    val amountUnreadable: Boolean = false,
    val saving: Boolean = false,
    val savedId: Long? = null,
)

@HiltViewModel
class AddItemViewModel @Inject constructor(
    private val search: IngredientSearch,
    private val manager: InventoryManager,
) : ViewModel() {

    private val _state = MutableStateFlow(AddItemState())
    val state: StateFlow<AddItemState> = _state.asStateFlow()

    fun onQuery(text: String) {
        _state.update { it.copy(query = text, selected = null) }
        viewModelScope.launch {
            val hits = search.search(text)
            _state.update { if (it.query == text) it.copy(hits = hits) else it }
        }
    }

    fun select(hit: IngredientHit) = _state.update {
        it.copy(selected = hit, query = hit.name, hits = emptyList(), unit = defaultUnit(hit.dimension))
    }

    private fun defaultUnit(d: Dimension) = when (d) {
        Dimension.MASS -> MeasureUnit.GRAM
        Dimension.VOLUME -> MeasureUnit.MILLILITER
        Dimension.COUNT -> MeasureUnit.PIECE
    }

    fun onAmount(text: String) = _state.update { it.copy(amountText = text, amountUnreadable = false) }
    fun onUnit(unit: MeasureUnit) = _state.update { it.copy(unit = unit) }
    fun onStorage(storage: StorageType) = _state.update { it.copy(storage = storage) }
    fun onExpiry(epochDay: Long?) = _state.update { it.copy(expiryEpochDay = epochDay) }
    fun onPurchase(epochDay: Long?) = _state.update { it.copy(purchaseEpochDay = epochDay) }
    fun onNote(text: String) = _state.update { it.copy(note = text) }
    fun onNewCustom(categoryId: String, dimension: Dimension) =
        _state.update { it.copy(newCustomCategoryId = categoryId, newCustomDimension = dimension, unit = defaultUnit(dimension)) }

    /** [confirmExpired] is true when resubmitting after the «already expired» question. */
    fun save(confirmExpired: Boolean = false) {
        val s = _state.value
        if (s.saving) return
        val quantity: Quantity? = when {
            s.amountText.isBlank() -> null
            else -> PersianDigits.parseAmount(s.amountText)?.let { Quantity(it, s.unit) }
                ?: run { _state.update { it.copy(amountUnreadable = true) }; return }
        }
        val target: AddTarget = when (val ref = s.selected?.ref) {
            is IngredientRef.Catalog -> AddTarget.Catalog(ref.ingredientId)
            is IngredientRef.Custom -> AddTarget.ExistingCustom(ref.customId)
            null -> AddTarget.NewCustom(s.query, s.newCustomCategoryId ?: "", s.newCustomDimension)
        }
        val input = ItemInput(
            quantity = quantity,
            storage = s.storage,
            purchaseEpochDay = s.purchaseEpochDay,
            expiryEpochDay = s.expiryEpochDay,
            note = s.note.takeIf { it.isNotBlank() },
            confirmExpired = confirmExpired,
        )
        _state.update { it.copy(saving = true, problems = emptyList()) }
        viewModelScope.launch {
            when (val r = manager.add(target, input)) {
                is SaveResult.Saved -> _state.update { it.copy(saving = false, savedId = r.id) }
                is SaveResult.Rejected -> _state.update { it.copy(saving = false, problems = r.problems) }
            }
        }
    }
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val overview: InventoryOverview,
    private val manager: InventoryManager,
) : ViewModel() {

    private val _queue = MutableStateFlow<List<InventoryRow>?>(null)
    /** One item at a time, as in the design; null while loading, empty when done. */
    val queue: StateFlow<List<InventoryRow>?> = _queue.asStateFlow()

    init { reload() }

    private fun reload() = viewModelScope.launch { _queue.value = overview.reviewQueue() }

    private val _problems = MutableStateFlow<List<InventoryProblem>>(emptyList())
    val problems: StateFlow<List<InventoryProblem>> = _problems.asStateFlow()

    fun answer(row: InventoryRow, answer: ReviewAnswer) = viewModelScope.launch {
        when (val r = manager.applyReview(row.item.id, answer)) {
            is SaveResult.Saved -> {
                _problems.value = emptyList()
                _queue.update { q -> q?.filterNot { it.item.id == row.item.id } }
            }
            is SaveResult.Rejected -> _problems.value = r.problems
        }
    }

    fun skip(row: InventoryRow) = _queue.update { q -> q?.filterNot { it.item.id == row.item.id } }
}
