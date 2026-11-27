package ir.sofrehyar.core.common

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuantityTest {

    @Test
    fun convertsWithinDimension() {
        assertEquals(Quantity(1500.0, MeasureUnit.GRAM), Quantity(1.5, MeasureUnit.KILOGRAM).convertTo(MeasureUnit.GRAM))
        assertEquals(3.0, Quantity(45.0, MeasureUnit.MILLILITER).convertTo(MeasureUnit.TABLESPOON)!!.amount, 1e-9)
        assertEquals(0.5, Quantity(120.0, MeasureUnit.MILLILITER).convertTo(MeasureUnit.CUP)!!.amount, 1e-9)
    }

    @Test
    fun crossesDimensionsOnlyWithABridge() {
        val eggs = Quantity(6.0, MeasureUnit.PIECE)
        assertNull(eggs.convertTo(MeasureUnit.GRAM))
        assertEquals(300.0, eggs.convertTo(MeasureUnit.GRAM, UnitBridge(gramsPerPiece = 50.0))!!.amount, 1e-9)
        val oil = Quantity(1.0, MeasureUnit.LITER)
        assertEquals(920.0, oil.toBaseIn(Dimension.MASS, UnitBridge(gramsPerMl = 0.92))!!, 1e-9)
        assertNull(oil.toBaseIn(Dimension.COUNT, UnitBridge(gramsPerMl = 0.92)))
    }

    @Test
    fun rejectsNegativeAndNonFinite() {
        assertFailsWith<IllegalArgumentException> { Quantity(-1.0, MeasureUnit.GRAM) }
        assertFailsWith<IllegalArgumentException> { Quantity(Double.NaN, MeasureUnit.GRAM) }
        assertFailsWith<IllegalArgumentException> { Quantity(Double.POSITIVE_INFINITY, MeasureUnit.GRAM) }
    }

    @Test
    fun arithmeticKeepsTheLeftUnitAndFloorsAtZero() {
        val sum = Quantity(1.0, MeasureUnit.KILOGRAM) + Quantity(250.0, MeasureUnit.GRAM)
        assertEquals(Quantity(1.25, MeasureUnit.KILOGRAM), sum)
        val left = Quantity(200.0, MeasureUnit.GRAM).minusClamped(Quantity(1.0, MeasureUnit.KILOGRAM))
        assertTrue(left.isZero())
        assertFailsWith<IllegalArgumentException> { Quantity(1.0, MeasureUnit.GRAM) + Quantity(1.0, MeasureUnit.PIECE) }
    }

    @Test
    fun formatsInPersian() {
        assertEquals("۱٫۵ کیلوگرم", Quantity(1.5, MeasureUnit.KILOGRAM).format())
        assertEquals("۳ عدد", Quantity(3.0, MeasureUnit.PIECE).format())
        assertEquals("۰٫۳۳ پیمانه", Quantity(1.0 / 3, MeasureUnit.CUP).format())
        assertEquals("۳ گرم", Quantity(0.003, MeasureUnit.KILOGRAM).format())
        assertEquals("۲۵۰ میلی‌لیتر", Quantity(0.25, MeasureUnit.LITER).format())
        assertEquals("کمتر از ۰٫۰۱ گرم", Quantity(0.001, MeasureUnit.GRAM).format())
        assertEquals("۰ گرم", Quantity(0.0, MeasureUnit.GRAM).format())
    }

    @Test
    fun unitCodesRoundTrip() {
        for (u in MeasureUnit.entries) assertEquals(u, MeasureUnit.fromCode(u.code))
        assertNull(MeasureUnit.fromCode("bag"))
    }
}
