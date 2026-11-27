package ir.sofrehyar.app.ui

import ir.sofrehyar.core.common.JalaliDate
import ir.sofrehyar.core.common.PersianDigits
import ir.sofrehyar.domain.inventory.ExpiryState
import ir.sofrehyar.domain.inventory.InventoryRow

/** Colour family of a status chip; every chip also carries words, never colour alone. */
enum class Tone { NEUTRAL, AMBER, RED }

data class ChipText(val text: String, val tone: Tone)

/** Plain-language wording for inventory rows. Pure functions, unit-tested. */
object Format {

    private fun fa(n: Long) = PersianDigits.toPersian(n)

    /** «فردا», «پس‌فردا», «۳ روز», or for expired items «تاریخش گذشته». */
    fun expiryChip(row: InventoryRow): ChipText? {
        val days = row.daysToExpiry ?: return null
        return when (row.expiry) {
            ExpiryState.EXPIRED -> ChipText("تاریخش گذشته", Tone.RED)
            ExpiryState.LAST_DAY -> ChipText("امروز روز آخر است", Tone.AMBER)
            ExpiryState.SOON -> ChipText(daysAhead(days), Tone.AMBER)
            ExpiryState.WATCH, ExpiryState.FINE -> ChipText(daysAhead(days), Tone.NEUTRAL)
            ExpiryState.NO_DATE -> null
        }
    }

    fun daysAhead(days: Long): String = when (days) {
        1L -> "فردا"
        2L -> "پس‌فردا"
        else -> "${fa(days)} روز مانده"
    }

    /** Used on the expiring screen: «از دیروز», «از ۴ روز پیش». */
    fun expiredSince(daysToExpiry: Long): String = when (val ago = -daysToExpiry) {
        1L -> "از دیروز"
        else -> "از ${fa(ago)} روز پیش"
    }

    fun daysAgo(days: Long): String = when {
        days <= 0 -> "امروز"
        days == 1L -> "دیروز"
        else -> "${fa(days)} روز پیش"
    }

    /** «۵۰۰ گرم · یخچال · باز شده از ۳ روز پیش». */
    fun subtitle(row: InventoryRow): String {
        val parts = mutableListOf<String>()
        parts += row.item.quantity?.format() ?: "مقدار ثبت نشده"
        parts += row.item.storage.faName
        row.daysSinceOpened?.let { parts += if (it == 0L) "امروز باز شده" else "باز شده از ${daysAgo(it)}" }
        if (row.item.expiryEpochDay == null && !row.needsDateReminder && row.daysSinceOpened == null) {
            parts += "بدون تاریخ انقضا"
        }
        return parts.joinToString(" · ")
    }

    const val DATE_REMINDER = "تاریخ ثبت نشده؛ وضعیت را بررسی کنید"

    fun date(epochDay: Long): String = JalaliDate.fromEpochDay(epochDay).formatLong()

    fun count(n: Int): String = PersianDigits.toPersian(n)
}
