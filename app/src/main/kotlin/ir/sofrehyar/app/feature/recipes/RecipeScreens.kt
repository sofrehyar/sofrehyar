package ir.sofrehyar.app.feature.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.material3.OutlinedButton
import ir.sofrehyar.domain.recommend.Exclusion
import ir.sofrehyar.domain.recommend.RecommendationEngine
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.sofrehyar.app.R
import ir.sofrehyar.app.ui.FirstUseGuide
import ir.sofrehyar.app.feature.sports.SportsNutritionPanel
import ir.sofrehyar.app.feature.inventory.SectionHeader
import ir.sofrehyar.app.feature.inventory.fieldColors
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.components.BottomActions
import ir.sofrehyar.app.ui.components.ChoiceChips
import ir.sofrehyar.app.ui.components.EmptyState
import ir.sofrehyar.app.ui.components.Hint
import ir.sofrehyar.app.ui.components.ListLine
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.SecondaryButton
import ir.sofrehyar.app.ui.components.TextAction
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.ui.components.TouchTarget
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.content.RecipeRules
import ir.sofrehyar.domain.model.ReviewLevel
import ir.sofrehyar.domain.recommend.CookingPlan
import ir.sofrehyar.domain.recommend.LineResult
import ir.sofrehyar.domain.recommend.LineStatus
import ir.sofrehyar.domain.recommend.RecipeStatus
import ir.sofrehyar.domain.repository.CookingPreferences

// ------------------------------------------------------------------- Home

