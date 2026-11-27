package ir.sofrehyar.core.common

/**
 * A date in the Solar Hijri (Jalali) calendar as used officially in Iran.
 *
 * Dates are stored everywhere as epochDay (days since 1970-01-01, the same value as
 * java.time.LocalDate.toEpochDay()). This class only converts and formats; it never
 * computes expiry dates or anything else on the user's behalf.
 *
 * The conversion is a port of the jalaali-js algorithm (Borkowski's leap-year breaks),
 * which matches the Iranian calendar for at least 1178–1633 AP. It is checked against an
 * independent library over every day of 1300–1500 AP in JalaliDateTest.
 */
data class JalaliDate(val year: Int, val month: Int, val day: Int) : Comparable<JalaliDate> {

    init {
        require(year in MIN_YEAR..MAX_YEAR) { "Jalali year out of supported range: $year" }
        require(month in 1..12) { "Jalali month must be 1..12: $month" }
        require(day in 1..monthLength(year, month)) { "Invalid day $day for $year/$month" }
    }

    fun toEpochDay(): Long {
        val r = jalCal(year)
        val jdn = gregorianToJdn(r.gy, 3, r.march) + (month - 1) * 31 - (month / 7) * (month - 7) + day - 1
        return jdn.toLong() - EPOCH_JDN
    }

    /** 0 = شنبه (Saturday) … 6 = جمعه (Friday). */
    val weekdayIndex: Int get() = weekdayIndexOf(toEpochDay())

    val weekdayName: String get() = WEEKDAY_NAMES[weekdayIndex]

    val monthName: String get() = MONTH_NAMES[month - 1]

    fun plusDays(days: Long): JalaliDate = fromEpochDay(toEpochDay() + days)

    /** «۶ آذر ۱۴۰۵» */
    fun formatShort(): String = PersianDigits.toPersian("$day $monthName $year")

    /** «جمعه ۶ آذر ۱۴۰۵» */
    fun formatLong(): String = "$weekdayName ${formatShort()}"

    /** «۱۴۰۵/۰۹/۰۶» */
    fun formatNumeric(): String =
        PersianDigits.toPersian("%04d/%02d/%02d".format(year, month, day))

    override fun compareTo(other: JalaliDate): Int = toEpochDay().compareTo(other.toEpochDay())

    override fun toString(): String = "%04d-%02d-%02d".format(year, month, day)

    companion object {
        const val MIN_YEAR = 1
        const val MAX_YEAR = 3177
        private const val EPOCH_JDN = 2440588L // Julian day number of 1970-01-01

        val MONTH_NAMES = listOf(
            "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
        )

        val WEEKDAY_NAMES = listOf("شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه")

        fun fromEpochDay(epochDay: Long): JalaliDate {
            val jdn = Math.toIntExact(epochDay + EPOCH_JDN)
            var jy = jdnToGregorianYear(jdn) - 621
            val r = jalCal(jy)
            val firstDayJdn = gregorianToJdn(r.gy, 3, r.march)
            var k = jdn - firstDayJdn
            if (k >= 0) {
                if (k <= 185) return JalaliDate(jy, 1 + k / 31, k % 31 + 1)
                k -= 186
            } else {
                jy -= 1
                k += 179
                if (r.leap == 1) k += 1
            }
            return JalaliDate(jy, 7 + k / 30, k % 30 + 1)
        }

        fun isLeapYear(year: Int): Boolean = jalCal(year).leap == 0

        fun monthLength(year: Int, month: Int): Int = when {
            month <= 6 -> 31
            month <= 11 -> 30
            isLeapYear(year) -> 30
            else -> 29
        }

        /** Returns null instead of throwing, for parsing user input. */
        fun ofOrNull(year: Int, month: Int, day: Int): JalaliDate? =
            if (year in MIN_YEAR..MAX_YEAR && month in 1..12 && day in 1..monthLength(year, month)) {
                JalaliDate(year, month, day)
            } else {
                null
            }

        fun weekdayIndexOf(epochDay: Long): Int {
            // 1970-01-01 was a Thursday (پنجشنبه = index 5 when Saturday is 0).
            return Math.floorMod(epochDay + 5, 7L).toInt()
        }

        private val BREAKS = intArrayOf(
            -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210,
            1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
        )

        private class JalCal(val leap: Int, val gy: Int, val march: Int)

        private fun jalCal(jy: Int): JalCal {
            require(jy >= BREAKS.first() && jy < BREAKS.last()) { "Jalali year out of range: $jy" }
            val gy = jy + 621
            var leapJ = -14
            var jp = BREAKS[0]
            var jump = 0
            for (i in 1 until BREAKS.size) {
                val jm = BREAKS[i]
                jump = jm - jp
                if (jy < jm) break
                leapJ += (jump / 33) * 8 + (jump % 33) / 4
                jp = jm
            }
            var n = jy - jp
            leapJ += (n / 33) * 8 + ((n % 33) + 3) / 4
            if (jump % 33 == 4 && jump - n == 4) leapJ += 1
            val leapG = gy / 4 - ((gy / 100 + 1) * 3) / 4 - 150
            val march = 20 + leapJ - leapG
            if (jump - n < 6) n = n - jump + ((jump + 4) / 33) * 33
            var leap = (((n + 1) % 33) - 1) % 4
            if (leap == -1) leap = 4
            return JalCal(leap, gy, march)
        }

        private fun gregorianToJdn(gy: Int, gm: Int, gd: Int): Int {
            var d = ((gy + (gm - 8) / 6 + 100100) * 1461) / 4 +
                (153 * ((gm + 9) % 12) + 2) / 5 + gd - 34840408
            d = d - (((gy + 100100 + (gm - 8) / 6) / 100) * 3) / 4 + 752
            return d
        }

        private fun jdnToGregorianYear(jdn: Int): Int {
            var j = 4 * jdn + 139361631
            j += (((4 * jdn + 183187720) / 146097) * 3 / 4) * 4 - 3908
            val i = ((j % 1461) / 4) * 5 + 308
            val gm = ((i / 153) % 12) + 1
            return j / 1461 - 100100 + (8 - gm) / 6
        }
    }
}
