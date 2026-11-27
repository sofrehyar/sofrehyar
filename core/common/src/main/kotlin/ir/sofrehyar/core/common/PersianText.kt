package ir.sofrehyar.core.common

object PersianDigits {
    private const val PERSIAN = "۰۱۲۳۴۵۶۷۸۹"
    private const val ARABIC = "٠١٢٣٤٥٦٧٨٩"

    /** Latin and Arabic-Indic digits → Persian digits; the decimal point becomes «٫». */
    fun toPersian(text: String): String = buildString(text.length) {
        for (i in text.indices) {
            val c = text[i]
            when {
                c in '0'..'9' -> append(PERSIAN[c - '0'])
                c in '٠'..'٩' -> append(PERSIAN[c - '٠'])
                c == '.' && i > 0 && i < text.length - 1 && text[i - 1].isDigit() && text[i + 1].isDigit() -> append('٫')
                else -> append(c)
            }
        }
    }

    fun toPersian(number: Int): String = toPersian(number.toString())
    fun toPersian(number: Long): String = toPersian(number.toString())

    /** Persian and Arabic-Indic digits → ASCII; «٫» and «،» used as decimal separators → «.». */
    fun toLatin(text: String): String = buildString(text.length) {
        for (c in text) {
            val p = PERSIAN.indexOf(c)
            val a = ARABIC.indexOf(c)
            when {
                p >= 0 -> append('0' + p)
                a >= 0 -> append('0' + a)
                c == '٫' -> append('.')
                else -> append(c)
            }
        }
    }

    /**
     * Parses a user-typed amount such as «۱٫۵», «1.5», «۱/۵» or «2,5». Returns null for
     * anything that is not a plain non-negative decimal; callers decide what zero means.
     */
    fun parseAmount(input: String): Double? {
        val s = toLatin(input.trim()).replace('/', '.').replace(',', '.').replace('،', '.')
        if (s.isEmpty() || s.count { it == '.' } > 1) return null
        if (!s.all { it.isDigit() || it == '.' }) return null
        if (s == ".") return null
        return s.toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}

/**
 * Normalisation for search keys. Every searchable name (ingredient, alias, recipe, custom item)
 * is stored with [key] precomputed, and every query goes through the same function, so
 * «كشك بادمجان», «کشک‌بادمجان» and «کشک بادمجان» all meet in the middle.
 */
object PersianText {

    private val CHAR_MAP = mapOf(
        'ي' to 'ی', 'ى' to 'ی', 'ئ' to 'ی',
        'ك' to 'ک',
        'ة' to 'ه', 'ۀ' to 'ه',
        'أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا',
        'ؤ' to 'و',
    )

    private fun isRemovable(c: Char): Boolean =
        c in 'ً'..'ٟ' || // harakat, tanwin, shadda, sukun …
            c == 'ٰ' || // superscript alef
            c == 'ـ' || // tatweel
            c == '‏' || c == '‎' || // RLM / LRM
            c == 'ء'

    private fun isSeparator(c: Char): Boolean =
        c.isWhitespace() || c == '‌' || c == '‍' || c == '-' || c == '_' ||
            c == '،' || c == ',' || c == '.' || c == '(' || c == ')' || c == '/' || c == '«' || c == '»'

    /** Lower-cased, unified letters and digits, words separated by single spaces. */
    fun key(text: String): String {
        val sb = StringBuilder(text.length)
        var pendingSpace = false
        for (raw in PersianDigits.toLatin(text)) {
            if (isRemovable(raw)) continue
            if (isSeparator(raw)) {
                pendingSpace = sb.isNotEmpty()
                continue
            }
            if (pendingSpace) {
                sb.append(' ')
                pendingSpace = false
            }
            sb.append((CHAR_MAP[raw] ?: raw).lowercaseChar())
        }
        return sb.toString()
    }

    /** [key] without spaces: «سیب زمینی», «سیب‌زمینی» and «سیبزمینی» are all «سیبزمینی». */
    fun compactKey(text: String): String = key(text).replace(" ", "")

    /**
     * How well [query] matches a stored [targetKey] (already produced by [key]).
     * Higher is better; 0 means no match.
     */
    fun matchScore(query: String, targetKey: String): Int {
        val q = key(query)
        if (q.isEmpty() || targetKey.isEmpty()) return 0
        if (targetKey == q) return 100
        if (targetKey.startsWith(q)) return 80
        val targetWords = targetKey.split(' ')
        val queryWords = q.split(' ')
        if (queryWords.all { qw -> targetWords.any { it.startsWith(qw) } }) return 60
        val qc = q.replace(" ", "")
        val tc = targetKey.replace(" ", "")
        if (tc.startsWith(qc)) return 50
        if (qc.length >= 3 && tc.contains(qc)) return 30
        return 0
    }
}

/**
 * Deterministic Persian alphabetical order, independent of the device's ICU data.
 * [sortKey] is stored in Room and compared with SQLite's default BINARY collation, which on
 * its own would put پ، چ، ژ، گ and Persian ی after every Arabic letter.
 */
object PersianCollation {
    private const val ALPHABET = "آابپتثجچحخدذرزژسشصضطظعغفقکگلمنوهی"

    fun sortKey(text: String): String {
        val normal = normaliseForSort(text)
        val sb = StringBuilder(normal.length)
        for (c in normal) {
            sb.append(
                when {
                    c == ' ' -> '!'
                    c in '0'..'9' -> '0' + (c - '0')
                    ALPHABET.indexOf(c) >= 0 -> 'Ā' + ALPHABET.indexOf(c)
                    c in 'a'..'z' -> 'Ȁ' + (c - 'a')
                    else -> '̀' + (c.code and 0xFF)
                },
            )
        }
        return sb.toString()
    }

    /** Like [PersianText.key] but keeps «آ» distinct so «آب» sorts before «اب…». */
    private fun normaliseForSort(text: String): String {
        val withMadda = text.replace('آ', '')
        return PersianText.key(withMadda).replace('', 'آ')
    }

    val comparator: Comparator<String> = compareBy { sortKey(it) }
}
