package ir.sofrehyar.domain.cooking

import ir.sofrehyar.core.common.MeasureUnit
import ir.sofrehyar.domain.model.AmountType
import ir.sofrehyar.domain.model.RecipeIngredient
import ir.sofrehyar.domain.model.Scaling
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LargePotAmountsTest {
    @Test fun acceptsSupportedPersianAndEnglishCounts() {
        for (input in listOf("۵۰", "50", "۵0")) {
            assertEquals(50, LargePotAmounts.parseServings(input))
        }
        for (input in listOf("", "۱۹", "201", "-50", "۵٫۵")) {
            assertNull(LargePotAmounts.parseServings(input))
        }
    }

    @Test fun computesBothBoundsForTheExactRequestedCountWithoutWholeBatches() {
        val rice = RecipeIngredient(
            "ing.rice", AmountType.RANGE, quantity = 400.0, quantityMax = 500.0,
            unit = MeasureUnit.GRAM,
        )
        val (minimum, maximum) = assertNotNull(LargePotAmounts.estimate(rice, 4, 50))
        assertEquals(5000.0, minimum.amount)
        assertEquals(6250.0, maximum?.amount)
        assertNull(LargePotAmounts.estimate(rice.copy(scaling = Scaling.SUBLINEAR), 4, 50))
        assertNull(LargePotAmounts.estimate(rice.copy(ingredientId = "ing.dried_lime"), 4, 50))
    }
}