@Composable
fun HomeScreen(
    onOpenRecipe: (String) -> Unit,
    onOpenInventory: () -> Unit,
    onOpenExpiring: () -> Unit,
    onAddItem: () -> Unit,
    contentError: String?,
    onQuickPick: () -> Unit = onAddItem,
    onAtHand: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    vm: SuggestionsViewModel = hiltViewModel(),
    whatsNew: (@Composable () -> Unit)? = null,
    onOpenSharing: (() -> Unit)? = null,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var pickServings by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("سفره‌یار", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                Text("امروز با موجودی خانه چی بپزیم؟", style = MaterialTheme.typography.bodyMedium, color = Palette.TextSecondary)
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(TouchTarget)) {
                Icon(painterResource(R.drawable.ic_settings), contentDescription = "تنظیمات، پشتیبان‌گیری و درباره", tint = Palette.TextSecondary)
            }
        }
        val s = state
        if (s == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        if (!s.inventoryIsEmpty) Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // A time limit is a filter that changes the list, so it shows as selected while active.
            ChoiceChips(
                listOf(0 to "${PersianDigits.toPersian(s.preferences.servings)} نفر ▾", 1 to timeLabel(s.preferences.maxMinutes) + " ▾"),
                selected = if (s.preferences.maxMinutes != null) 1 else null,
                onSelect = { if (it == 0) pickServings = true else pickTime = true },
                filled = true,
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (contentError != null) {
                item { AppCard(background = Palette.RedBg, border = Palette.RedBorder) { Text(contentError, color = Palette.RedText) } }
            }
            if (whatsNew != null) item(key = "whats-new") { whatsNew() }
            if (s.inventoryIsEmpty) {
                onOpenSharing?.let { action -> item(key = "sharing") { SharingHomeCard(action) } }
            }
            if (s.inventoryIsEmpty) {
                item {
                    EmptyState(
                        "اول موجودی را ثبت کنید",
                        "چند ماده‌ای که در خانه دارید را تیک بزنید تا ببینیم چه می‌شود پخت. مقدار و تاریخ لازم نیست.",
                        action = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PrimaryButton("انتخاب سریع مواد", onQuickPick, Modifier.fillMaxWidth())
                                SecondaryButton("افزودن تکی با مقدار و تاریخ", onAddItem, Modifier.fillMaxWidth())
                                TextAction("یا بدون ثبت: با دم‌دستی‌ها بپز", onAtHand, Modifier.fillMaxWidth())
                            }
                        },
                    )
                }
                return@LazyColumn
            }
            item(key = "at-hand") {
                AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft, onClick = onAtHand) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("با دم‌دستی‌ها بپز", style = MaterialTheme.typography.titleSmall, color = Palette.Green)
                            Text("چند ماده را تیک بزنید، بدون ثبت در موجودی", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
                        }
                        Text("←", style = MaterialTheme.typography.titleMedium, color = Palette.Green)
                    }
                }
            }
            onOpenSharing?.let { action -> item(key = "sharing") { SharingHomeCard(action) } }
            val expiringDishes = s.recommendations.main.filter { it.usesExpiring.isNotEmpty() }
            if (expiringDishes.isNotEmpty()) {
                val names = expiringDishes.flatMap { it.usesExpiring }.distinct()
                val dishes = expiringDishes.map { it.recipe.nameFa }
                item {
                    AppCard(background = Palette.AmberBg, border = Palette.AmberBg, onClick = onOpenExpiring) {
                        Text(
                            "${RecommendationEngine.persianList(names.take(3))} را زودتر استفاده کنید",
                            style = MaterialTheme.typography.titleSmall, color = Palette.AmberText,
                        )
                        Text(
                            if (dishes.size <= 2) "${RecommendationEngine.persianList(dishes)} با این‌ها درست می‌شود"
                            else "${RecommendationEngine.persianList(dishes.take(2))} و ${PersianDigits.toPersian(dishes.size - 2)} غذای دیگر با این‌ها درست می‌شود",
                            style = MaterialTheme.typography.bodySmall, color = Palette.AmberText,
                        )
                    }
                }
            }
            val groups = s.recommendations.main.groupBy { it.status }
            for (status in listOf(RecipeStatus.READY, RecipeStatus.PROBABLY, RecipeStatus.PARTIAL)) {
                val list = groups[status].orEmpty()
                if (list.isEmpty()) continue
                item(key = "h-$status") { SectionHeader(status.faLabel, RecipeText.statusHelper(status)) }
                items(list, key = { it.recipe.id }) { sug -> RecipeCard(sug, { onOpenRecipe(sug.recipe.id) }, showStatus = false) }
            }
            if (s.recommendations.main.isEmpty()) {
                item {
                    EmptyState(
                        "فعلاً غذایی جور نشد",
                        "با موادی که ثبت کرده‌اید هنوز غذای کاملی پیدا نکردیم. چند ماده دیگر ثبت کنید یا در «رسپی‌ها» ببینید چه کم دارید.",
                        action = { PrimaryButton("رفتن به موجودی", onOpenInventory) },
                    )
                }
            }
            if (s.recommendations.excluded.isNotEmpty()) {
                item { SectionHeader("اگر وقت بیشتری دارید", "با زمانی که انتخاب کرده‌اید جور نیستند، ولی شاید بخواهید ببینید") }
                items(s.recommendations.excluded, key = { "x-" + it.recipe.id }) { sug -> RecipeCard(sug, { onOpenRecipe(sug.recipe.id) }) }
            }
        }
    }

    if (pickServings) {
        val current = state?.preferences?.servings ?: 4
        AlertDialog(
            onDismissRequest = { pickServings = false },
            title = { Text("برای چند نفر؟") },
            text = { ChoiceChips((1..8).map { it to PersianDigits.toPersian(it) }, current, { vm.setServings(it); pickServings = false }) },
            confirmButton = { TextButton(onClick = { pickServings = false }) { Text("بستن") } },
        )
    }
    if (pickTime) {
        val current = state?.preferences?.maxMinutes
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("چقدر وقت دارید؟") },
            text = {
                Column {
                    ChoiceChips(
                        CookingPreferences.TIME_CHOICES.map { (it ?: 0) to timeLabel(it) },
                        current ?: 0,
                        { vm.setMaxMinutes(it.takeIf { m -> m > 0 }); pickTime = false },
                    )
                    Hint("غذاهای خیلی طولانی‌تر از این زمان جدا نشان داده می‌شوند.")
                }
            },
            confirmButton = { TextButton(onClick = { pickTime = false }) { Text("بستن") } },
        )
    }
}

