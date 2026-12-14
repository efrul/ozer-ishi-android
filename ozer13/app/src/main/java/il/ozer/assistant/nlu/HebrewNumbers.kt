// משותף לאפליקציה ולאימון: ozer13/nlu/cli מקמפל את הקובץ הזה עצמו, כך שהנרמול, התכונות והמשבצות באימון הם הקוד שבטלפון.
// אחרי שינוי: eval_slots.py על קובצי ה-dev ו-NluTest; שינוי בנרמול או בתכונות מחייב אימון מחדש (ozer13/nlu/README.md).
package il.ozer.assistant.nlu

/**
 * Hebrew cardinal numbers 0–9999 written as words: masculine and feminine forms, construct forms (שלושת, שתי),
 * teens (שלוש עשרה / שלושה עשר), tens, hundreds, thousands, the conjunction ו before a later part
 * (שבעים ואחת, מאה ועשרים, ארבע מאות ושמונים) and one-letter prefixes on the first word (בשבע, לשמונה, השבעים).
 *
 * A unit never takes a following part, so "שבע עשרים" is two numbers (7, 20), which the time parser reads as 7:20.
 */
object HebrewNumbers {
    /** A number phrase over words [start, end). [prefix] are the proclitics of the first word (ל in לשמונה). */
    data class Num(
        val start: Int, val end: Int, val value: Int, val prefix: String,
        val fromWords: Boolean, val digits: String = value.toString(), val suffix: String = "",
    )

    private const val ZERO = 0; private const val U = 1; private const val TEN = 2; private const val TENS = 3
    private const val TEEN = 4; private const val H = 5; private const val K = 6

    val UNITS: Map<String, Int> = mapOf(
        "אחד" to 1, "אחת" to 1,
        "שניים" to 2, "שנים" to 2, "שתיים" to 2, "שתים" to 2, "שני" to 2, "שתי" to 2,
        "שלושה" to 3, "שלוש" to 3, "שלשה" to 3, "שלש" to 3, "שלושת" to 3, "שלשת" to 3,
        "ארבעה" to 4, "ארבע" to 4, "ארבעת" to 4,
        "חמישה" to 5, "חמש" to 5, "חמשה" to 5, "חמשת" to 5,
        "שישה" to 6, "שש" to 6, "ששה" to 6, "ששת" to 6,
        "שבעה" to 7, "שבע" to 7, "שבעת" to 7,
        "שמונה" to 8, "שמונת" to 8,
        "תשעה" to 9, "תשע" to 9, "תשעת" to 9,
    )
    private val TEN_WORDS = setOf("עשר", "עשרה", "עשרת")
    private val TENS_MAP = mapOf(
        "עשרים" to 20, "שלושים" to 30, "שלשים" to 30, "ארבעים" to 40, "חמישים" to 50, "חמשים" to 50,
        "שישים" to 60, "ששים" to 60, "שבעים" to 70, "שמונים" to 80, "תשעים" to 90,
    )
    private val HUNDREDS = mapOf("מאה" to 100, "מאתיים" to 200, "מאתים" to 200)
    private val THOUSANDS = mapOf("אלף" to 1000, "אלפיים" to 2000)

    /** Proclitics tried on the first word, shortest first. */
    val PREFIXES = listOf("ב", "ל", "מ", "ה", "ו", "ש", "כ", "וב", "ול", "ומ", "וה", "וש", "וכ", "שב", "של", "שה", "מה", "כש", "לכ")

    /** Fixed names that contain a number word: kept as words. */
    private val PROTECTED: List<List<String>> = listOf(
        listOf("באר", "שבע"), listOf("קריית", "שמונה"), listOf("קרית", "שמונה"), listOf("קריית", "ארבע"),
        listOf("קרית", "ארבע"), listOf("מאה", "שערים"), listOf("אחד", "העם"), listOf("אלפי", "מנשה"),
        listOf("שבע", "ברכות"), listOf("תשעה", "באב"), listOf("יום", "שני"), listOf("שני", "וחמישי"),
        listOf("שבעת", "ימי"), listOf("עשרת", "ימי"), listOf("ראשון", "לציון"),
    )

    fun isNumberWord(w: String) = w in UNITS || w in TEN_WORDS || w in TENS_MAP || w in HUNDREDS || w in THOUSANDS || w == "אפס"

    /** Splits proclitics off [w] so that [ok] holds for the rest; the bare word is tried first. */
    fun splitPrefix(w: String, ok: (String) -> Boolean): Pair<String, String>? {
        if (ok(w)) return "" to w
        for (p in PREFIXES) if (w.length >= p.length + 2 && w.startsWith(p) && ok(w.substring(p.length))) return p to w.substring(p.length)
        return null
    }

