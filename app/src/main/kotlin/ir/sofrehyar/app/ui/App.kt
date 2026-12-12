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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import ir.sofrehyar.app.feature.inventory.QuickPickScreen
import ir.sofrehyar.app.feature.recipes.AtHandScreen
import ir.sofrehyar.app.feature.settings.SettingsScreen
import ir.sofrehyar.app.feature.inventory.AppViewModel
import ir.sofrehyar.app.feature.inventory.ExpiringScreen
import ir.sofrehyar.app.feature.inventory.InventoryEvent
import ir.sofrehyar.app.feature.inventory.InventoryScreen
import ir.sofrehyar.app.feature.inventory.ItemDetailScreen
import ir.sofrehyar.app.feature.inventory.ReviewScreen
import ir.sofrehyar.app.feature.recipes.FavoritesScreen
import ir.sofrehyar.app.feature.recipes.HomeScreen
import ir.sofrehyar.app.feature.recipes.RecipeDetailScreen
import ir.sofrehyar.app.feature.recipes.RecipesScreen
import androidx.compose.ui.platform.LocalContext
import ir.sofrehyar.app.ui.components.EmptyState
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.feature.sports.SportsPreferences
import ir.sofrehyar.app.feature.sports.SportsScreen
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
    data object QuickPick : Route
    data object AtHand : Route
    data object Sports : Route
    data object Sharing : Route
    data object Settings : Route
    data class ItemDetail(val id: Long) : Route
    data object Expiring : Route
    data object Review : Route
    data class RecipeDetail(val id: String, val picked: Set<String>? = null, val sports: Boolean = false, val share: Boolean = false) : Route

    /** Compact string form so the back stack survives rotation and process death. */
    fun encode(): String = when (this) {
        is TabRoot -> "tab:${tab.name}"
        AddItem -> "add"
        QuickPick -> "quick"
        AtHand -> "athand"
        Sports -> "sports"
        Sharing -> "sharing"
        Settings -> "settings"
        is ItemDetail -> "item:$id"
        Expiring -> "expiring"
        Review -> "review"
        is RecipeDetail -> if (share) "recipe-share:$id" else if (sports) "recipe-sports:$id" else picked?.let { "recipe-at-hand:$id:${it.sorted().joinToString(",")}" } ?: "recipe:$id"
    }

    companion object {
        fun decode(s: String): Route? = when {
            s.startsWith("tab:") -> Tab.entries.firstOrNull { it.name == s.removePrefix("tab:") }?.let(::TabRoot)
            s == "add" -> AddItem
            s == "quick" -> QuickPick
            s == "athand" -> AtHand
            s == "sports" -> Sports
            s == "sharing" -> Sharing
            s.startsWith("recipe-share:") -> RecipeDetail(s.removePrefix("recipe-share:"), share = true)
            s == "settings" -> Settings
            s.startsWith("recipe-sports:") -> RecipeDetail(s.removePrefix("recipe-sports:"), sports = true)
            s.startsWith("item:") -> s.removePrefix("item:").toLongOrNull()?.let(::ItemDetail)
            s == "expiring" -> Expiring
            s == "review" -> Review
            s.startsWith("recipe-at-hand:") -> {
                val parts = s.removePrefix("recipe-at-hand:").split(':', limit = 2)
                if (parts.size == 2) RecipeDetail(parts[0], parts[1].split(',').filter(String::isNotEmpty).toSet()) else null
            }
            s.startsWith("recipe:") -> RecipeDetail(s.removePrefix("recipe:"))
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
    val context = LocalContext.current
    val sportsPreferences = remember(context) { SportsPreferences(context) }
    val guides = remember(context) { context.getSharedPreferences("feature_guides", 0) }
    val updatedInstall = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).let { it.lastUpdateTime > it.firstInstallTime }
    }
    var showWelcome by rememberSaveable { mutableStateOf(!updatedInstall && !guides.getBoolean("welcome", false)) }
    var cookedRecipeId by rememberSaveable { mutableStateOf<String?>(null) }

    if (showWelcome) WelcomeGuide {
        guides.edit().putBoolean("welcome", true).apply()
        showWelcome = false
    }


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
                if (e is InventoryEvent.Cooked) cookedRecipeId = e.recipeId
                val message = when (e) {
                    is InventoryEvent.Removed -> "${e.name} از موجودی حذف شد"
                    is InventoryEvent.RemovedMany -> "${Format.count(e.count)} قلم حذف شد"
                    is InventoryEvent.Cooked ->
                        if (e.changed == 0) "پخت ${e.recipeName} ثبت شد"
                        else "نوش جان! ${Format.count(e.changed)} قلم از موجودی به‌روز شد"
                }
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(message, actionLabel = "بازگردانی", duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) {
                        if (e is InventoryEvent.Cooked && cookedRecipeId == e.recipeId) cookedRecipeId = null
                        appVm.undo(e)
                    }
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
                                onQuickPick = { push(Route.QuickPick) },
                                onOpenItem = { push(Route.ItemDetail(it)) },
                                onOpenExpiring = { push(Route.Expiring) },
                                onOpenReview = { push(Route.Review) },
                                onRemove = appVm::remove,
                            )
                            Tab.HOME -> {
                                val error by appVm.contentError.collectAsStateWithLifecycle()
                                HomeScreen(
                                    onOpenRecipe = { push(Route.RecipeDetail(it)) },
                                    onOpenInventory = { openTab(Tab.INVENTORY) },
                                    onOpenExpiring = { push(Route.Expiring) },
                                    onAddItem = { push(Route.AddItem) },
                                    onQuickPick = { push(Route.QuickPick) },
                                    onAtHand = { push(Route.AtHand) },
                                    onOpenSharing = { push(Route.Sharing) },
                                    whatsNew = if (updatedInstall) ({ FirstUseGuide("whats_new_11_ui", "تازه‌های نسخهٔ ۱٫۱", "کاسهٔ همسایه در خانه و ورزش و تغذیه در تنظیمات است. غذاهای مناسبتی را در فهرست دستورها پیدا کنید.") }) else null,
                                    onOpenSettings = { push(Route.Settings) },
                                    contentError = error?.let { "فهرست مواد بارگذاری نشد. لطفاً این متن را برای ما بفرستید: $it" },
                                )
                            }
                            Tab.RECIPES -> RecipesScreen(onOpenRecipe = { push(Route.RecipeDetail(it)) })
                            Tab.FAVORITES -> FavoritesScreen(
                                onOpenRecipe = { push(Route.RecipeDetail(it)) },
                                onBrowse = { openTab(Tab.RECIPES) },
                            )
                        }
                    }
                    entry<Route.AddItem> {
                        AddItemScreen(onDone = { pop() }, onQuickPick = { pop(); push(Route.QuickPick) })
                    }
                    entry<Route.Sports> {
                        SportsScreen(sportsPreferences, onBack = { pop() }, onOpenRecipe = { id ->
                            push(Route.RecipeDetail(id, sports = true))
                        })
                    }
                    entry<Route.Sharing> {
                        RecipesScreen(onOpenRecipe = { push(Route.RecipeDetail(it, share = true)) }, onBack = { pop() })
                    }
                    entry<Route.Settings> {
                        SettingsScreen(
                            onBack = { pop() },
                            onOpenGuide = { showWelcome = true },
                            onOpenSports = { push(Route.Sports) },
                        )
                    }
                    entry<Route.AtHand> {
                        AtHandScreen(onBack = { pop() }, onOpenRecipe = { id, picked -> push(Route.RecipeDetail(id, picked)) })
                    }
                    entry<Route.QuickPick> {
                        QuickPickScreen(
                            onBack = { pop() },
                            onAddSingle = { pop(); push(Route.AddItem) },
                            onDone = { n ->
                                pop()
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    snackbar.showSnackbar(
                                        if (n == 0) "چیز تازه‌ای اضافه نشد" else "${Format.count(n)} ماده به موجودی اضافه شد",
                                    )
                                }
                            },
                        )
                    }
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
                    entry<Route.RecipeDetail> { key ->
                        RecipeDetailScreen(
                            key.id,
                            picked = key.picked,
                            sportsNutrition = key.sports,
                            openSharing = key.share,
                            justCooked = cookedRecipeId == key.id,
                            onBack = { pop() },
                            onCook = appVm::cook,
                            onReport = { name -> reportRecipe(context, name) },
                        )
                    }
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

/** «این رسپی ایراد دارد» opens the user's email app with the recipe name filled in. */
private fun reportRecipe(context: android.content.Context, recipeName: String) {
    val uri = android.net.Uri.parse(
        "mailto:sofrehyar.app@gmail.com?subject=" + android.net.Uri.encode("ایراد رسپی: $recipeName"),
    )
    val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO, uri)
    try {
        context.startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "برنامه ایمیل پیدا نشد. نشانی: sofrehyar.app@gmail.com", android.widget.Toast.LENGTH_LONG).show()
    }
}