@Composable
private fun SharingHomeCard(onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_cooking_pot), contentDescription = null, tint = Palette.Green)
            Column(Modifier.weight(1f)) {
                Text("کاسهٔ همسایه", style = MaterialTheme.typography.titleMedium, color = Palette.Green)
                Text("با عکس غذایتان کارت دستور بسازید", style = MaterialTheme.typography.bodySmall)
            }
            Text("←", color = Palette.Green)
        }
    }
}

private fun timeLabel(m: Int?) = if (m == null) "زمان: فرقی نمی‌کند" else "تا ${PersianDigits.toPersian(m)} دقیقه"

// ------------------------------------------------------------------- Recipe list

@Composable
fun RecipesScreen(onOpenRecipe: (String) -> Unit, vm: SuggestionsViewModel = hiltViewModel(), onBack: (() -> Unit)? = null) {
    val results by vm.searchResults.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val tag by vm.tag.collectAsStateWithLifecycle()
    val dishType by vm.dishType.collectAsStateWithLifecycle()
    val occasion by vm.occasion.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopBar(if (onBack == null) "رسپی‌ها" else "انتخاب دستور برای کاسهٔ همسایه", onBack = onBack)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = vm::setQuery,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "جست‌وجوی غذا یا ماده" },
                placeholder = { Text("نام غذا یا ماده، مثلاً بادمجان") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors(),
            )
            ChoiceChips(
                listOf<Pair<String?, String>>(null to "همه", RecipeRules.TAG_QUICK to "سریع", RecipeRules.TAG_ECONOMICAL to "اقتصادی", RecipeRules.TAG_VEGETARIAN to "گیاهی"),
                tag, vm::setTag, filled = true,
            )
            if (tag == RecipeRules.TAG_ECONOMICAL) {
                Hint("دارای مادهٔ اصلی کم‌هزینه، بدون مادهٔ گرانِ الزامی")
            }
            OccasionFilter(occasion, vm::setOccasion)
            // Dish type: a second, scrollable row; tapping the chosen one again shows all.
            ChoiceChips(
                listOf<Pair<String?, String>>(null to "همه غذاها") + RecipeRules.DISH_TYPES.map { it to it },
                dishType, { vm.setDishType(if (it == dishType) null else it) },
            )
        }
        val list = results
        when {
            list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> EmptyState("چیزی پیدا نشد", "نام دیگری امتحان کنید یا فیلتر را بردارید.")
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                occasion?.let { selected ->
                    item(key = "occasion-header") {
                        FirstUseGuide("occasion", "غذاهای مناسبتی", "می‌توانید مناسبت و نوع غذا را هم‌زمان انتخاب کنید.")
                        OccasionHeader(selected, list.count { it.status == RecipeStatus.READY })
                    }
                }
                item {
                    Text(
                        if (query.isNotBlank()) "${PersianDigits.toPersian(list.size)} نتیجه برای «${query.trim()}»"
                        else "${PersianDigits.toPersian(list.size)} غذا",
                        style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
                    )
                }
                items(list, key = { it.recipe.id }) { s -> RecipeCard(s, { onOpenRecipe(s.recipe.id) }) }
            }
        }
    }
}

