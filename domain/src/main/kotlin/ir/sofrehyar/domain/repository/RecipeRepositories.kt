package ir.sofrehyar.domain.repository

import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.model.Substitution
import kotlinx.coroutines.flow.Flow

interface RecipeRepository {
    suspend fun recipes(): List<Recipe>
    suspend fun recipe(id: String): Recipe?
    suspend fun substitutions(): List<Substitution>
}

interface FavoritesRepository {
    fun observeIds(): Flow<Set<String>>
    suspend fun setFavorite(recipeId: String, favorite: Boolean)
}

/** What the user chose on the home screen and in settings; persisted. */
data class CookingPreferences(
    val servings: Int = 4,
    /** null = «فرقی نمی‌کند». */
    val maxMinutes: Int? = null,
    val staples: Set<String> = DEFAULT_STAPLES,
    val excluded: Set<String> = emptySet(),
) {
    companion object {
        /** «نمک، فلفل، زردچوبه، روغن و آب را همیشه موجود حساب می‌کنیم» (onboarding design). */
        val DEFAULT_STAPLES = setOf("ing.salt", "ing.black_pepper", "ing.turmeric", "ing.vegetable_oil", "ing.water")
        val TIME_CHOICES = listOf(null, 20, 30, 45, 60, 90)
    }
}

interface CookingPreferencesRepository {
    fun observe(): Flow<CookingPreferences>
    suspend fun setServings(servings: Int)
    suspend fun setMaxMinutes(minutes: Int?)
    /** Restoring a backup. */
    suspend fun setAll(prefs: CookingPreferences)
}
