package ir.sofrehyar.app.feature.sports

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import ir.sofrehyar.app.ui.FirstUseGuide
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import ir.sofrehyar.app.R
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.sofrehyar.app.feature.recipes.RecipeCard
import ir.sofrehyar.app.feature.recipes.SuggestionsViewModel
import ir.sofrehyar.app.ui.components.AppCard
import ir.sofrehyar.app.ui.components.ChoiceChips
import ir.sofrehyar.app.ui.components.EmptyState
import ir.sofrehyar.app.ui.components.Hint
import ir.sofrehyar.app.ui.components.SecondaryButton
import ir.sofrehyar.app.ui.components.TopBar
import ir.sofrehyar.app.ui.theme.Palette
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.core.common.PersianText
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.nutrition.NutrientAmounts
import ir.sofrehyar.domain.nutrition.Nutrition
import ir.sofrehyar.domain.nutrition.NutritionEstimate
import ir.sofrehyar.domain.recommend.Suggestion
import ir.sofrehyar.domain.repository.CatalogRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

enum class SportsGoal(val label: String) {
    GAIN("عضله‌سازی و افزایش حجم"),
    LOSS("کاهش وزن"),
    MAINTAIN("حفظ وزن و تناسب اندام"),
}

class SportsPreferences(context: Context) {
    private val store = context.getSharedPreferences("sports", Context.MODE_PRIVATE)

    var goal by mutableStateOf(SportsGoal.entries.firstOrNull { it.name == store.getString("goal", null) })
        private set

    fun choose(value: SportsGoal?) {
        goal = value
        store.edit().putString("goal", value?.name).apply()
    }
}

@HiltViewModel
class SportsNutritionViewModel @Inject constructor(catalog: CatalogRepository) : ViewModel() {
    private val _ingredients = MutableStateFlow<Map<String, Ingredient>?>(null)
    val ingredients = _ingredients.asStateFlow()

    init {
        viewModelScope.launch { _ingredients.value = catalog.ingredients().associateBy { it.id } }
    }
}

@Composable
fun SportsHomeCard(goal: SportsGoal?, onOpen: () -> Unit) {
    AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft, onClick = onOpen) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_sports_plate), null, Modifier.size(36.dp), tint = Color.Unspecified)
            Column(Modifier.weight(1f)) {
                Text("بخش ورزشی", style = MaterialTheme.typography.titleSmall, color = Palette.Green)
                Text(
                    goal?.label ?: "پیشنهاد غذا و برآورد ارزش غذایی",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.TextSecondary,
                )
            }
            Text("←", style = MaterialTheme.typography.titleMedium, color = Palette.Green)
        }
    }
}

