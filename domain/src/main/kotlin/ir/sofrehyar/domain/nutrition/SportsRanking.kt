package ir.sofrehyar.domain.nutrition

import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.recommend.Suggestion

enum class SportsGoal { GAIN, LOSS, MAINTAIN }

data class SportsRanking(
    val ranked: List<Pair<Suggestion, NutritionEstimate>>,
    val remaining: List<Suggestion>,
)

fun rankForSports(
    suggestions: List<Suggestion>,
    catalog: Map<String, Ingredient>,
    goal: SportsGoal,
): SportsRanking {
    if (goal == SportsGoal.MAINTAIN) return SportsRanking(emptyList(), suggestions)

    val ranked = mutableListOf<Pair<Suggestion, NutritionEstimate>>()
    val remaining = mutableListOf<Suggestion>()
    for (suggestion in suggestions) {
        val estimate = Nutrition.estimate(suggestion, catalog)
        if (estimate != null && estimate.missingIngredients.all { it in unmeasuredSportsSeasonings }) {
            ranked += suggestion to estimate
        } else {
            remaining += suggestion
        }
    }
    return SportsRanking(
        ranked.sortedWith(compareBy<Pair<Suggestion, NutritionEstimate>> { (_, estimate) ->
            val portion = estimate.portion
            if (goal == SportsGoal.GAIN) -portion.protein else portion.kcal
        }.thenBy { (suggestion, _) -> suggestion.status.ordinal }),
        remaining,
    )
}

// Serving comparisons can omit these to-taste spices. Still disclose the omission in the UI.
private val unmeasuredSportsSeasonings = setOf(
    NutritionGap("ing.black_pepper", NutritionGapReason.MISSING_AMOUNT),
    NutritionGap("ing.turmeric", NutritionGapReason.MISSING_AMOUNT),
)
