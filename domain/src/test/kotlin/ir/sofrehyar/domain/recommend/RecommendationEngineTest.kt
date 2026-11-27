package ir.sofrehyar.domain.recommend

import ir.sofrehyar.core.common.Dimension
import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.core.common.MeasureUnit.GRAM
import ir.sofrehyar.core.common.MeasureUnit.PIECE
import ir.sofrehyar.core.common.MeasureUnit.TABLESPOON
import ir.sofrehyar.core.common.Quantity
import ir.sofrehyar.core.common.UnitBridge
import ir.sofrehyar.domain.model.AmountType
import ir.sofrehyar.domain.model.Ingredient
import ir.sofrehyar.domain.model.IngredientRef
import ir.sofrehyar.domain.model.IngredientRole.MAIN
import ir.sofrehyar.domain.model.IngredientRole.SUPPORTING
import ir.sofrehyar.domain.model.InventoryItem
import ir.sofrehyar.domain.model.Recipe
import ir.sofrehyar.domain.model.RecipeIngredient
import ir.sofrehyar.domain.model.RecipeStep
import ir.sofrehyar.domain.model.Scaling
import ir.sofrehyar.domain.model.StorageType
import ir.sofrehyar.domain.model.Substitution
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The worked example of the phase 1 report (section 6) as an automated test, plus the rules
 * around it. Amounts are the report's illustrative ones, not the shipped recipes.
 */
class RecommendationEngineTest {

    private val today = 20_784L

    private fun ing(id: String, name: String, dim: Dimension, bridge: UnitBridge = UnitBridge.NONE, parent: String? = null, group: Boolean = false) =
        Ingredient(id, name, "cat.x", dim, parentId = parent, bridge = bridge, isGroup = group)

    private val catalog = listOf(
        ing("ing.chicken_breast", "سینه مرغ", Dimension.MASS),
        ing("ing.potato", "سیب‌زمینی", Dimension.COUNT, UnitBridge(gramsPerPiece = 200.0)),
        ing("ing.onion", "پیاز", Dimension.COUNT, UnitBridge(gramsPerPiece = 150.0)),
        ing("ing.tomato_paste", "رب گوجه‌فرنگی", Dimension.MASS, UnitBridge(gramsPerMl = 1.1)),
        ing("ing.yogurt", "ماست", Dimension.MASS),
        ing("ing.egg", "تخم‌مرغ", Dimension.COUNT, UnitBridge(gramsPerPiece = 50.0)),
        ing("ing.tomato", "گوجه‌فرنگی", Dimension.COUNT),
        ing("ing.rice", "برنج", Dimension.MASS),
        ing("ing.spinach", "اسفناج", Dimension.MASS),
        ing("ing.salt", "نمک", Dimension.MASS),
        ing("ing.black_pepper", "فلفل سیاه", Dimension.MASS),
        ing("ing.turmeric", "زردچوبه", Dimension.MASS),
        ing("ing.vegetable_oil", "روغن مایع", Dimension.VOLUME),
        ing("ing.water", "آب", Dimension.VOLUME),
        ing("grp.stew_meat", "گوشت خورشتی", Dimension.MASS, group = true),
        ing("ing.beef_stew", "گوشت گوساله خورشتی", Dimension.MASS, parent = "grp.stew_meat"),
        ing("ing.lamb_stew", "گوشت گوسفندی خورشتی", Dimension.MASS, parent = "grp.stew_meat"),
        ing("ing.ghormeh_herbs", "سبزی قورمه", Dimension.MASS),
        ing("ing.dried_fenugreek", "شنبلیله خشک", Dimension.MASS),
    ).associateBy { it.id }

    private val staples = setOf("ing.salt", "ing.black_pepper", "ing.turmeric", "ing.vegetable_oil", "ing.water")

    private fun line(id: String, q: Double?, unit: MeasureUnit?, role: ir.sofrehyar.domain.model.IngredientRole = SUPPORTING, scaling: Scaling = Scaling.LINEAR, type: AmountType = AmountType.EXACT, optional: Boolean = false) =
        RecipeIngredient(id, if (q == null) AmountType.TO_TASTE else type, q, null, unit, scaling, optional, role)

    private fun recipe(id: String, name: String, servings: Int, prep: Int, cook: Int, passive: Int = 0, advance: Int = 0, type: String = "خوراک", vararg lines: RecipeIngredient) =
        Recipe(id, name, "", servings, prep, cook, passive, advance, dishType = type, ingredients = lines.toList(), steps = listOf(RecipeStep("…")))

