package ir.sofrehyar.core.common

import kotlin.math.abs
import kotlin.math.roundToLong

enum class Dimension { MASS, VOLUME, COUNT }

/**
 * Units the app understands. [toBase] converts to grams (MASS), millilitres (VOLUME) or
 * pieces (COUNT). Kitchen measures use the common Iranian conventions; the cup is the
 * 240 ml «پیمانه» used in Persian recipe books. Content uses [code] in JSON.
 */
enum class MeasureUnit(val code: String, val dimension: Dimension, val toBase: Double, val faName: String) {
    GRAM("g", Dimension.MASS, 1.0, "گرم"),
    KILOGRAM("kg", Dimension.MASS, 1000.0, "کیلوگرم"),
    MILLILITER("ml", Dimension.VOLUME, 1.0, "میلی‌لیتر"),
    LITER("l", Dimension.VOLUME, 1000.0, "لیتر"),
    TEASPOON("tsp", Dimension.VOLUME, 5.0, "قاشق چای‌خوری"),
    TABLESPOON("tbsp", Dimension.VOLUME, 15.0, "قاشق غذاخوری"),
    CUP("cup", Dimension.VOLUME, 240.0, "پیمانه"),
    PIECE("pc", Dimension.COUNT, 1.0, "عدد"),
    ;

    companion object {
        fun fromCode(code: String): MeasureUnit? = entries.firstOrNull { it.code == code }
        fun forDimension(d: Dimension): List<MeasureUnit> = entries.filter { it.dimension == d }
    }
}

/** Per-ingredient bridges between dimensions; null when no honest figure exists. */
data class UnitBridge(val gramsPerPiece: Double? = null, val gramsPerMl: Double? = null) {
    companion object {
        val NONE = UnitBridge()
    }
}

/**
 * A non-negative amount in a specific unit. Quantities are optional throughout the app:
 * an inventory item without a quantity is «نامشخص», never zero.
 */
data class Quantity(val amount: Double, val unit: MeasureUnit) {
    init {
        require(amount.isFinite() && amount >= 0.0) { "Quantity must be finite and non-negative: $amount" }
    }

    val dimension: Dimension get() = unit.dimension

    val baseAmount: Double get() = amount * unit.toBase

    /** Converts to [target], crossing dimensions only through [bridge]; null if impossible. */
    fun convertTo(target: MeasureUnit, bridge: UnitBridge = UnitBridge.NONE): Quantity? {
        if (target == unit) return this
        val base = toBaseIn(target.dimension, bridge) ?: return null
        return Quantity(base / target.toBase, target)
    }

    /** This quantity expressed in the base unit of [dimension], or null. */
    fun toBaseIn(dimension: Dimension, bridge: UnitBridge = UnitBridge.NONE): Double? {
        if (dimension == unit.dimension) return baseAmount
        val grams: Double = when (unit.dimension) {
            Dimension.MASS -> baseAmount
            Dimension.VOLUME -> bridge.gramsPerMl?.let { baseAmount * it } ?: return null
            Dimension.COUNT -> bridge.gramsPerPiece?.let { baseAmount * it } ?: return null
        }
        return when (dimension) {
            Dimension.MASS -> grams
            Dimension.VOLUME -> bridge.gramsPerMl?.takeIf { it > 0 }?.let { grams / it }
            Dimension.COUNT -> bridge.gramsPerPiece?.takeIf { it > 0 }?.let { grams / it }
        }
    }

    operator fun plus(other: Quantity): Quantity {
        require(other.dimension == dimension) { "Cannot add $other to $this" }
        return Quantity((baseAmount + other.baseAmount) / unit.toBase, unit)
    }

    /** Subtraction that floors at zero, used when cooking consumes more than recorded. */
    fun minusClamped(other: Quantity): Quantity {
        require(other.dimension == dimension) { "Cannot subtract $other from $this" }
        val left = baseAmount - other.baseAmount
        return Quantity(if (left < EPSILON) 0.0 else left / unit.toBase, unit)
    }

    fun isZero(): Boolean = baseAmount < EPSILON

    /**
     * «۱٫۵ کیلوگرم», «۳ عدد», «۲۵۰ گرم». Less than one kilogram or litre is shown in grams or
     * millilitres, and a positive amount never displays as zero.
     */
    fun format(): String {
        val shown = when {
            unit == MeasureUnit.KILOGRAM && amount > 0 && amount < 1 -> Quantity(amount * 1000, MeasureUnit.GRAM)
            unit == MeasureUnit.LITER && amount > 0 && amount < 1 -> Quantity(amount * 1000, MeasureUnit.MILLILITER)
            else -> this
        }
        if (shown.amount > 0 && shown.amount < 0.005) return "کمتر از ${formatAmount(0.01)} ${shown.unit.faName}"
        return "${formatAmount(shown.amount)} ${shown.unit.faName}"
    }

    companion object {
        const val EPSILON = 1e-9

        fun formatAmount(value: Double): String {
            val rounded = (value * 100).roundToLong() / 100.0
            val text = if (abs(rounded - rounded.roundToLong()) < EPSILON) {
                rounded.roundToLong().toString()
            } else {
                rounded.toString().trimEnd('0').trimEnd('.')
            }
            return PersianDigits.toPersian(text)
        }
    }
}