@Composable
private fun OccasionFilter(occasion: RecipeOccasion?, onSelect: (RecipeOccasion?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = occasion != null,
            onClick = { expanded = true },
            modifier = Modifier.heightIn(min = TouchTarget),
            label = { Text(occasion?.label ?: "مناسبتی‌ها") },
            leadingIcon = {
                Icon(
                    painterResource(R.drawable.ic_calendar),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = Palette.GreenSoft,
                selectedLabelColor = Palette.Green,
                selectedLeadingIconColor = Palette.Green,
            ),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val options = listOf<RecipeOccasion?>(null) + RecipeOccasion.entries
            options.forEach { option ->
                val selected = option == occasion
                val label = option?.label ?: "همهٔ مناسبت‌ها"
                DropdownMenuItem(
                    text = { Text(if (selected) "✓ $label" else label) },
                    modifier = Modifier.semantics {
                        stateDescription = if (selected) "انتخاب شده" else "انتخاب نشده"
                    },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun OccasionHeader(occasion: RecipeOccasion, cookableCount: Int) {
    AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    occasion.label, Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium, color = Palette.Green,
                )
                Text(
                    "${PersianDigits.toPersian(cookableCount)} غذا با موجودی خانه قابل تهیه است",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Green,
                )
            }
            Icon(
                painterResource(
                    if (occasion == RecipeOccasion.MUHARRAM) R.drawable.ic_cooking_pot else R.drawable.ic_calendar,
                ),
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = Palette.Green,
            )
        }
    }
}

// ------------------------------------------------------------------- Favourites

@Composable
fun FavoritesScreen(onOpenRecipe: (String) -> Unit, onBrowse: () -> Unit, vm: SuggestionsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val ids by vm.favoriteIds.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopBar("علاقه‌مندی‌ها", onBack = null)
        val s = state
        val favs = s?.let { st -> ids.mapNotNull { st.byId[it] } }.orEmpty()
        when {
            s == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            favs.isEmpty() -> EmptyState(
                "هنوز غذایی نشان نکرده‌اید",
                "در صفحه هر رسپی روی قلب بزنید تا اینجا بماند و راحت پیدایش کنید.",
                action = { SecondaryButton("دیدن رسپی‌ها", onBrowse) },
            )
            else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(favs, key = { it.recipe.id }) { sug -> RecipeCard(sug, { onOpenRecipe(sug.recipe.id) }) }
            }
        }
    }
}

// ------------------------------------------------------------------- Recipe detail

