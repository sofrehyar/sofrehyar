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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.sofrehyar.app.R
import ir.sofrehyar.app.feature.inventory.SectionHeader
import ir.sofrehyar.app.feature.inventory.fieldColors
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.components.BottomActions
import ir.sofrehyar.app.ui.components.ChoiceChips
import ir.sofrehyar.app.ui.components.EmptyState
import ir.sofrehyar.app.ui.components.Hint
import ir.sofrehyar.app.ui.components.PrimaryButton
import ir.sofrehyar.app.ui.components.SecondaryButton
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
    vm: SuggestionsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var pickServings by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("سفره‌یار", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text("امروز با موجودی خانه چی بپزیم؟", style = MaterialTheme.typography.bodyMedium, color = Palette.TextSecondary)
        }
        val s = state
        if (s == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChips(
                listOf(0 to "${PersianDigits.toPersian(s.preferences.servings)} نفر", 1 to timeLabel(s.preferences.maxMinutes)),
                selected = null,
                onSelect = { if (it == 0) pickServings = true else pickTime = true },
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (contentError != null) {
                item { AppCard(background = Palette.RedBg, border = Palette.RedBorder) { Text(contentError, color = Palette.RedText) } }
            }
            if (s.inventoryIsEmpty) {
                item {
                    EmptyState(
                        "اول موجودی را ثبت کنید",
                        "چند ماده‌ای که در خانه دارید را ثبت کنید تا ببینیم چه می‌شود پخت. لازم نیست همه را یک‌جا ثبت کنید.",
                        action = { PrimaryButton("افزودن ماده", onAddItem) },
                    )
                }
                return@LazyColumn
            }
            val expiringBonus = s.recommendations.main.filter { sug -> sug.reasons.any { it.endsWith("را زودتر مصرف می‌کند") } }
            if (expiringBonus.isNotEmpty()) {
                item {
                    AppCard(background = Palette.AmberBg, border = Palette.AmberBg, onClick = onOpenExpiring) {
                        Text("بعضی مواد را زودتر مصرف کنید", style = MaterialTheme.typography.titleSmall, color = Palette.AmberText)
                        Text(
                            "${PersianDigits.toPersian(expiringBonus.size)} غذا با آن‌ها · بالاتر نشان داده شده‌اند",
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
                item { SectionHeader("با وقت یا آماده‌سازی بیشتر", "این‌ها هم شدنی‌اند ولی با انتخاب‌های شما جور نیستند") }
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

private fun timeLabel(m: Int?) = if (m == null) "زمان: فرقی نمی‌کند" else "تا ${PersianDigits.toPersian(m)} دقیقه"

// ------------------------------------------------------------------- Recipe list

@Composable
fun RecipesScreen(onOpenRecipe: (String) -> Unit, vm: SuggestionsViewModel = hiltViewModel()) {
    val results by vm.searchResults.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val tag by vm.tag.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopBar("رسپی‌ها", onBack = null)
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
        }
        val list = results
        when {
            list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            list.isEmpty() -> EmptyState("چیزی پیدا نشد", "نام دیگری امتحان کنید یا فیلتر را بردارید.")
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (query.isNotBlank()) {
                    item { Text("${PersianDigits.toPersian(list.size)} نتیجه برای «${query.trim()}»", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary) }
                }
                items(list, key = { it.recipe.id }) { s -> RecipeCard(s, { onOpenRecipe(s.recipe.id) }) }
            }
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
    onCook: (CookingPlan, Set<Long>) -> Unit,
    onReport: (String) -> Unit,
    vm: RecipeDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(recipeId) { vm.load(recipeId) }
    val s by vm.state.collectAsStateWithLifecycle()
    val recipe = s.recipe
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
                        tint = if (s.favorite) Palette.RedText else Palette.Border,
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
                val (bg, fg) = if (recipe.reviewLevel == ReviewLevel.COOK_TESTED) Palette.GreenSoft to Palette.Green else Palette.Divider to Palette.TextSecondary
                Text(
                    recipe.reviewLevel.faLabel,
                    Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium, color = fg,
                )
            }
            Text(recipe.summary, style = MaterialTheme.typography.bodyMedium)
            AppCard {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Fact("آماده‌سازی", RecipeText.minutes(recipe.prepMinutes))
                    Fact("پخت", RecipeText.minutes(recipe.cookMinutes + recipe.passiveMinutes))
                    Fact("سختی", recipe.difficulty.faName)
                }
            }
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تعداد نفرات", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { vm.changeServings(-1) }, enabled = s.servings > 1, modifier = Modifier.semantics { contentDescription = "یک نفر کمتر" }) { Text("−", style = MaterialTheme.typography.titleMedium) }
                    Text(PersianDigits.toPersian(s.servings), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { vm.changeServings(1) }, enabled = s.servings < 12, modifier = Modifier.semantics { contentDescription = "یک نفر بیشتر" }) { Text("+", style = MaterialTheme.typography.titleMedium) }
                }
                sug?.reasons?.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary) }
            }

            SectionHeader("مواد لازم")
            AppCard {
                val lines = sug?.lines.orEmpty()
                val staples = lines.filter { it.status == LineStatus.Staple }
                lines.filter { it.status != LineStatus.Staple }.forEachIndexed { i, line ->
                    if (i > 0) HorizontalDivider(color = Palette.Divider, modifier = Modifier.padding(vertical = 6.dp))
                    IngredientLine(line)
                }
                if (staples.isNotEmpty()) {
                    HorizontalDivider(color = Palette.Divider, modifier = Modifier.padding(vertical = 6.dp))
                    Text(staples.joinToString("، ") { it.name }, style = MaterialTheme.typography.bodyMedium)
                    Text("مواد پایه آشپزخانه · همیشه موجود حساب می‌شوند", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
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
        BottomActions {
            PrimaryButton("پختم", vm::startCooking, Modifier.weight(1f), enabled = sug != null)
        }
    }

    s.plan?.let { plan ->
        CookDialog(plan, onDismiss = vm::dismissPlan, onConfirm = { finished -> onCook(plan, finished); vm.dismissPlan() })
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.TextSecondary)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun IngredientLine(line: LineResult) {
    val amount = line.need?.format() ?: line.ingredient.note ?: "به میزان لازم"
    val (statusText, color) = when (val st = line.status) {
        LineStatus.Enough -> "موجود" to Palette.Green
        LineStatus.Unknown -> "مقدار را بررسی کنید" to Palette.BlueText
        is LineStatus.Short -> "کم: ${st.missing?.format() ?: ""}".trim() to Palette.AmberText
        LineStatus.Missing -> "ندارید" to Palette.RedText
        is LineStatus.Substituted -> "به‌جایش: ${st.rule.effectNote}" to Palette.AmberText
        LineStatus.Optional -> "اختیاری" to Palette.TextSecondary
        LineStatus.Staple -> "همیشه موجود" to Palette.TextSecondary
    }
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(line.name, style = MaterialTheme.typography.bodyLarge)
        val note = line.ingredient.note?.takeIf { line.need != null }
        Text(
            listOfNotNull(amount, note).joinToString(" · ") + " · $statusText",
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
    }
}

/** Shows exactly what will be taken from the inventory before anything changes. */
@Composable
private fun CookDialog(plan: CookingPlan, onDismiss: () -> Unit, onConfirm: (Set<Long>) -> Unit) {
    var finished by remember { mutableStateOf(setOf<Long>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${plan.recipeName} را پختید؟") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (plan.deductions.isEmpty() && plan.ask.isEmpty()) {
                    Text("چیزی از موجودی کم نمی‌شود؛ فقط پخت ثبت می‌شود.")
                } else if (plan.deductions.isNotEmpty()) {
                    Text("این مقدارها از موجودی کم می‌شود:", style = MaterialTheme.typography.bodyMedium)
                    plan.deductions.forEach { d ->
                        Text(
                            "• ${d.amount?.let(Quantity::format) ?: ""} ${d.name}" + if (d.finishes) " (تمام می‌شود)" else "",
                            style = MaterialTheme.typography.bodySmall,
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
                Hint("بعد از تأیید هم می‌توانید از پیام پایین صفحه بازگردانید.")
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(finished) }) { Text("تأیید") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}
