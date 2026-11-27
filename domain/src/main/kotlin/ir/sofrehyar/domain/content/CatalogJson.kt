package ir.sofrehyar.domain.content

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.JsonException
import ir.sofrehyar.core.common.JsonReader
import ir.sofrehyar.core.common.UnitBridge
import ir.sofrehyar.domain.model.CostTier
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientAlias
import ir.sofrehyar.domain.model.IngredientCategory
import ir.sofrehyar.domain.model.StorageType

/**
 * Reads content/ingredients.json. Format:
 * {
 *   "contentVersion": 1,
 *   "categories": [{ "id", "nameFa", "sortOrder", "highRisk"? }],
 *   "ingredients": [{ "id", "nameFa", "category", "dimension": "MASS|VOLUME|COUNT",
 *                     "group"?, "parent"?, "gramsPerPiece"?, "gramsPerMl"?,
 *                     "cost"?: "CHEAP|MEDIUM|EXPENSIVE", "perishable"?, "storage"?: "FRIDGE|FREEZER|PANTRY",
 *                     "aliases"?: [..] }]
 * }
 * Unknown fields are an error so that a typo like "parnet" cannot slip through.
 */
object CatalogJson {

    private val CATEGORY_FIELDS = setOf("id", "nameFa", "sortOrder", "highRisk")
    private val INGREDIENT_FIELDS = setOf(
        "id", "nameFa", "category", "dimension", "group", "parent", "gramsPerPiece", "gramsPerMl",
        "cost", "perishable", "storage", "aliases", "reviewNote",
    )

    fun parse(text: String): CatalogBundle {
        val root = JsonReader.root(text)
        val categories = root.objects("categories").map { c ->
            checkFields(c, CATEGORY_FIELDS, "category")
            IngredientCategory(c.string("id"), c.string("nameFa"), c.int("sortOrder"), c.boolean("highRisk", false))
        }
        val aliases = mutableListOf<IngredientAlias>()
        val ingredients = root.objects("ingredients").map { o ->
            checkFields(o, INGREDIENT_FIELDS, "ingredient")
            val id = o.string("id")
            o.strings("aliases").forEach { aliases += IngredientAlias(id, it) }
            val isGroup = o.boolean("group", false)
            Ingredient(
                id = id,
                nameFa = o.string("nameFa"),
                categoryId = o.string("category"),
                dimension = enumOf<Dimension>(o.string("dimension"), "$id.dimension"),
                parentId = o.stringOrNull("parent"),
                bridge = UnitBridge(o.doubleOrNull("gramsPerPiece"), o.doubleOrNull("gramsPerMl")),
                costTier = o.stringOrNull("cost")?.let { enumOf<CostTier>(it, "$id.cost") } ?: CostTier.MEDIUM,
                isPerishable = o.boolean("perishable", true),
                defaultStorage = o.stringOrNull("storage")?.let { enumOf<StorageType>(it, "$id.storage") }
                    ?: StorageType.FRIDGE,
                isGroup = isGroup,
            )
        }
        return CatalogBundle(root.int("contentVersion"), categories, ingredients, aliases)
    }

    private fun checkFields(r: JsonReader, allowed: Set<String>, what: String) {
        val extra = r.fieldNames - allowed
        if (extra.isNotEmpty()) throw JsonException("unknown $what field(s): ${extra.joinToString()}")
    }

    private inline fun <reified E : Enum<E>> enumOf(value: String, where: String): E =
        enumValues<E>().firstOrNull { it.name == value } ?: throw JsonException("$where: unknown value $value")
}
