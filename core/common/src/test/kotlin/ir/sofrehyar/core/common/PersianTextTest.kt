package ir.sofrehyar.core.common

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PersianTextTest {

    @Test
    fun keyUnifiesArabicLettersSpacingAndDiacritics() {
        assertEquals("کشک بادمجان", PersianText.key("كشك  بادمجان"))
        assertEquals("سیب زمینی", PersianText.key("سیب‌زمینی"))
        assertEquals("سیب زمینی", PersianText.key(" سیب - زمینی "))
        assertEquals("مرغ", PersianText.key("مُرغ"))
        assertEquals("ابگوشت", PersianText.key("آبگوشت"))
        assertEquals("پنیر 2", PersianText.key("پنیر ۲"))
        assertEquals("خامه", PersianText.key("خامـــه"))
        assertEquals("", PersianText.key("   "))
    }

    @Test
    fun compactKeyIgnoresSpaces() {
        assertEquals(PersianText.compactKey("سیب زمینی"), PersianText.compactKey("سیبزمینی"))
        assertEquals(PersianText.compactKey("سیب‌زمینی"), PersianText.compactKey("سیب زمینی"))
    }

    @Test
    fun matchScoreRanksExactPrefixWordAndCompact() {
        val target = PersianText.key("سیب‌زمینی")
        assertEquals(100, PersianText.matchScore("سیب زمینی", target))
        assertEquals(80, PersianText.matchScore("سیب", target))
        assertEquals(60, PersianText.matchScore("زمی", target))
        assertEquals(50, PersianText.matchScore("سیبزم", target))
        assertEquals(0, PersianText.matchScore("گوجه", target))
        assertEquals(0, PersianText.matchScore("", target))
        // «سینه مرغ» found by typing «مرغ»
        assertEquals(60, PersianText.matchScore("مرغ", PersianText.key("سینه مرغ")))
        // Arabic keyboard input still finds it
        assertEquals(100, PersianText.matchScore("كشك", PersianText.key("کشک")))
    }

    @Test
    fun digitsConvertBothWays() {
        assertEquals("۱۲۳", PersianDigits.toPersian(123))
        assertEquals("۱٫۵ کیلو", PersianDigits.toPersian("1.5 کیلو"))
        assertEquals("نسخه ۱.", PersianDigits.toPersian("نسخه 1."))
        assertEquals("2025", PersianDigits.toLatin("۲۰۲۵"))
        assertEquals("45", PersianDigits.toLatin("٤٥"))
    }

    @Test
    fun parseAmountAcceptsPersianInputAndRejectsJunk() {
        assertEquals(1.5, PersianDigits.parseAmount("۱٫۵"))
        assertEquals(1.5, PersianDigits.parseAmount("1/5"))
        assertEquals(2.5, PersianDigits.parseAmount("2,5"))
        assertEquals(500.0, PersianDigits.parseAmount(" ۵۰۰ "))
        assertEquals(0.0, PersianDigits.parseAmount("0"))
        assertNull(PersianDigits.parseAmount(""))
        assertNull(PersianDigits.parseAmount("-2"))
        assertNull(PersianDigits.parseAmount("۲ کیلو"))
        assertNull(PersianDigits.parseAmount("1.2.3"))
        assertNull(PersianDigits.parseAmount("."))
    }

    /** Table test: each pair must sort left before right. */
    @Test
    fun sortOrderTable() {
        val pairs = listOf(
            "آب" to "اب‌گوشت", // آ before ا
            "ب" to "پ", "ج" to "چ", "ز" to "ژ", "ک" to "گ", "و" to "ه", "ه" to "ی",
            "سیب" to "سیب زمینی", // shorter prefix first
            "سیب زمینی" to "سیبیل", // a word break sorts before letters
            "پنیر ۲" to "پنیر ۳", // Persian digits in order
            "۹" to "الف", // digits before letters
            "الف" to "zebra", // Persian before Latin
        )
        for ((a, b) in pairs) {
            assertTrue(PersianCollation.sortKey(a) < PersianCollation.sortKey(b), "«$a» should sort before «$b»")
        }
        val equal = listOf("سیب‌زمینی" to "سیب زمینی", "ماهي" to "ماهی", "كره" to "کره", "پنیر ۲" to "پنیر 2")
        for ((a, b) in equal) assertEquals(PersianCollation.sortKey(a), PersianCollation.sortKey(b), "«$a» = «$b»")
    }

    @Test
    fun persianAlphabeticalOrder() {
        val words = listOf("گوجه‌فرنگی", "کشمش", "یخ", "پیاز", "آب", "برنج", "ژله", "چای", "ادویه", "زعفران", "سیب", "سیب‌زمینی")
        val sorted = words.sortedWith(PersianCollation.comparator)
        assertEquals(
            listOf("آب", "ادویه", "برنج", "پیاز", "چای", "زعفران", "ژله", "سیب", "سیب‌زمینی", "کشمش", "گوجه‌فرنگی", "یخ"),
            sorted,
        )
        // Arabic-keyboard spelling sorts with the Persian letters, not after them.
        assertTrue(PersianCollation.sortKey("كره") < PersianCollation.sortKey("گردو"))
        assertTrue(PersianCollation.sortKey("ماست") < PersianCollation.sortKey("ماست موسیر"))
    }
}
