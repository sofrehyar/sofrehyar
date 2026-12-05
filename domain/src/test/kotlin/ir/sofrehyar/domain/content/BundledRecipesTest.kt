package ir.sofrehyar.domain.content

import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.domain.model.CostTier
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.ReviewLevel
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.recommend.EngineSettings
import ir.sofrehyar.domain.recommend.RecipeStatus
import ir.sofrehyar.domain.recommend.RecommendationEngine
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Checks the real content/recipes.json against the real catalog. */
class BundledRecipesTest {
    private fun read(name: String) = javaClass.getResourceAsStream("/$name")!!.bufferedReader(Charsets.UTF_8).readText()
    private val catalog = CatalogJson.parse(read("ingredients.json")).ingredients.associateBy { it.id }
    private val bundle = RecipeJson.parse(read("recipes.json"))

    @Test
    fun everyRecipePassesValidation() {
        assertEquals(emptyList(), RecipeRules.validate(bundle, catalog))
        assertTrue(bundle.recipes.size >= 12)
    }

    @Test
    fun noRecipeClaimsACookTestBeforeTheOwnerCooksIt() {
        // Flip a recipe to COOK_TESTED only when the owner's checklist for it is complete.
        assertTrue(bundle.recipes.none { it.reviewLevel == ReviewLevel.COOK_TESTED })
    }

    @Test
    fun computedTagsAreSensible() {
        val tags = bundle.recipes.associate { it.nameFa to RecipeRules.computedTags(it, catalog) }
        assertTrue(RecipeRules.TAG_QUICK in tags.getValue("املت گوجه‌فرنگی"))
        assertTrue(RecipeRules.TAG_VEGETARIAN in tags.getValue("کوکو سبزی"))
        assertTrue(RecipeRules.TAG_VEGETARIAN !in tags.getValue("خورش قیمه"))
        assertTrue(RecipeRules.TAG_NO_ANIMAL !in tags.getValue("کوکو سیب‌زمینی"), "eggs are animal products")
        assertTrue(RecipeRules.TAG_ECONOMICAL in tags.getValue("استانبولی پلو"))
        assertTrue(RecipeRules.TAG_ECONOMICAL !in tags.getValue("خوراک مرغ و سیب‌زمینی"))
    }

    @Test
    fun expensiveOptionalIngredientDoesNotDisqualifyAnEconomicalRecipe() {
        val recipe = bundle.recipes.single { it.nameFa == "استانبولی پلو" }
        val expensive = catalog.values.first { it.costTier == CostTier.EXPENSIVE }
        val extra = recipe.ingredients.last().copy(ingredientId = expensive.id)
        fun tags(optional: Boolean) = RecipeRules.computedTags(
            recipe.copy(ingredients = recipe.ingredients + extra.copy(optional = optional)),
            catalog,
        )
        assertTrue(RecipeRules.TAG_ECONOMICAL in tags(optional = true))
        assertTrue(RecipeRules.TAG_ECONOMICAL !in tags(optional = false))
    }

    /** Phase 4 acceptance: with the common onboarding checklist, at least 5 dishes are ready or nearly. */
    @Test
    fun commonChecklistGivesAtLeastFiveDishes() {
        var id = 1L
        fun item(ing: String, q: Quantity?) = InventoryItem(
            id = id++, ref = IngredientRef.Catalog(ing), quantity = q, storage = StorageType.FRIDGE,
            lastConfirmedEpochDay = 100, createdAtMillis = 0, updatedAtMillis = 0,
        )
        // Ticked from the onboarding checklist: present, amounts unknown.
        // The 13 items of the onboarding checklist in the phase 2 design.
        val inventory = listOf(
            "ing.rice", "ing.egg", "ing.onion", "ing.potato", "ing.tomato", "ing.tomato_paste", "ing.lentil",
            "ing.pinto_bean", "ing.pasta", "ing.yogurt", "ing.white_cheese", "ing.chicken_breast", "ing.lavash",
        ).map { item(it, null) }
        val staples = setOf("ing.salt", "ing.black_pepper", "ing.turmeric", "ing.vegetable_oil", "ing.water")
        val r = RecommendationEngine(catalog, bundle.substitutions)
            .recommend(bundle.recipes, inventory, EngineSettings(servings = 4, staples = staples), emptyList(), 100)
        val usable = r.main.filter { it.status != RecipeStatus.UNSUITABLE }
        assertTrue(usable.size >= 5, "only ${usable.map { it.recipe.nameFa }}")
    }

    /** Every «انتخاب سریع» entry is a real, addable catalog ingredient and never a staple. */
    @Test
    fun quickPickListMatchesTheCatalog() {
        val ids = ir.sofrehyar.domain.inventory.QuickPick.ALL_IDS
        assertEquals(ids.size, ids.toSet().size, "duplicates")
        for (id in ids) {
            val ing = catalog[id]
            assertTrue(ing != null, "$id is not in ingredients.json")
            assertTrue(!ing!!.isGroup && !ing.isRetired, "$id cannot be added")
            assertTrue(id !in ir.sofrehyar.domain.repository.CookingPreferences.DEFAULT_STAPLES, "$id is a staple")
        }
    }