    private val kuku = recipe(
        "r.kuku", "کوکو سیب‌زمینی", 4, 15, 25, type = "کوکو",
        lines = arrayOf(line("ing.potato", 500.0, GRAM, MAIN), line("ing.egg", 4.0, PIECE, MAIN), line("ing.salt", null, null), line("ing.vegetable_oil", 3.0, TABLESPOON, scaling = Scaling.FIXED)),
    )
    private val stew = recipe(
        "r.stew", "خوراک مرغ و سیب‌زمینی", 4, 15, 35,
        lines = arrayOf(
            line("ing.chicken_breast", 700.0, GRAM, MAIN), line("ing.potato", 3.0, PIECE, MAIN),
            line("ing.onion", 1.0, PIECE), line("ing.tomato_paste", 2.0, TABLESPOON), line("ing.turmeric", null, null),
        ),
    )
    private val omelette = recipe(
        "r.omelette", "املت گوجه‌فرنگی", 2, 5, 15,
        lines = arrayOf(line("ing.egg", 4.0, PIECE, MAIN), line("ing.tomato", 3.0, PIECE, MAIN), line("ing.vegetable_oil", 2.0, TABLESPOON, scaling = Scaling.FIXED)),
    )
    private val estamboli = recipe(
        "r.estamboli", "استانبولی پلو", 4, 15, 45, passive = 30, type = "پلو",
        lines = arrayOf(line("ing.rice", 400.0, GRAM, MAIN), line("ing.potato", 2.0, PIECE, MAIN), line("ing.tomato_paste", 3.0, TABLESPOON, MAIN), line("ing.onion", 1.0, PIECE)),
    )
    private val borani = recipe(
        "r.borani", "بورانی اسفناج", 4, 10, 15, type = "پیش‌غذا",
        lines = arrayOf(line("ing.spinach", 500.0, GRAM, MAIN), line("ing.yogurt", 500.0, GRAM, MAIN)),
    )
    private val recipes = listOf(kuku, stew, omelette, estamboli, borani)

    private var nextId = 1L
    private fun item(id: String, q: Quantity?, expiryIn: Long? = null, storage: StorageType = StorageType.FRIDGE, confirmedAgo: Long = 0) =
        InventoryItem(
            id = nextId++, ref = IngredientRef.Catalog(id), quantity = q, storage = storage,
            expiryEpochDay = expiryIn?.let { today + it }, lastConfirmedEpochDay = today - confirmedAgo,
            createdAtMillis = 0, updatedAtMillis = 0,
        )

    /** The report's inventory: chicken expiring the day after tomorrow, yogurt expired yesterday. */
    private fun inventory(chickenStorage: StorageType = StorageType.FRIDGE, pasteGrams: Double? = null) = listOf(
        item("ing.chicken_breast", Quantity(800.0, GRAM), expiryIn = 2, storage = chickenStorage),
        item("ing.potato", Quantity(1.0, MeasureUnit.KILOGRAM), storage = StorageType.PANTRY),
        item("ing.onion", Quantity(4.0, PIECE), storage = StorageType.PANTRY),
        item("ing.tomato_paste", pasteGrams?.let { Quantity(it, GRAM) }, storage = StorageType.PANTRY),
        item("ing.yogurt", Quantity(500.0, GRAM), expiryIn = -1),
        item("ing.egg", Quantity(6.0, PIECE)),
        item("ing.tomato", Quantity(5.0, PIECE)),
        item("ing.rice", Quantity(2.0, MeasureUnit.KILOGRAM), storage = StorageType.PANTRY),
    )

    private val engine = RecommendationEngine(catalog)
    private val settings = EngineSettings(servings = 4, maxMinutes = 45, staples = staples)

