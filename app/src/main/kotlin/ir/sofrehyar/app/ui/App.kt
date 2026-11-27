package ir.sofrehyar.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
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

sealed interface Route {
    data class TabRoot(val tab: Tab) : Route
    /** [visit] gives each visit its own ViewModel, so a finished form never reopens half-filled. */
    data class AddItem(val visit: Long = System.nanoTime()) : Route
    data class ItemDetail(val id: Long) : Route
    data object Expiring : Route
    data class Review(val visit: Long = System.nanoTime()) : Route
}

/**
 * A plain back stack: the app has a handful of screens and no deep links, so a navigation
 * library would add size and risk without benefit yet. Back from a non-home tab goes home.
 */
@Composable
fun App() {
    val appVm: AppViewModel = hiltViewModel()
    val stack = remember { mutableStateListOf<Route>(Route.TabRoot(Tab.HOME)) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun push(r: Route) { stack.add(r) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun openTab(t: Tab) { stack.clear(); stack.add(Route.TabRoot(Tab.HOME)); if (t != Tab.HOME) stack.add(Route.TabRoot(t)) }

    LaunchedEffect(Unit) {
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

    BackHandler(enabled = stack.size > 1) { pop() }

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
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (top) {
                is Route.TabRoot -> when (top.tab) {
                    Tab.INVENTORY -> InventoryScreen(
                        onAdd = { push(Route.AddItem()) },
                        onOpenItem = { push(Route.ItemDetail(it)) },
                        onOpenExpiring = { push(Route.Expiring) },
                        onOpenReview = { push(Route.Review()) },
                        onRemove = appVm::remove,
                    )
                    Tab.HOME -> ComingNext(
                        "خانه",
                        "پیشنهاد غذا با موتور و بانک رسپی در مرحله بعد ساخته می‌شود. فعلاً موجودی‌تان را ثبت کنید.",
                        "رفتن به موجودی",
                    ) { openTab(Tab.INVENTORY) }
                    Tab.RECIPES -> ComingNext("رسپی‌ها", "بانک رسپی در مرحله بعد اضافه می‌شود.")
                    Tab.FAVORITES -> ComingNext("علاقه‌مندی‌ها", "بعد از اضافه شدن رسپی‌ها، غذاهای موردعلاقه‌تان اینجا می‌آیند.")
                }
                is Route.AddItem -> AddItemScreen(onDone = ::pop, vm = hiltViewModel(key = "add-${top.visit}"))
                is Route.ItemDetail -> ItemDetailScreen(top.id, onBack = ::pop, onRemove = appVm::remove)
                Route.Expiring -> ExpiringScreen(
                    onBack = ::pop,
                    onOpenItem = { push(Route.ItemDetail(it)) },
                    onRemove = appVm::remove,
                    onRemoveAllExpired = appVm::removeAllExpired,
                )
                is Route.Review -> ReviewScreen(onBack = ::pop, vm = hiltViewModel(key = "review-${top.visit}"))
            }
        }
    }
}

/** Honest placeholder for tabs built in later phases of this test build. */
@Composable
private fun ComingNext(title: String, body: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    androidx.compose.foundation.layout.Column {
        TopBar(title, onBack = null)
        EmptyState(title = "به‌زودی", body = body, action = actionLabel?.let { { PrimaryButton(it, onAction) } })
    }
}