    /** Length of a protected name starting at [i] (first word may carry a prefix), or 0. */
    fun protectedLen(words: List<String>, i: Int): Int {
        for (p in PROTECTED) {
            if (i + p.size > words.size) continue
            val first = words[i]
            val firstOk = first == p[0] || (first.endsWith(p[0]) && first.length - p[0].length in 1..2 &&
                PREFIXES.contains(first.substring(0, first.length - p[0].length)))
            if (!firstOk) continue
            var ok = true
            for (k in 1 until p.size) if (words[i + k] != p[k]) { ok = false; break }
            if (ok) return p.size
        }
        return 0
    }

    private class Part(val value: Int, val kind: Int, val mag: Int, val consumed: Int)

    private fun classify(words: List<String>, j: Int, stem: String): Part? {
        val next = words.getOrNull(j + 1)
        UNITS[stem]?.let { u ->
            if (next != null && next in setOf("עשר", "עשרה")) return Part(10 + u, TEEN, 2, 2)
            if (next == "מאות" && u >= 3) return Part(u * 100, H, 3, 2)
            if (next == "אלפים" && u >= 3) return Part(u * 1000, K, 4, 2)
            return Part(u, U, 1, 1)
        }
        if (stem in TEN_WORDS) return Part(10, TEN, 2, 1)
        TENS_MAP[stem]?.let { return Part(it, TENS, 2, 1) }
        HUNDREDS[stem]?.let { return Part(it, H, 3, 1) }
        THOUSANDS[stem]?.let { return Part(it, K, 4, 1) }
        if (stem == "אפס") return Part(0, ZERO, 0, 1)
        return null
    }

    /** Parses a number written in words starting at word [i]. */
    fun parseWordsAt(words: List<String>, i: Int): Num? {
        if (protectedLen(words, i) > 0) return null
        val first = splitPrefix(words[i]) { isNumberWord(it) } ?: return null
        var value = 0
        var j = i
        var lastKind = -1
        var lastMag = 99
        while (j < words.size) {
            val stem: String = if (j == i) first.second else {
                val w = words[j]
                when {
                    isNumberWord(w) -> w
                    w.length > 2 && w[0] == 'ו' && isNumberWord(w.substring(1)) -> w.substring(1)
                    else -> break
                }
            }
            if (j > i && protectedLen(words, j) > 0) break
            val part = classify(words, j, stem) ?: break
            if (j > i) {
                val hadVav = stem.length < words[j].length
                if (part.mag >= lastMag) break
                if (lastKind == U || lastKind == ZERO || part.kind == ZERO) break
                if (part.kind == U && (lastKind == TEEN || lastKind == TEN)) break
                // after thousands only hundreds may come without ו: "אלף תשע מאות", "אלף ומאה" — but not "רמות אלף, חמש"
                if (lastKind == K && part.kind != H && !hadVav) break
            }
            value += part.value
            lastKind = part.kind
            lastMag = part.mag
            j += part.consumed
            if (part.kind == ZERO) break
        }
        if (j == i) return null
        if (j == i + 1 && first.second == "אלף") return null // a lone אלף is the letter (רמות אלף, 5 אלף)
        return Num(i, j, value, first.first, true)
    }

    private val DIGITS_RE = Regex("^([ובכלמהש]{0,3})-?(\\d+)([א-ת]?)$")

    /** A number written with digits, possibly with a prefix and a line letter: 71, ל-71, ה71, 5א. */
    fun parseDigitsAt(words: List<String>, i: Int): Num? {
        val m = DIGITS_RE.matchEntire(words[i]) ?: return null
        val digits = m.groupValues[2]
        if (digits.length > 9) return null
        return Num(i, i + 1, digits.toInt(), m.groupValues[1], false, digits, m.groupValues[3])
    }

    fun parseAt(words: List<String>, i: Int): Num? = parseDigitsAt(words, i) ?: parseWordsAt(words, i)

    /** Classifier normalisation: number phrases become digits, a prefix becomes its own word (לשבעים ואחת → ל 71). */
    fun wordsToDigits(words: List<String>): List<String> {
        val out = ArrayList<String>(words.size)
        var i = 0
        while (i < words.size) {
            val prot = protectedLen(words, i)
            if (prot > 0) {
                for (k in 0 until prot) out.add(words[i + k]); i += prot; continue
            }
            val n = parseWordsAt(words, i)
            if (n != null) {
                if (n.prefix.isNotEmpty()) out.add(n.prefix)
                out.add(n.value.toString())
                i = n.end
            } else {
                out.add(words[i]); i++
            }
        }
        return out
    }
}