    /** With only the quick-pick list ticked, the bank must already offer real dishes. */
    @Test
    fun quickPickAloneGivesDishes() {
        var id = 1L
        val inventory = ir.sofrehyar.domain.inventory.QuickPick.ALL_IDS.map {
            InventoryItem(
                id = id++, ref = IngredientRef.Catalog(it), quantity = null, storage = StorageType.FRIDGE,
                lastConfirmedEpochDay = 100, createdAtMillis = 0, updatedAtMillis = 0,
            )
        }
        val r = RecommendationEngine(catalog, bundle.substitutions).recommend(
            bundle.recipes, inventory, EngineSettings(servings = 4, staples = ir.sofrehyar.domain.repository.CookingPreferences.DEFAULT_STAPLES),
            emptyList(), 100,
        )
        assertTrue(r.main.size >= 10, "only ${r.main.map { it.recipe.nameFa }}")
    }

    @Test
    fun releaseBuildsNeverShowDrafts() {
        val release = RecipeRules.shippable(bundle, includeDrafts = false)
        assertTrue(release.recipes.none { it.reviewLevel == ReviewLevel.DRAFT })
        assertEquals(bundle.recipes.size, RecipeRules.shippable(bundle, includeDrafts = true).recipes.size)
    }

    @Test
    fun everyDishTypeIsControlledAndAllergensAreFound() {
        assertTrue(bundle.recipes.all { it.dishType in RecipeRules.DISH_TYPES })
        val kuku = bundle.recipes.single { it.id == "rec.kuku_sibzamini" }
        assertTrue(RecipeRules.Allergen.EGG in RecipeRules.allergens(kuku, catalog))
        val kashk = bundle.recipes.single { it.id == "rec.kashk_bademjan" }
        assertTrue(RecipeRules.Allergen.DAIRY in RecipeRules.allergens(kashk, catalog))
        assertTrue(RecipeRules.Allergen.NUTS in RecipeRules.allergens(kashk, catalog), "walnut, even when optional")
    }

    /** With canned beans instead of dried, an overnight-soak dish is offered under a time limit. */
    @Test
    fun cannedLegumesLiftTheOvernightSoak() {
        val recipe = bundle.recipes.single { it.id == "rec.khorak_loobia_ghermez" }
        var id = 1L
        val inventory = recipe.ingredients.filter { !it.optional }
            .map { if (it.ingredientId == "ing.red_bean") "ing.beans_cooked" else it.ingredientId }
            .distinct()
            .map {
                InventoryItem(
                    id = id++, ref = IngredientRef.Catalog(it), quantity = null, storage = StorageType.PANTRY,
                    lastConfirmedEpochDay = 100, createdAtMillis = 0, updatedAtMillis = 0,
                )
            }
        val engine = RecommendationEngine(catalog, bundle.substitutions)
        val settings = EngineSettings(servings = 4, maxMinutes = 240, staples = ir.sofrehyar.domain.repository.CookingPreferences.DEFAULT_STAPLES)
        val withCanned = engine.evaluate(recipe, 4, inventory, settings, emptyList(), 100)
        assertTrue(withCanned.lines.any { it.status is ir.sofrehyar.domain.recommend.LineStatus.Substituted })
        assertEquals(null, withCanned.exclusion)

        val dried = inventory.map { if ((it.ref as IngredientRef.Catalog).ingredientId == "ing.beans_cooked") it.copy(ref = IngredientRef.Catalog("ing.red_bean")) else it }
        assertEquals(ir.sofrehyar.domain.recommend.Exclusion.ADVANCE_PREP, engine.evaluate(recipe, 4, dried, settings, emptyList(), 100).exclusion)
    }

    /** Fish (canned tuna included) is never «گیاهی». */
    @Test
    fun tunaDishesAreNotVegetarian() {
        val tuna = bundle.recipes.filter { r -> r.ingredients.any { it.ingredientId == "ing.tuna_can" } }
        assertTrue(tuna.isNotEmpty())
        assertTrue(tuna.none { RecipeRules.TAG_VEGETARIAN in RecipeRules.computedTags(it, catalog) }, tuna.map { it.nameFa }.toString())
    }

    /** Every dish with fava beans carries the favism warning (G6PD deficiency is common in Iran). */
    @Test
    fun favaDishesWarnAboutFavism() {
        val fava = bundle.recipes.filter { r -> r.ingredients.any { it.ingredientId in setOf("ing.fava_fresh", "ing.fava_dried") } }
        assertTrue(fava.size >= 3)
        assertTrue(fava.all { RecipeRules.Allergen.FAVA in RecipeRules.allergens(it, catalog) })
    }
}
