package ir.sofrehyar.core.common

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JalaliDateTest {

    private data class Row(val year: Int, val nowruz: Long, val leap: Boolean)

    private fun reference(): List<Row> =
        javaClass.getResourceAsStream("/jalali_nowruz_1300_1500.csv")!!.bufferedReader().readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line -> line.split(',').let { Row(it[0].toInt(), it[1].toLong(), it[2] == "1") } }

    @Test
    fun nowruzAndLeapYearsMatchIndependentReference_1300to1500() {
        val rows = reference()
        assertEquals(201, rows.size)
        for (r in rows) {
            assertEquals(r.nowruz, JalaliDate(r.year, 1, 1).toEpochDay(), "Nowruz ${r.year}")
            assertEquals(r.leap, JalaliDate.isLeapYear(r.year), "leap ${r.year}")
        }
    }

    @Test
    fun everyDayRoundTrips_1300to1500() {
        val rows = reference()
        var expected = rows.first().nowruz
        for (r in rows) {
            assertEquals(r.nowruz, expected, "year ${r.year} should start right after the previous one")
            for (m in 1..12) {
                for (d in 1..JalaliDate.monthLength(r.year, m)) {
                    val date = JalaliDate.fromEpochDay(expected)
                    assertEquals(JalaliDate(r.year, m, d), date, "epochDay $expected")
                    assertEquals(expected, date.toEpochDay())
                    expected++
                }
            }
        }
    }

    @Test
    fun knownDates() {
        // 2026-11-27 (a Friday) is 6 Azar 1405.
        val today = JalaliDate.fromEpochDay(20_784)
        assertEquals(JalaliDate(1405, 9, 6), today)
        assertEquals("جمعه", today.weekdayName)
        assertEquals("جمعه ۶ آذر ۱۴۰۵", today.formatLong())
        assertEquals("۱۴۰۵/۰۹/۰۶", today.formatNumeric())
        // 1403 is leap: 30 Esfand 1403 = 2025-03-20; 1 Farvardin 1404 = 2025-03-21.
        assertEquals(20_167, JalaliDate(1403, 12, 30).toEpochDay())
        assertEquals(20_168, JalaliDate(1404, 1, 1).toEpochDay())
        // Day zero of the epoch, a Thursday.
        assertEquals(JalaliDate(1348, 10, 11), JalaliDate.fromEpochDay(0))
        assertEquals("پنجشنبه", JalaliDate.fromEpochDay(0).weekdayName)
    }

    @Test
    fun weekdaysAdvance() {
        val firstOfAzar = JalaliDate(1405, 9, 1) // 2026-11-22, a Sunday
        assertEquals("یکشنبه", firstOfAzar.weekdayName)
        assertEquals("دوشنبه", JalaliDate(1405, 9, 9).weekdayName)
        assertEquals("یکشنبه", JalaliDate(1405, 9, 8).weekdayName)
        assertEquals(0, JalaliDate(1405, 9, 7).weekdayIndex) // Saturday
    }

    @Test
    fun invalidDatesAreRejected() {
        assertNull(JalaliDate.ofOrNull(1404, 12, 30)) // 1404 is not leap
        assertNull(JalaliDate.ofOrNull(1405, 7, 31))
        assertNull(JalaliDate.ofOrNull(1405, 13, 1))
        assertNull(JalaliDate.ofOrNull(1405, 0, 1))
        assertNull(JalaliDate.ofOrNull(1405, 1, 0))
        assertFailsWith<IllegalArgumentException> { JalaliDate(1405, 2, 32) }
        assertTrue(JalaliDate.ofOrNull(1403, 12, 30) != null)
        assertFalse(JalaliDate.isLeapYear(1405))
    }

    @Test
    fun plusDaysCrossesYearEnd() {
        assertEquals(JalaliDate(1405, 1, 1), JalaliDate(1404, 12, 29).plusDays(1))
        assertEquals(JalaliDate(1404, 12, 29), JalaliDate(1405, 1, 1).plusDays(-1))
        // Leap year 1403: Esfand has 30 days.
        assertEquals(JalaliDate(1403, 12, 30), JalaliDate(1403, 12, 29).plusDays(1))
        assertEquals(JalaliDate(1404, 1, 1), JalaliDate(1403, 12, 30).plusDays(1))
    }
}