    @Test
    fun reportExampleProducesTheDocumentedOrderStatusesAndScores() {
        val r = engine.recommend(recipes, inventory(), settings, emptyList(), today)
        assertEquals(listOf("کوکو سیب‌زمینی", "خوراک مرغ و سیب‌زمینی", "املت گوجه‌فرنگی"), r.main.map { it.recipe.nameFa })

        val (kukuS, stewS, omeletteS) = r.main
        assertEquals(RecipeStatus.READY, kukuS.status); assertEquals(100, kukuS.score)
        assertEquals(RecipeStatus.PROBABLY, stewS.status); assertEquals(102, stewS.score) // +15 chicken, −3 paste, −10 time
        assertEquals(RecipeStatus.PARTIAL, omeletteS.status); assertEquals(70, omeletteS.score) // two MAIN shortages
        assertTrue("از سینه مرغ نزدیک انقضا استفاده می‌کند" in stewS.reasons)
        assertEquals(listOf("سینه مرغ"), stewS.usesExpiring)
        assertTrue("مقدار رب گوجه‌فرنگی را بررسی کنید" in stewS.reasons)
        assertTrue("۵ دقیقه بیشتر از وقت شما" in stewS.reasons)
        // Fixed order: unknown amounts, then the expiring bonus, then time.
        assertEquals(
            listOf("مقدار رب گوجه‌فرنگی را بررسی کنید", "از سینه مرغ نزدیک انقضا استفاده می‌کند", "۵ دقیقه بیشتر از وقت شما"),
            stewS.reasons,
        )
        assertEquals("فقط ۲ عدد تخم‌مرغ و ۱ عدد گوجه‌فرنگی کم دارید", omeletteS.reasons.first())

        val estamboliS = r.excluded.single()
        assertEquals("استانبولی پلو", estamboliS.recipe.nameFa)
        assertEquals(Exclusion.TOO_LONG, estamboliS.exclusion)

        val boraniS = r.unsuitable.single()
        assertEquals("بورانی اسفناج", boraniS.recipe.nameFa)
        // Expired yogurt is not counted at all: missing, like the spinach.
        assertEquals(listOf(LineStatus.Missing, LineStatus.Missing), boraniS.lines.map { it.status })
        assertTrue(boraniS.reasons.first().endsWith("در موجودی ثبت نشده"), boraniS.reasons.toString())
    }

    @Test
    fun recordingThePasteAmountMakesTheStewReadyAndFirst() {
        val r = engine.recommend(recipes, inventory(pasteGrams = 200.0), settings, emptyList(), today)
        val first = r.main.first()
        assertEquals("خوراک مرغ و سیب‌زمینی", first.recipe.nameFa)
        assertEquals(RecipeStatus.READY, first.status)
        assertEquals(105, first.score)
    }

    @Test
    fun frozenChickenGetsNoExpiryBonusAndNeedsThawing() {
        val r = engine.recommend(recipes, inventory(chickenStorage = StorageType.FREEZER), settings, emptyList(), today)
        val stewS = r.excluded.single { it.recipe.id == "r.stew" }
        assertEquals(Exclusion.NEEDS_THAWING, stewS.exclusion)
        assertEquals(87, stewS.score) // no +15
        assertTrue(stewS.needsThawing)
    }

    @Test
    fun threeServingsMakeTheOmeletteReady() {
        val s = engine.evaluate(omelette, 3, inventory(), settings, emptyList(), today)
        assertEquals(RecipeStatus.READY, s.status)
        val needs = s.lines.associate { it.ingredient.ingredientId to it.need }
        assertEquals(Quantity(6.0, PIECE), needs["ing.egg"])
        assertEquals(Quantity(5.0, PIECE), needs["ing.tomato"], "4.5 tomatoes round up to 5")
        assertEquals(Quantity(2.0, TABLESPOON), needs["ing.vegetable_oil"], "fixed amounts do not scale")
    }

    @Test
    fun withoutATimeLimitNothingIsExcludedForTime() {
        val r = engine.recommend(recipes, inventory(), settings.copy(maxMinutes = null), emptyList(), today)
        assertTrue(r.excluded.isEmpty())
        assertTrue(r.main.any { it.recipe.id == "r.estamboli" })
        assertEquals(112, r.main.first { it.recipe.id == "r.stew" }.score) // no time penalty
    }

    @Test
    fun staleQuantitiesCountAsUnknown() {
        val inv = inventory(pasteGrams = 200.0).map {
            if ((it.ref as IngredientRef.Catalog).ingredientId == "ing.egg") it.copy(lastConfirmedEpochDay = today - 30) else it
        }
        val s = engine.evaluate(kuku, 4, inv, settings, emptyList(), today)
        assertEquals(RecipeStatus.PROBABLY, s.status)
        assertEquals(listOf("ing.egg"), s.unknownLines.map { it.ingredient.ingredientId })
    }

    @Test
    fun groupsMatchAnyMemberAndExcludedIngredientsDropTheRecipe() {
        val ghormeh = recipe(
            "r.ghormeh", "قورمه سبزی", 4, 20, 120, type = "خورش",
            lines = arrayOf(line("grp.stew_meat", 400.0, GRAM, MAIN), line("ing.ghormeh_herbs", 300.0, GRAM, MAIN)),
        )
        val inv = listOf(item("ing.lamb_stew", Quantity(500.0, GRAM)), item("ing.ghormeh_herbs", Quantity(300.0, GRAM)))
        val s = engine.evaluate(ghormeh, 4, inv, settings.copy(maxMinutes = null), emptyList(), today)
        assertEquals(RecipeStatus.READY, s.status)
        val excludedLamb = engine.recommend(listOf(ghormeh), inv, settings.copy(excluded = setOf("grp.stew_meat")), emptyList(), today)
        assertTrue(excludedLamb.main.isEmpty() && excludedLamb.excluded.isEmpty() && excludedLamb.unsuitable.isEmpty())
    }

