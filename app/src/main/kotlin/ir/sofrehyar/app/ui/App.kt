package ir.sofrehyar.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import ir.sofrehyar.app.R
import ir.sofrehyar.app.feature.inventory.AddItemScreen
import ir.sofrehyar.app.feature.inventory.AppViewModel
import ir.sofrehyar.app.feature.inventory.ExpiringScreen
import ir.sofrehyar.app.feature.inventory.InventoryEvent
import ir.sofrehyar.app.feature.inventory.InventoryScreen
import ir.sofrehyar.app.feature.inventory.ItemDetailScreen
import ir.sofrehyar.app.feature.inventory.ReviewScreen
import ir.sofrehyar.app.ui.components.EmptyState
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.ui.theme.Palette
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: Int) {
    HOME("خانه", R.drawable.ic_home),
    INVENTORY("موجودی", R.drawable.ic_inventory),
    RECIPES("رسپی‌ها", R.drawable.ic_book),
    FAVORITES("علاقه‌مندی‌ها", R.drawable.ic_heart),
}

/** Back-stack keys. Each entry gets its own ViewModel store, cleared when it is popped. */
sealed interface Route {
    data class TabRoot(val tab: Tab) : Route
    data object AddItem : Route
    data class ItemDetail(val id: Long) : Route
    data object Expiring : Route
    data object Review : Route

    /** Compact string form so the back stack survives rotation and process death. */
    fun encode(): String = when (this) {
        is TabRoot -> "tab:${tab.name}"
        AddItem -> "add"
        is ItemDetail -> "item:$id"
        Expiring -> "expiring"
        Review -> "review"
    }

    companion object {
        fun decode(s: String): Route? = when {
            s.startsWith("tab:") -> Tab.entries.firstOrNull { it.name == s.removePrefix("tab:") }?.let(::TabRoot)
            s == "add" -> AddItem
            s.startsWith("item:") -> s.removePrefix("item:").toLongOrNull()?.let(::ItemDetail)
            s == "expiring" -> Expiring
            s == "review" -> Review
            else -> null
        }
    }
}

private val BackStackSaver = listSaver<SnapshotStateList<Route>, String>(
    save = { stack -> stack.map { it.encode() } },
    restore = { saved ->
        val routes = saved.mapNotNull(Route::decode).ifEmpty { listOf(Route.TabRoot(Tab.HOME)) }
        mutableStateListOf<Route>().apply { addAll(routes) }
    },
)

@Composable
fun App() {
    val appVm: AppViewModel = hiltViewModel()
    val stack = rememberSaveable(saver = BackStackSaver) { mutableStateListOf<Route>(Route.TabRoot(Tab.HOME)) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    fun push(r: Route) { stack.add(r) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun openTab(t: Tab) {
        stack.clear()
        stack.add(Route.TabRoot(Tab.HOME))
        if (t != Tab.HOME) stack.add(Route.TabRoot(t))
    }

    // Collected only while the app is visible, so an undo offer is never shown to nobody.
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            appVm.events.collect { e ->
                val message = when (e) {
                    is InventoryEvent.Removed -> "${e.name} از موجودی حذف شد"
                    is InventoryEvent.RemovedMany -> "${Format.count(e.count)} قلم حذف شد"
                }
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(message, actionLabel = "بازگردانی", duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) appVm.undo(e)
                }
            }
        }
    }

    val top = stack.last()
    val currentTab = (stack.lastOrNull { it is Route.TabRoot } as? Route.TabRoot)?.tab ?: Tab.HOME
    Scaffold(
        containerColor = Palette.Background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (top is Route.TabRoot) {
                NavigationBar(containerColor = Palette.Card) {
                    for (t in Tab.entries) {
                        NavigationBarItem(
                            selected = t == currentTab,
                            onClick = { openTab(t) },
                            icon = { Icon(painterResource(t.icon), contentDescription = null) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Palette.Green,
                                selectedTextColor = Palette.Green,
                                indicatorColor = Palette.GreenSoft,
                                unselectedIconColor = Palette.TextSecondary,
                                unselectedTextColor = Palette.TextSecondary,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            NavDisplay(
                backStack = stack,
                onBack = { pop() },
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = entryProvider {
                    entry<Route.TabRoot> { key ->
                        when (key.tab) {
                            Tab.INVENTORY -> InventoryScreen(
                                onAdd = { push(Route.AddItem) },
                                onOpenItem = { push(Route.ItemDetail(it)) },
                                onOpenExpiring = { push(Route.Expiring) },
                                onOpenReview = { push(Route.Review) },
                                onRemove = appVm::remove,
                            )
                            Tab.HOME -> {
                                val error by appVm.contentError.collectAsStateWithLifecycle()
                                ComingNext(
                                    "خانه",
                                    error?.let { "فهرست مواد بارگذاری نشد. لطفاً این متن را برای ما بفرستید:\n$it" }
                                        ?: "پیشنهاد غذا با موتور و بانک رسپی در مرحله بعد ساخته می‌شود. فعلاً موجودی‌تان را ثبت کنید.",
                                    "رفتن به موجودی",
                                ) { openTab(Tab.INVENTORY) }
                            }
                            Tab.RECIPES -> ComingNext("رسپی‌ها", "بانک رسپی در مرحله بعد اضافه می‌شود.")
                            Tab.FAVORITES -> ComingNext(
                                "علاقه‌مندی‌ها",
                                "بعد از اضافه شدن رسپی‌ها، غذاهای موردعلاقه‌تان اینجا می‌آیند.",
                            )
                        }
                    }
                    entry<Route.AddItem> { AddItemScreen(onDone = { pop() }) }
                    entry<Route.ItemDetail> { key -> ItemDetailScreen(key.id, onBack = { pop() }, onRemove = appVm::remove) }
                    entry<Route.Expiring> {
                        ExpiringScreen(
                            onBack = { pop() },
                            onOpenItem = { push(Route.ItemDetail(it)) },
                            onRemove = appVm::remove,
                            onRemoveAllExpired = appVm::removeAllExpired,
                        )
                    }
                    entry<Route.Review> { ReviewScreen(onBack = { pop() }, onRemove = appVm::remove) }
                },
            )
        }
    }
}

/** Honest placeholder for tabs built in later phases of this test build. */
@Composable
private fun ComingNext(title: String, body: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Column {
        TopBar(title, onBack = null)
        EmptyState(title = "به‌زودی", body = body, action = actionLabel?.let { { PrimaryButton(it, onAction) } })
    }
}
