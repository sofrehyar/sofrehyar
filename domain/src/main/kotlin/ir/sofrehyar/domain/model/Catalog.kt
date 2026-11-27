package ir.sofrehyar.domain.model

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.UnitBridge

enum class CostTier { CHEAP, MEDIUM, EXPENSIVE }

enum class StorageType(val faName: String) {
    FRIDGE("یخچال"),
    FREEZER("فریزر"),
    PANTRY("کابینت"),
}

/**
 * [isHighRisk] marks categories (meat, poultry, fish, dairy) whose items get the reminder
 * «تاریخ ثبت نشده؛ وضعیت را بررسی کنید» when stored without an expiry date.
 */
data class IngredientCategory(
    val id: String,
    val nameFa: String,
    val sortOrder: Int,
    val isHighRisk: Boolean = false,
)

/**
 * A catalog ingredient, shipped with the app. [parentId] points to a group such as
 * «گوشت خورشتی» that recipes may ask for instead of one specific member. Retired ingredients
 * left the catalog in a content update but are still referenced by the user's data.
 */
data class Ingredient(
    val id: String,
    val nameFa: String,
    val categoryId: String,
    val dimension: Dimension,
    val parentId: String? = null,
    val bridge: UnitBridge = UnitBridge.NONE,
    val costTier: CostTier = CostTier.MEDIUM,
    val isPerishable: Boolean = true,
    val defaultStorage: StorageType = StorageType.FRIDGE,
    val isGroup: Boolean = false,
    val isRetired: Boolean = false,
)

/** Exact synonyms only (dialect, spelling, plural): «بادنجان» for «بادمجان». */
data class IngredientAlias(val ingredientId: String, val alias: String)

/**
 * An item the user added that is not in the catalog. It is stored and shown like any
 * other item but never takes part in recipe matching; the add screen says so.
 */
data class CustomIngredient(
    val id: Long,
    val name: String,
    val categoryId: String,
    val dimension: Dimension,
)

/** Where recipes come from, so user-written recipes never pass for «پخت‌آزموده» ones. */
enum class RecipeSource { APP, USER, CONTRIBUTED }