@Composable
fun RecipeDetailScreen(
    recipeId: String,
    onBack: () -> Unit,
    onCook: (CookingPlan, Set<Long>, () -> Unit) -> Unit,
    onReport: (String) -> Unit,
    vm: RecipeDetailViewModel = hiltViewModel(),
    picked: Set<String>? = null,
    openSharing: Boolean = false,
    justCooked: Boolean = false,
) {
    LaunchedEffect(recipeId, picked) { vm.load(recipeId, picked) }
    val s by vm.state.collectAsStateWithLifecycle()
    val recipe = s.recipe
    var sharingOpen by rememberSaveable { mutableStateOf(openSharing) }
    var nutritionOpen by rememberSaveable(recipeId) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar(recipe?.nameFa ?: "", onBack = onBack, actions = {
            if (recipe != null) {
                IconButton(
                    onClick = vm::toggleFavorite,
                    modifier = Modifier.size(TouchTarget).semantics { stateDescription = if (s.favorite) "نشان‌شده" else "نشان‌نشده" },
                ) {
                    Icon(
                        painterResource(R.drawable.ic_heart),
                        contentDescription = if (s.favorite) "برداشتن از علاقه‌مندی‌ها" else "افزودن به علاقه‌مندی‌ها",
                        tint = if (s.favorite) Palette.RedText else Palette.TextSecondary,
                    )
                }
            }
        })
        if (recipe == null) {
            if (s.missing) EmptyState("این رسپی پیدا نشد", "شاید در به‌روزرسانی برداشته شده باشد.", action = { SecondaryButton("بازگشت", onBack) })
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val sug = s.suggestion
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                sug?.let { RecipeStatusChip(it.status) }
            }
            Text(recipe.summary, style = MaterialTheme.typography.bodyMedium)
            sug?.let { RecipeSharing(it, open = sharingOpen, onOpenChange = { sharingOpen = it }) }
            Text(
                "ⓘ " + recipe.reviewLevel.faLabel,
                style = MaterialTheme.typography.bodySmall,
                color = if (recipe.reviewLevel == ReviewLevel.COOK_TESTED) Palette.Green else Palette.TextSecondary,
            )
            AppCard {
                // 2 × 2 so long times («۲ ساعت و ۳۰ دقیقه») never collide.
                Row(Modifier.fillMaxWidth()) {
                    Fact("کل زمان", RecipeText.minutes(recipe.totalMinutes), Modifier.weight(1f))
                    Fact("سختی", recipe.difficulty.faName, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Fact("آماده‌سازی", RecipeText.minutes(recipe.prepMinutes), Modifier.weight(1f))
                    Fact("پخت", RecipeText.minutes(recipe.cookMinutes + recipe.passiveMinutes), Modifier.weight(1f))
                }
                if (s.allergens.isNotEmpty()) {
                    HorizontalDivider(color = Palette.Divider, modifier = Modifier.padding(vertical = 10.dp))
                    Text(
                        "حساسیت‌زا: ${s.allergens.joinToString("، ")}",
                        style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
                    )
                }
            }
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تعداد نفرات", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    StepButton("−", "یک نفر کمتر", enabled = s.servings > 1) { vm.changeServings(-1) }
                    Text(
                        PersianDigits.toPersian(s.servings),
                        Modifier.padding(horizontal = 12.dp).semantics { stateDescription = "${PersianDigits.toPersian(s.servings)} نفر"; liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    StepButton("+", "یک نفر بیشتر", enabled = s.servings < 12) { vm.changeServings(1) }
                }
            }
            sug?.takeIf { it.reasons.isNotEmpty() || it.exclusion != null }?.let { sg ->
                val (bg, fg) = statusColors(sg.status)
                AppCard(background = bg, border = bg) {
                    Text("برای این غذا:", style = MaterialTheme.typography.titleSmall, color = fg)
                    sg.exclusion?.takeIf { it != Exclusion.TOO_LONG }?.let { ListLine(it.faReason, color = fg) }
                    sg.reasons.forEach { ListLine(it, color = fg) }
                }
            }

            if (picked != null) Hint("بر اساس مواد انتخاب‌شده در دم‌دستی‌ها")
            if (sug != null) {
                TextAction(
                    if (nutritionOpen) "بستن برآورد ارزش غذایی" else "دیدن برآورد ارزش غذایی",
                    { nutritionOpen = !nutritionOpen },
                    Modifier.fillMaxWidth(),
                )
                if (nutritionOpen) SportsNutritionPanel(sug)
            }
            sug?.let { BulkCookingCard(recipe, it.lines) }
            SectionHeader("مواد لازم")
            AppCard {
                val lines = sug?.lines.orEmpty()
                val staples = lines.filter { it.status == LineStatus.Staple }
                val onHave: ((String) -> Unit)? = if (picked == null) {
                    { ingredientId -> vm.markHave(ingredientId) }
                } else {
                    null
                }
                lines.filter { it.status != LineStatus.Staple }.forEachIndexed { i, line ->
                    if (i > 0) HorizontalDivider(color = Palette.Divider, modifier = Modifier.padding(vertical = 6.dp))
                    IngredientLine(line, onHave = onHave)
                }
                if (staples.isNotEmpty()) {
                    HorizontalDivider(color = Palette.Divider, modifier = Modifier.padding(vertical = 6.dp))
                    Text(staples.joinToString("، ") { it.name }, style = MaterialTheme.typography.bodyMedium)
                    Text("مواد پایه آشپزخانه، همیشه موجود حساب می‌شوند", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
                }
            }

            SectionHeader("مراحل پخت")
            recipe.steps.forEachIndexed { i, step ->
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        PersianDigits.toPersian(i + 1),
                        Modifier.background(Palette.GreenSoft, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 2.dp),
                        color = Palette.Green, fontWeight = FontWeight.Bold,
                    )
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(step.text, style = MaterialTheme.typography.bodyLarge)
                        step.timerSeconds?.let { Text("حدود ${RecipeText.minutes(it / 60)}", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary) }
                    }
                }
            }
            recipe.tips?.let { AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft) { Text("نکته: $it", style = MaterialTheme.typography.bodyMedium, color = Palette.Green) } }
            Text(
                "این رسپی ایراد دارد؟ به ما بگویید",
                Modifier.heightIn(min = TouchTarget).clickable(role = Role.Button) { onReport(recipe.nameFa) }.padding(vertical = 12.dp),
                style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
            )
            Text(
                "در پخت کامل مرغ و گوشت و درباره آلرژی‌ها خودتان دقت کنید. این برنامه توصیه پزشکی یا تغذیه‌ای نمی‌دهد.",
                Modifier.padding(bottom = 16.dp),
                style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
            )
        }
        if (justCooked && sug != null) {
            TextAction("عکس غذایم را به اشتراک بگذارم", { sharingOpen = true }, Modifier.fillMaxWidth())
        }
        BottomActions {
            PrimaryButton("پختم", vm::startCooking, Modifier.weight(1f), enabled = sug != null)
        }
    }

    s.plan?.let { plan ->
        CookDialog(plan, onDismiss = vm::dismissPlan) { finished, share ->
            vm.dismissPlan()
            onCook(plan, finished) { if (share) sharingOpen = true }
        }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.TextSecondary)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun IngredientLine(line: LineResult, onHave: ((String) -> Unit)?) {
    val amount = line.need?.format() ?: line.ingredient.note ?: "به میزان لازم"
    // Status words carry the meaning; colour only repeats it.
    val (statusText, color) = when (val st = line.status) {
        LineStatus.Enough -> "✓ موجود" to Palette.Green
        LineStatus.Unknown -> "؟ مقدار را بررسی کنید" to Palette.BlueText
        is LineStatus.Short -> (st.missing?.let { "! ${it.format()} کم دارید" } ?: "! کم دارید") to Palette.AmberText
        LineStatus.Missing -> (
            if (onHave == null) "– در دم‌دستی‌ها انتخاب نشده" else "– در موجودی ثبت نشده"
        ) to Palette.RedText
        is LineStatus.Substituted -> "به‌جایش: ${st.rule.effectNote}" to Palette.AmberText
        LineStatus.Optional -> "اختیاری" to Palette.TextSecondary
        LineStatus.Staple -> "همیشه موجود" to Palette.TextSecondary
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(line.name, style = MaterialTheme.typography.bodyLarge)
            val note = line.ingredient.note?.takeIf { line.need != null }
            Text(statusText, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = FontWeight.Medium)
            Text(listOfNotNull(amount, note).joinToString("، "), style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
        }
        // «دارم»: the item may simply not be recorded. Adds it with an unknown amount.
        if (onHave != null && line.status == LineStatus.Missing && !line.ingredient.ingredientId.startsWith("grp.")) {
            TextButton(
                onClick = { onHave(line.ingredient.ingredientId) },
                modifier = Modifier.heightIn(min = TouchTarget).semantics { contentDescription = "${line.name} را دارم؛ به موجودی اضافه شود" },
            ) { Text("دارم") }
        }
    }
}

