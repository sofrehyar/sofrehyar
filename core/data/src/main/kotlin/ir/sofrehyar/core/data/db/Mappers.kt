package ir.sofrehyar.core.data.db

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.PersianCollation
import ir.sofrehyar.core.common.PersianText
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.core.common.UnitBridge
import ir.sofrehyar.domain.model.CostTier
import ir.sofrehyar.domain.model.CustomIngredient
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientAlias
import ir.sofrehyar.domain.model.IngredientCategory
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.StorageType

/** Thrown when a stored row breaks an invariant the domain relies on. */
class CorruptRowException(message: String) : IllegalStateException(message)

internal fun IngredientCategoryEntity.toDomain() = IngredientCategory(id, nameFa, sortOrder, isHighRisk)

internal fun IngredientCategory.toEntity() = IngredientCategoryEntity(id, nameFa, sortOrder, isHighRisk)

internal fun IngredientEntity.toDomain() = Ingredient(
    id = id,
    nameFa = nameFa,
    categoryId = categoryId,
    dimension = Dimension.valueOf(dimension),
    parentId = parentId,
    bridge = UnitBridge(gramsPerPiece, gramsPerMl),
    costTier = CostTier.valueOf(costTier),
    isPerishable = isPerishable,
    defaultStorage = StorageType.valueOf(defaultStorage),
    isGroup = isGroup,
    isRetired = isRetired,
)

internal fun Ingredient.toEntity() = IngredientEntity(
    id = id,
    nameFa = nameFa,
    searchKey = PersianText.key(nameFa),
    sortKey = PersianCollation.sortKey(nameFa),
    categoryId = categoryId,
    parentId = parentId,
    dimension = dimension.name,
    gramsPerPiece = bridge.gramsPerPiece,
    gramsPerMl = bridge.gramsPerMl,
    costTier = costTier.name,
    isPerishable = isPerishable,
    defaultStorage = defaultStorage.name,
    isGroup = isGroup,
    isRetired = isRetired,
)

internal fun IngredientAliasEntity.toDomain() = IngredientAlias(ingredientId, alias)

internal fun IngredientAlias.toEntity() = IngredientAliasEntity(ingredientId, alias, PersianText.key(alias))

internal fun CustomIngredientEntity.toDomain() = CustomIngredient(id, name, categoryId, Dimension.valueOf(dimension))

internal fun CustomIngredient.toEntity() =
    CustomIngredientEntity(id, name, PersianText.compactKey(name), categoryId, dimension.name)

internal fun InventoryItemEntity.toDomain(): InventoryItem {
    val ref = when {
        ingredientId != null && customIngredientId == null -> IngredientRef.Catalog(ingredientId)
        ingredientId == null && customIngredientId != null -> IngredientRef.Custom(customIngredientId)
        else -> throw CorruptRowException("inventory_item $id must reference exactly one ingredient")
    }
    val quantity = when {
        quantityAmount == null && quantityUnit == null -> null
        quantityAmount != null && quantityUnit != null -> {
            val unit = MeasureUnit.fromCode(quantityUnit)
                ?: throw CorruptRowException("inventory_item $id has unknown unit $quantityUnit")
            Quantity(quantityAmount, unit)
        }
        else -> throw CorruptRowException("inventory_item $id has half a quantity")
    }
    return InventoryItem(
        id = id,
        ref = ref,
        quantity = quantity,
        storage = StorageType.valueOf(storage),
        purchaseEpochDay = purchaseEpochDay,
        expiryEpochDay = expiryEpochDay,
        openedEpochDay = openedEpochDay,
        lastConfirmedEpochDay = lastConfirmedEpochDay,
        imagePath = imagePath,
        note = note,
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis,
    )
}

internal fun InventoryItem.toEntity() = InventoryItemEntity(
    id = id,
    ingredientId = (ref as? IngredientRef.Catalog)?.ingredientId,
    customIngredientId = (ref as? IngredientRef.Custom)?.customId,
    quantityAmount = quantity?.amount,
    quantityUnit = quantity?.unit?.code,
    storage = storage.name,
    purchaseEpochDay = purchaseEpochDay,
    expiryEpochDay = expiryEpochDay,
    openedEpochDay = openedEpochDay,
    lastConfirmedEpochDay = lastConfirmedEpochDay,
    imagePath = imagePath,
    note = note,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
)