@Composable
fun SportsScreen(
    preferences: SportsPreferences,
    onBack: () -> Unit,
    onOpenRecipe: (String) -> Unit,
    suggestions: SuggestionsViewModel = hiltViewModel(),
    nutrition: SportsNutritionViewModel = hiltViewModel(),
) {
    val state by suggestions.state.collectAsStateWithLifecycle()
    val catalog by nutrition.ingredients.collectAsStateWithLifecycle()
    var showAll by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val goal = preferences.goal
    Column(Modifier.fillMaxSize()) {
        TopBar("بخش ورزشی", onBack)
        val current = state
        val ingredients = catalog
        val ranked = remember(current, ingredients, goal) {
            if (current == null || ingredients == null || goal == null) emptyList()
            else current.recommendations.main
                .map { it to Nutrition.estimate(it, ingredients) }
                .sortedWith(compareBy<Pair<Suggestion, NutritionEstimate?>> { it.first.status.ordinal }.thenBy {
                    val portion = it.second?.portion
                    when (goal) {
                        SportsGoal.GAIN -> portion?.protein?.unaryMinus() ?: Double.POSITIVE_INFINITY
                        SportsGoal.LOSS -> portion?.kcal ?: Double.POSITIVE_INFINITY
                        SportsGoal.MAINTAIN -> 0.0
                    }
                })
        }
        val nutritionRecipes = remember(current, ingredients, showAll) {
            if (showAll && current != null && ingredients != null) {
                current.byId.values.map { it to Nutrition.estimate(it, ingredients) }
            } else emptyList()
        }
        val visible = if (showAll) {
            val key = PersianText.key(query)
            nutritionRecipes.filter { (recipe, _) ->
                key.isEmpty() || PersianText.matchScore(key, PersianText.key(recipe.recipe.nameFa)) > 0
            }
        } else ranked
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                FirstUseGuide("sports", "پیشنهاد غذا و ارزش غذایی", "برای دریافت پیشنهاد متناسب، هدف ورزشی‌تان را انتخاب کنید. برآورد ارزش غذایی را می‌توانید مستقل از هدف ببینید.")
            }
            item {
                AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_sports_plate), null, Modifier.size(40.dp), tint = Color.Unspecified)
                        Text("ورزش و تغذیه", style = MaterialTheme.typography.titleLarge, color = Palette.Green)
                    }
                    ChoiceChips(
                        listOf(false to "پیشنهاد ورزشی", true to "برآورد ارزش غذایی"),
                        showAll,
                        { showAll = it },
                        filled = true,
                    )
                }
            }
            if (!showAll) item {
                AppCard {
                    Text("هدف دلخواه شما", style = MaterialTheme.typography.titleMedium)
                    ChoiceChips(SportsGoal.entries.map { it to it.label }, goal, preferences::choose, filled = true)
                    Hint(
                        when (goal) {
                            SportsGoal.GAIN -> "در هر گروه از غذاهای قابل تهیه، پروتئین بیشتر هر سهم اولویت دارد."
                            SportsGoal.LOSS -> "در هر گروه از غذاهای قابل تهیه، انرژی کمتر هر سهم اولویت دارد."
                            SportsGoal.MAINTAIN -> "ترتیب پیشنهادها بر اساس موجودی، زمان و تنوع غذاست."
                            null -> "برای دیدن پیشنهادهای ورزشی یک هدف انتخاب کنید."
                        },
                    )
                    if (goal != null) {
                        SecondaryButton("پاک‌کردن هدف ورزشی", { preferences.choose(null) }, Modifier.fillMaxWidth())
                    }
                }
            }
            if (showAll || goal != null) {
                if (showAll) item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("جست‌وجوی نام غذا") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                when {
                    current == null || ingredients == null -> item {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    visible.isEmpty() -> item {
                        if (showAll) EmptyState("دستوری پیدا نشد", "نام دیگری امتحان کنید.")
                        else EmptyState("پیشنهادی پیدا نشد", "با ثبت مواد موجود در خانه، غذاهای قابل تهیه اینجا نمایش داده می‌شوند.")
                    }
                    else -> items(visible, key = { it.first.recipe.id }) { (suggestion, estimate) ->
                        AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft) {
                            val portion = estimate?.portion
                            if (showAll && portion != null) {
                                Hint("${kcal(portion.kcal)} و ${grams(portion.protein)} پروتئین در هر سهم")
                            } else if (portion != null) {
                                Text("ورزشی", style = MaterialTheme.typography.labelLarge, color = Palette.Green)
                                Hint(
                                    when (goal) {
                                        SportsGoal.GAIN -> "پروتئین تقریبی هر سهم: ${grams(portion.protein)}"
                                        SportsGoal.LOSS -> "انرژی تقریبی هر سهم: ${kcal(portion.kcal)}"
                                        SportsGoal.MAINTAIN, null -> suggestion.status.faLabel
                                    },
                                )
                            }
                            RecipeCard(suggestion, { onOpenRecipe(suggestion.recipe.id) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SportsNutritionPanel(suggestion: Suggestion, vm: SportsNutritionViewModel = hiltViewModel()) {
    val catalog by vm.ingredients.collectAsStateWithLifecycle()
    val ingredients = catalog ?: return
    var selectedIds by rememberSaveable(suggestion.recipe.id) { mutableStateOf(arrayListOf<String>()) }
    val groups = remember(suggestion, ingredients) { Nutrition.groupOptions(suggestion, ingredients) }
    val groupChoices = selectedIds.mapNotNull { ingredients[it] }.mapNotNull { selected ->
        selected.parentId?.let { it to selected.id }
    }.toMap()
    val estimate = remember(suggestion, ingredients, selectedIds) { Nutrition.estimate(suggestion, ingredients, groupChoices) }
    var showTotal by rememberSaveable(suggestion.recipe.id) { mutableStateOf(false) }
    AppCard(background = Palette.GreenSoft, border = Palette.GreenSoft) {
        Text("برآورد ارزش غذایی", style = MaterialTheme.typography.titleMedium, color = Palette.Green)
        for ((group, options) in groups) {
            if (options.isEmpty()) continue
            Text("نوع ${group.nameFa} برای برآورد", style = MaterialTheme.typography.titleSmall)
            ChoiceChips(
                options.map { it.id to nutritionOptionName(it) },
                groupChoices[group.id],
                onSelect = { chosen ->
                    selectedIds = ArrayList(selectedIds.filter { ingredients[it]?.parentId != group.id } + chosen)
                },
            )
        }
        if (estimate == null) {
            Hint("برآورد در دسترس نیست.")
        } else {
            ChoiceChips(
                listOf(false to "هر سهم", true to "کل غذا برای ${PersianDigits.toPersian(estimate.servings)} نفر"),
                showTotal,
                { showTotal = it },
                filled = true,
            )
            NutrientRows(if (showTotal) estimate.total else estimate.portion)
            Hint("برآورد بر اساس مقدار مواد این دستور است. برای مقدارهای بازه‌ای، حد پایین حساب می‌شود. مواد اختیاری و ادویهٔ بدون مقدار در برآورد لحاظ نشده‌اند.")
            Hint("منبع مرجع: USDA FoodData Central")
        }
    }
}


private fun nutritionOptionName(ingredient: Ingredient): String = when (ingredient.id) {
    "ing.ground_beef" -> "گوشت چرخ‌کردهٔ گوساله (۱۵٪ چربی)"
    "ing.beef_stew" -> "گوشت سردست گوسالهٔ بدون استخوان"
    "ing.chicken_breast" -> "سینهٔ مرغ بدون پوست و استخوان"
    "ing.chicken_thigh" -> "ران مرغ بدون پوست و استخوان"
    else -> ingredient.nameFa
}

@Composable
private fun NutrientRows(values: NutrientAmounts) {
    val rows = listOfNotNull(
        "انرژی" to kcal(values.kcal),
        "پروتئین" to grams(values.protein),
        "چربی" to grams(values.fat),
        "کربوهیدرات" to grams(values.carbohydrates),
        values.fiber?.let { "فیبر" to grams(it) },
        values.saturatedFat?.let { "چربی اشباع" to grams(it) },
    )
    AppCard {
        rows.forEach { (label, amount) ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(amount, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Palette.Green)
            }
        }
    }
}

private fun grams(value: Double) = "${Quantity.formatAmount(value)} گرم"
private fun kcal(value: Double) = "${PersianDigits.toPersian(value.roundToInt())} کیلوکالری"