    @Test
    fun substitutionAppliesOnlyForItsDishTypeAndCostsFivePoints() {
        val ghormeh = recipe(
            "r.ghormeh", "قورمه سبزی", 4, 20, 120, type = "خورش",
            lines = arrayOf(line("ing.ghormeh_herbs", 300.0, GRAM, MAIN), line("ing.lamb_stew", 400.0, GRAM, MAIN)),
        )
        val rule = Substitution("ing.lamb_stew", "ing.beef_stew", dishType = "خورش", effectNote = "طعم کمی ملایم‌تر")
        val inv = listOf(item("ing.beef_stew", Quantity(500.0, GRAM)), item("ing.ghormeh_herbs", Quantity(300.0, GRAM)))
        val withRule = RecommendationEngine(catalog, listOf(rule)).evaluate(ghormeh, 4, inv, settings.copy(maxMinutes = null), emptyList(), today)
        assertEquals(RecipeStatus.READY, withRule.status)
        assertEquals(95, withRule.score)
        assertIs<LineStatus.Substituted>(withRule.lines.single { it.ingredient.ingredientId == "ing.lamb_stew" }.status)
        val otherType = RecommendationEngine(catalog, listOf(rule.copy(dishType = "کباب"))).evaluate(ghormeh, 4, inv, settings, emptyList(), today)
        // Without an applicable rule the lamb is simply missing, and a missing MAIN makes it unsuitable.
        assertEquals(RecipeStatus.UNSUITABLE, otherType.status)
    }

    @Test
    fun cookedThisWeekAndPreferredTypeAdjustTheScore() {
        val history = listOf(CookRecord("r.kuku", today - 3))
        val s = engine.evaluate(kuku, 4, inventory(), settings.copy(preferredDishTypes = setOf("کوکو")), history, today)
        assertEquals(95, s.score) // 100 − 10 + 5
        assertTrue("این هفته پخته‌اید" in s.reasons)
        assertEquals(100, engine.evaluate(kuku, 4, inventory(), settings, listOf(CookRecord("r.kuku", today - 8)), today).score)
    }

    @Test
    fun optionalIngredientsNeverChangeTheStatus() {
        val r = kuku.copy(ingredients = kuku.ingredients + line("ing.spinach", 100.0, GRAM, optional = true))
        val s = engine.evaluate(r, 4, inventory(), settings, emptyList(), today)
        assertEquals(RecipeStatus.READY, s.status)
        assertEquals(LineStatus.Optional, s.lines.last().status)
    }

    @Test
    fun emptyInventorySuggestsNothingButAccountsForEveryRecipe() {
        val r = engine.recommend(recipes, emptyList(), settings, emptyList(), today)
        assertTrue(r.main.isEmpty())
        assertNull(r.main.firstOrNull())
        assertEquals(recipes.size, r.unsuitable.size + r.excluded.size)
    }

    @Test
    fun persianListJoinsWithCommasAndVa() {
        assertEquals("الف", RecommendationEngine.persianList(listOf("الف")))
        assertEquals("الف و ب", RecommendationEngine.persianList(listOf("الف", "ب")))
        assertEquals("الف، ب و ج", RecommendationEngine.persianList(listOf("الف", "ب", "ج")))
    }

    @Test
    fun homeListKeepsVarietyWithinEachStatusGroup() {
        fun sug(id: String, type: String, score: Int, status: RecipeStatus = RecipeStatus.READY) = Suggestion(
            recipe(id, id, 4, 10, 10, type = type, lines = arrayOf(line("ing.egg", 1.0, PIECE, MAIN))),
            4, status, score, emptyList(), emptyList(),
        )
        val list = listOf(
            sug("k1", "کوکو", 110), sug("k2", "کوکو", 109), sug("k3", "کوکو", 108), sug("p1", "پلو", 100),
            sug("x1", "خورش", 90, RecipeStatus.PARTIAL), sug("x2", "کوکو", 80, RecipeStatus.PARTIAL),
        )
        val out = engine.diversify(list).map { it.recipe.id }
        assertEquals(listOf("k1", "k2", "p1", "k3", "x1", "x2"), out)
    }
}