/** Shows exactly what will be taken from the inventory before anything changes. */
@Composable
private fun CookDialog(plan: CookingPlan, onDismiss: () -> Unit, onConfirm: (Set<Long>, Boolean) -> Unit) {
    var finished by remember { mutableStateOf(setOf<Long>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${plan.recipeName} را برای ${PersianDigits.toPersian(plan.servings)} نفر پختید؟") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (plan.deductions.isEmpty() && plan.ask.isEmpty()) {
                    Text("چیزی از موجودی کم نمی‌شود؛ فقط پخت ثبت می‌شود.")
                } else if (plan.deductions.isNotEmpty()) {
                    Text("این مقدارها از موجودی کم می‌شود:", style = MaterialTheme.typography.bodyMedium)
                    plan.deductions.forEach { d ->
                        ListLine(
                            "${d.name}: ${d.amount?.let(Quantity::format) ?: ""}" + if (d.finishes) " (تمام می‌شود)" else "",
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (plan.ask.isNotEmpty()) {
                    Text("مقدار این‌ها ثبت نشده بود. کدام تمام شد؟", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                    plan.ask.forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = TouchTarget).clickable(role = Role.Checkbox) {
                                finished = if (d.item.id in finished) finished - d.item.id else finished + d.item.id
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = d.item.id in finished, onCheckedChange = null)
                            Text("${d.name} تمام شد", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Hint("مواد پایه مثل روغن و نمک کم نمی‌شوند. اگر اشتباه شد، چند ثانیه فرصت دارید برگردانید.")
                SecondaryButton("ثبت پخت و اشتراک‌گذاری کارت", { onConfirm(finished, true) }, Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(finished, false) }) {
                Text(if (plan.deductions.isEmpty() && plan.ask.isEmpty()) "بله، ثبت کن" else "بله، از موجودی کم کن")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}

/** − / + for servings: outlined, 48 dp, with a spoken label. */
@Composable
private fun StepButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(TouchTarget).semantics { contentDescription = label },
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(0.dp),
    ) { Text(symbol, style = MaterialTheme.typography.titleLarge) }
}
