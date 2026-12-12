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
import ir.sofrehyar.domain.inventory.ExpiryState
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
import ir.sofrehyar.domain.model.IngredientCategory
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.repository.CatalogRepository
import ir.sofrehyar.domain.repository.Clock
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One-shot messages for the snackbar. */
sealed interface InventoryEvent {
    data class Removed(val name: String, val snapshot: InventoryItem) : InventoryEvent
    data class RemovedMany(val count: Int, val snapshots: List<InventoryItem>) : InventoryEvent
    data class Cooked(val recipeId: String, val recipeName: String, val changed: Int, val result: ir.sofrehyar.domain.recommend.CookResult) : InventoryEvent
}

/** Counts shown on the storage filter chips and the review card. */
data class InventorySummary(
    val total: Int,
    val byStorage: Map<StorageType, Int>,
    val needsReview: Int,
)

@HiltViewModel
class InventoryViewModel @Inject constructor(
    overview: InventoryOverview,
    private val manager: InventoryManager,
) : ViewModel() {

    private val filter = MutableStateFlow(InventoryFilter())
    val currentFilter: StateFlow<InventoryFilter> = filter.asStateFlow()

    /** One database read feeds the list, the counts and the expiring groups. */
    private val all = overview.observeRows(flowOf(InventoryFilter()))
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** null until the first load, so the screen can tell «loading» from «empty». */
    val rows: StateFlow<List<InventoryRow>?> =
        combine(all, filter) { rows, f -> InventoryOverview.filterRows(rows, f) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Every row, unfiltered (the expiring screen must not inherit the list's search). */
    val allRows: StateFlow<List<InventoryRow>?> =
        all.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val summary: StateFlow<InventorySummary?> =
        all
            .map { all ->
                InventorySummary(
                    total = all.size,
                    byStorage = StorageType.entries.associateWith { s -> all.count { it.item.storage == s } },
                    needsReview = all.count { it.isStale && it.expiry != ExpiryState.EXPIRED },
                )
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val expiring: StateFlow<ExpiringGroups?> =
        all.map { InventoryOverview.groupExpiring(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setQuery(query: String) = filter.update { it.copy(query = query) }
    fun setStorage(storage: StorageType?) = filter.update { it.copy(storage = storage) }
    fun setExpiringOnly(on: Boolean) = filter.update { it.copy(expiringOnly = on) }
}

/**
 * Lives as long as the activity, so a removal started on a screen that then closes still
 * completes, and «بازگردانی» on the snackbar still works.
 */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val manager: InventoryManager,
    gate: ir.sofrehyar.core.data.content.ContentGate,
    private val cooking: ir.sofrehyar.domain.recommend.CookingService,
) : ViewModel() {
    private val _events = Channel<InventoryEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val _contentError = MutableStateFlow<String?>(null)
    /** Shown on the home screen if installing the ingredient list failed, so it never fails silently. */
    val contentError: StateFlow<String?> = _contentError.asStateFlow()

    init {
        viewModelScope.launch {
            gate.await()
            _contentError.value = gate.lastError?.let { "${it::class.simpleName}: ${it.message}" }
        }
    }

    /** «تمام شد»، «دورش انداختم»، «اشتباه ثبت شده بود». */
    fun remove(row: InventoryRow) = viewModelScope.launch {
        manager.remove(row.item.id)?.let { _events.send(InventoryEvent.Removed(row.name, it)) }
    }

    /** Only after the screen's confirmation dialog. */
    fun removeAllExpired() = viewModelScope.launch {
        val removed = manager.removeExpired()
        if (removed.isNotEmpty()) _events.send(InventoryEvent.RemovedMany(removed.size, removed))
    }

    /** «پختم»: applies the confirmed plan; lives here so undo works after leaving the recipe. */
    fun cook(
        plan: ir.sofrehyar.domain.recommend.CookingPlan,
        finishedAsked: Set<Long>,
        onRecorded: () -> Unit,
    ) = viewModelScope.launch {
        val r = cooking.cook(plan, finishedAsked)
        onRecorded()
        _events.send(InventoryEvent.Cooked(plan.recipeId, plan.recipeName, r.before.size, r))
    }

    fun undo(event: InventoryEvent) = viewModelScope.launch {
        when (event) {
            is InventoryEvent.Removed -> manager.undoRemove(event.snapshot)
            is InventoryEvent.RemovedMany -> event.snapshots.forEach { manager.undoRemove(it) }
            is InventoryEvent.Cooked -> cooking.undo(event.result)
        }
    }
}

/** State of «افزودن ماده». Amount is kept as typed text so Persian digits survive editing. */
data class AddItemState(
    val query: String = "",
    val hits: List<IngredientHit> = emptyList(),
    val selected: IngredientHit? = null,
    val categories: List<IngredientCategory> = emptyList(),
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
    /** Set after a save; the screen closes or, for «ذخیره و بعدی», shows a confirmation. */
    val savedName: String? = null,
    val savedCount: Int = 0,
    val closeAfterSave: Boolean = false,
    /** Remembers «ذخیره و بعدی» while the «already expired» question is open. */
    val pendingAndNext: Boolean = false,
) {
    val isNewCustom: Boolean get() = selected == null && query.isNotBlank()
    val needsExpiredConfirmation: Boolean
        get() = problems.isNotEmpty() && problems.all { !it.blocking }
}

@HiltViewModel
class AddItemViewModel @Inject constructor(
    private val search: IngredientSearch,
    private val manager: InventoryManager,
    private val catalog: CatalogRepository,
    val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(AddItemState())
    val state: StateFlow<AddItemState> = _state.asStateFlow()

    init {
        viewModelScope.launch { _state.update { it.copy(categories = catalog.categories()) } }
    }

    private var searchJob: Job? = null

    fun onQuery(text: String) {
        _state.update { it.copy(query = text, selected = null, problems = emptyList(), hits = if (text.isBlank()) emptyList() else it.hits) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val hits = search.search(text)
            _state.update { if (it.query == text && it.selected == null) it.copy(hits = hits) else it }
        }
    }

    fun select(hit: IngredientHit) = viewModelScope.launch {
        searchJob?.cancel()
        val defaultStorage = (hit.ref as? IngredientRef.Catalog)
            ?.let { catalog.ingredient(it.ingredientId)?.defaultStorage }
        _state.update {
            it.copy(
                selected = hit, query = hit.name, hits = emptyList(), unit = defaultUnit(hit.dimension),
                storage = defaultStorage ?: it.storage, problems = emptyList(),
            )
        }
    }

    private fun defaultUnit(d: Dimension) = when (d) {
        Dimension.MASS -> MeasureUnit.GRAM
        Dimension.VOLUME -> MeasureUnit.MILLILITER
        Dimension.COUNT -> MeasureUnit.PIECE
    }

    /** Units offered for the chosen ingredient's dimension. */
    fun unitsFor(state: AddItemState): List<MeasureUnit> =
        MeasureUnit.forDimension(state.selected?.dimension ?: state.newCustomDimension)

    fun onAmount(text: String) = _state.update { it.copy(amountText = text, amountUnreadable = false) }
    fun onUnit(unit: MeasureUnit) = _state.update { it.copy(unit = unit) }
    fun onStorage(storage: StorageType) = _state.update { it.copy(storage = storage) }
    fun onExpiry(epochDay: Long?) = _state.update { it.copy(expiryEpochDay = epochDay, problems = emptyList()) }
    fun onPurchase(epochDay: Long?) = _state.update { it.copy(purchaseEpochDay = epochDay) }
    fun onNote(text: String) = _state.update { it.copy(note = text) }
    fun onNewCustomCategory(categoryId: String) = _state.update { it.copy(newCustomCategoryId = categoryId) }
    fun onNewCustomDimension(dimension: Dimension) =
        _state.update { it.copy(newCustomDimension = dimension, unit = defaultUnit(dimension)) }

    /**
     * [confirmExpired] is true when resubmitting after the «already expired» question.
     * [andNext] keeps the screen open with a fresh form («ذخیره و بعدی»).
     */
    fun save(confirmExpired: Boolean = false, andNext: Boolean = _state.value.pendingAndNext) {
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
                is SaveResult.Saved -> _state.update {
                    val name = it.selected?.name ?: it.query.trim()
                    if (andNext) {
                        AddItemState(categories = it.categories, savedName = name, savedCount = it.savedCount + 1, storage = it.storage)
                    } else {
                        it.copy(saving = false, savedName = name, savedCount = it.savedCount + 1, closeAfterSave = true)
                    }
                }
                is SaveResult.Rejected -> _state.update { it.copy(saving = false, problems = r.problems, pendingAndNext = andNext) }
            }
        }
    }

    fun dismissExpiredQuestion() = _state.update { it.copy(problems = emptyList(), pendingAndNext = false) }

    fun clearSavedMessage() = _state.update { it.copy(savedName = null) }
}

data class ItemDetailState(
    val row: InventoryRow? = null,
    val missing: Boolean = false,
    val categoryName: String? = null,
    val problems: List<InventoryProblem> = emptyList(),
    /** Set when the storage place changed and the user must look at the expiry date again. */
    val pendingStorage: StorageType? = null,
    val removed: Boolean = false,
)

@HiltViewModel
class ItemDetailViewModel @Inject constructor(
    private val overview: InventoryOverview,
    private val manager: InventoryManager,
    private val catalog: CatalogRepository,
    val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(ItemDetailState())
    val state: StateFlow<ItemDetailState> = _state.asStateFlow()
    private var itemId: Long = -1

    fun load(id: Long) {
        if (id == itemId) return
        itemId = id
        viewModelScope.launch {
            overview.observeRows(flowOf(InventoryFilter())).collect { rows ->
                val row = rows.firstOrNull { it.item.id == id }
                val category = row?.let { catalog.category(it.categoryId)?.nameFa }
                _state.update { s ->
                    s.copy(row = row, missing = row == null && !s.removed, categoryName = category)
                }
            }
        }
    }

    private fun current(): InventoryRow? = _state.value.row

    private fun inputOf(row: InventoryRow) = ItemInput(
        quantity = row.item.quantity,
        storage = row.item.storage,
        purchaseEpochDay = row.item.purchaseEpochDay,
        openedEpochDay = row.item.openedEpochDay,
        expiryEpochDay = row.item.expiryEpochDay,
        note = row.item.note,
        imagePath = row.item.imagePath,
    )

    private fun handle(r: SaveResult) = _state.update {
        when (r) {
            is SaveResult.Saved -> it.copy(problems = emptyList(), pendingStorage = null)
            is SaveResult.Rejected -> it.copy(problems = r.problems)
        }
    }

    /** The amount dialog has already checked the text; null means «نامشخص». */
    fun setQuantity(q: Quantity?) = viewModelScope.launch {
        val row = current() ?: return@launch
        handle(manager.updateQuantity(row.item.id, q))
    }

    /** «هنوز همین‌قدر است»: confirms without changing anything. */
    fun confirm() = viewModelScope.launch {
        val row = current() ?: return@launch
        handle(manager.applyReview(row.item.id, ReviewAnswer.StillHave))
    }

    fun setExpiry(epochDay: Long?, confirmExpired: Boolean = false) = viewModelScope.launch {
        val row = current() ?: return@launch
        val storage = _state.value.pendingStorage ?: row.item.storage
        handle(
            manager.edit(
                row.item.id,
                inputOf(row).copy(
                    storage = storage, expiryEpochDay = epochDay,
                    confirmExpired = confirmExpired, expiryReviewedAfterStorageChange = true,
                ),
            ),
        )
    }

    fun setPurchase(epochDay: Long?) = viewModelScope.launch {
        val row = current() ?: return@launch
        handle(manager.edit(row.item.id, inputOf(row).copy(purchaseEpochDay = epochDay)))
    }

    fun setOpened(epochDay: Long?) = viewModelScope.launch {
        val row = current() ?: return@launch
        handle(manager.edit(row.item.id, inputOf(row).copy(openedEpochDay = epochDay)))
    }

    /** Moving between fridge, freezer and cupboard always asks for the date again. */
    fun requestMove(storage: StorageType) = _state.update { it.copy(pendingStorage = storage, problems = emptyList()) }

    fun cancelMove() = _state.update { it.copy(pendingStorage = null) }

    fun markRemoved() = _state.update { it.copy(removed = true) }
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val overview: InventoryOverview,
    private val manager: InventoryManager,
) : ViewModel() {

    private val _queue = MutableStateFlow<List<InventoryRow>?>(null)
    /** One item at a time, as in the design; null while loading, empty when done. */
    val queue: StateFlow<List<InventoryRow>?> = _queue.asStateFlow()

    private val _total = MutableStateFlow(0)
    val total: StateFlow<Int> = _total.asStateFlow()

    init {
        viewModelScope.launch {
            val q = overview.reviewQueue()
            _total.value = q.size
            _queue.value = q
        }
    }

    private val _problems = MutableStateFlow<List<InventoryProblem>>(emptyList())
    val problems: StateFlow<List<InventoryProblem>> = _problems.asStateFlow()

    private val inFlight = mutableSetOf<Long>()

    /** «تمام شد» is not handled here: the screen sends it through AppViewModel so it can be undone. */
    fun answer(row: InventoryRow, answer: ReviewAnswer) = viewModelScope.launch {
        if (!inFlight.add(row.item.id)) return@launch
        val r = try { manager.applyReview(row.item.id, answer) } finally { inFlight.remove(row.item.id) }
        when (r) {
            is SaveResult.Saved -> {
                _problems.value = emptyList()
                _queue.update { q -> q?.filterNot { it.item.id == row.item.id } }
            }
            is SaveResult.Rejected -> _problems.value = r.problems
        }
    }

    fun skip(row: InventoryRow) = _queue.update { q -> q?.filterNot { it.item.id == row.item.id } }
}
