// משותף לאפליקציה ולאימון: ozer13/nlu/cli מקמפל את הקובץ הזה עצמו, כך שהנרמול, התכונות והמשבצות באימון הם הקוד שבטלפון.
// אחרי שינוי: eval_slots.py על קובצי ה-dev ו-NluTest; שינוי בנרמול או בתכונות מחייב אימון מחדש (ozer13/nlu/README.md).
package il.ozer.assistant.nlu

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

/** A span of words [start, end) with a parsed value. */
data class Span<T>(val start: Int, val end: Int, val value: T, val cue: String = "")

/** A clock time. [known] = whether AM/PM is known (24h value); otherwise h is 1..12 as said. */
data class TimeVal(val h: Int, val m: Int, val known: Boolean) {
    fun format(): String = if (known) String.format(Locale.ROOT, "%02d:%02d", h, m) else String.format(Locale.ROOT, "%d:%02d", h, m)
}

/**
 * An utterance prepared for slot extraction: words, number phrases, and a "used" mark per word so that a word
 * taken by one slot (a time, a date, a line) is not reused inside a free-text slot (a stop name, a task).
 */
class Utt(text: String) {
    val surface: String = TextNorm.surface(text)
    val toks: List<Tok> = TextNorm.tokens(surface)
    val w: List<String> = toks.map { it.w }
    val n: Int = w.size
    val used = BooleanArray(n)
    private val protectedMask = BooleanArray(n).also { m ->
        var i = 0
        while (i < n) {
            val l = HebrewNumbers.protectedLen(w, i)
            if (l > 0) { for (k in i until i + l) m[k] = true; i += l } else i++
        }
    }
    /** True for words inside a fixed name that contains a number word (באר שבע, מאה שערים). */
    fun isProtected(i: Int) = i in 0 until n && protectedMask[i]

    /** The number phrase that starts at each word, if any (names such as באר שבע are not numbers). */
    val nums: Array<HebrewNumbers.Num?> = Array(n) { i -> if (protectedMask[i]) null else HebrewNumbers.parseAt(w, i) }

    fun free(i: Int) = i in 0 until n && !used[i]
    fun mark(a: Int, b: Int) { for (k in a until b) if (k in 0 until n) used[k] = true }
    fun mark(s: Span<*>) = mark(s.start, s.end)
    fun punct(i: Int): Char? = toks.getOrNull(i)?.punctAfter
    fun word(i: Int): String? = w.getOrNull(i)
    fun has(vararg words: String): Boolean = w.any { it in words }
    fun indexOf(word: String, from: Int = 0): Int = (from until n).firstOrNull { w[it] == word } ?: -1
    fun text(a: Int, b: Int): String = (a until b).joinToString(" ") { w[it] }
    /** True if words [i, i+phrase.size) equal the phrase. */
    fun at(i: Int, phrase: List<String>): Boolean = i >= 0 && i + phrase.size <= n && phrase.indices.all { w[i + it] == phrase[it] }
    fun containsPhrase(phrase: String): Int {
        val p = phrase.split(' ')
        for (i in 0..n - p.size) if (at(i, p)) return i
        return -1
    }

    // ---------------------------------------------------------------- times

    private enum class Period { AM, PM, NOON, NIGHT }

    private fun periodAt(i: Int): Pair<Period, Int>? {
        val a = word(i) ?: return null
        val b = word(i + 1)
        return when {
            a in setOf("בבוקר", "בוקר", "לפנה\"צ", "לפנהצ", "am") -> Period.AM to i + 1
            a == "לפנות" && b == "בוקר" -> Period.AM to i + 2
            a == "לפני" && b in setOf("הצהריים", "הצהרים") -> Period.AM to i + 2
            a in setOf("בערב", "ערב", "אחה\"צ", "אחהצ", "pm") -> Period.PM to i + 1
            a in setOf("אחר", "אחרי") && b in setOf("הצהריים", "הצהרים") -> Period.PM to i + 2
            a in setOf("אחר-הצהריים", "אחרי-הצהריים") -> Period.PM to i + 1
            a in setOf("בצהריים", "בצהרים", "צהריים", "צהרים") -> Period.NOON to i + 1
            a in setOf("בלילה", "לילה") -> Period.NIGHT to i + 1
            else -> null
        }
    }

    /** "הערב בשמונה", "מחר בבוקר בשבע": a period word right before the time. */
    private fun periodBefore(i: Int): Pair<Period, Int>? {
        val a = word(i - 1) ?: return null
        return when (a) {
            "הערב", "בערב" -> Period.PM to i - 1
            "הבוקר", "בבוקר" -> Period.AM to i - 1
            "הלילה", "בלילה" -> Period.NIGHT to i - 1
            "בצהריים", "בצהרים" -> Period.NOON to i - 1
            else -> if (a in setOf("בוקר") && word(i - 2) == "לפנות") Period.AM to i - 2 else null
        }
    }

    private fun applyPeriod(h: Int, p: Period): Int = when (p) {
        Period.AM -> if (h == 12) 0 else h
        Period.PM -> if (h < 12) h + 12 else h
        Period.NOON -> if (h in 1..5) h + 12 else h
        Period.NIGHT -> when (h) { in 6..11 -> h + 12; 12 -> 0; else -> h }
    }

    private class Core(val end: Int, val h: Int, val m: Int, val strong: Boolean, val prefix: String, val known: Boolean)

    private val CLOCK_RE = Regex("^(ב|ל|וב|ול|מ|עד|כ)?-?(\\d{1,2})[:.](\\d{2})$")
    private val HOUR_PREFIX = setOf("", "ב", "ל", "וב", "ול", "מ", "עד", "כ", "בסביבות")

    private fun hourNum(i: Int): HebrewNumbers.Num? {
        val x = nums.getOrNull(i) ?: return null
        if (x.suffix.isNotEmpty() || x.value > 24) return null
        if (!x.fromWords && x.digits.length > 2) return null
        return x
    }

    private fun parseCore(k: Int): Core? {
        val wk = word(k) ?: return null
        CLOCK_RE.matchEntire(wk)?.let { m ->
            val h = m.groupValues[2].toInt(); val mi = m.groupValues[3].toInt()
            if (h > 24 || mi > 59) return null
            return Core(k + 1, h % 24, mi, true, m.groupValues[1], m.groupValues[2].length == 2 || h >= 13 || h == 0)
        }
        HebrewNumbers.splitPrefix(wk) { it == "חצות" }?.let { return Core(k + 1, 0, 0, true, it.first, true) }
        // רבע לשמונה = 7:45
        HebrewNumbers.splitPrefix(wk) { it == "רבע" }?.let { (p, _) ->
            val hn = hourNum(k + 1)
            if (hn != null && hn.prefix == "ל" && hn.value in 1..12) {
                val h = if (hn.value == 1) 12 else hn.value - 1
                return Core(hn.end, h, 45, true, p, false)
            }
        }
        val hn = hourNum(k) ?: return null
        if (hn.prefix !in HOUR_PREFIX) return null
        // עשרה לתשע = 8:50 ; עשרים לשמונה = 7:40
        if (hn.fromWords && hn.value in setOf(5, 10, 20, 25)) {
            val nx = hourNum(hn.end)
            if (nx != null && nx.prefix == "ל" && nx.value in 1..12) {
                val h = if (nx.value == 1) 12 else nx.value - 1
                return Core(nx.end, h, 60 - hn.value, true, hn.prefix, false)
            }
        }
        var h = hn.value
        var end = hn.end
        var m = 0
        var strong = false
        val nx = word(end)
        val nn = nums.getOrNull(end)
        when {
            nx == "וחצי" -> { m = 30; end++; strong = true }
            nx == "ורבע" -> { m = 15; end++; strong = true }
            nx == "בדיוק" -> { end++; strong = true }
            nx == "פחות" && word(end + 1) == "רבע" -> { m = 45; h = if (h <= 1) 12 else h - 1; end += 2; strong = true }
            nx == "פחות" && nums.getOrNull(end + 1)?.let { it.value in 1..30 && it.prefix.isEmpty() } == true -> {
                val q = nums[end + 1]!!
                m = 60 - q.value; h = if (h <= 1) 12 else h - 1; end = q.end; strong = true
            }
            nn != null && nn.prefix == "ו" && nn.value in 1..59 && nn.suffix.isEmpty() -> { m = nn.value; end = nn.end; strong = true }
            nn != null && nn.prefix.isEmpty() && nn.fromWords && hn.fromWords && nn.value in 10..59 -> { m = nn.value; end = nn.end; strong = true }
        }
        if (strong && word(end) in setOf("דקות", "דק")) end++
        return Core(end, h, m, strong, hn.prefix, h >= 13 || h == 0)
    }

    private val TIME_CUES = mapOf(
        "בשעה" to "at", "לשעה" to "at", "השעה" to "", "בסביבות" to "at", "סביבות" to "at", "בערך" to "at",
        "עד" to "by", "לפני" to "by", "אחרי" to "after", "מאחרי" to "after", "לקראת" to "by", "החל" to "after",
    )
    private val NOT_AFTER_TIME = setOf(
        "דקות", "דקה", "שעות", "שעה", "שניות", "שנייה", "אחוז", "יציאות", "היציאות", "אוטובוסים", "האוטובוסים",
        "נסיעות", "הנסיעות", "זמנים", "הזמנים", "תחנות", "פעמים", "ימים", "שקל", "שקלים", "%",
    )

    /** A clock time starting at word [i]. Without a cue word, a ב/ל prefix, minutes or a period it needs [allowBare]. */
    fun timeAt(i: Int, allowBare: Boolean, allowLamed: Boolean = true): Span<TimeVal>? {
        if (!free(i)) return null
        var k = i
        var cue = ""
        for (r in 0 until 2) {
            val c = word(k) ?: return null
            val cv = TIME_CUES[c]
            if (cv != null && free(k)) { if (cue.isEmpty()) cue = cv; k++ } else break
        }
        if (!free(k)) return null
        val core = parseCore(k) ?: return null
        if ((core.prefix == "ל" || core.prefix == "ול") && !allowLamed && !core.strong) return null
        var end = core.end
        var start = i
        var per: Period? = null
        periodAt(end)?.let { (p, e) -> per = p; end = e }
        if (per == null && i == k) periodBefore(i)?.let { (p, s) -> per = p; if (free(s)) start = s }
        val prefixCue = when (core.prefix) { "ב", "וב", "כ", "בסביבות" -> "at"; "ל", "ול" -> "at"; "עד" -> "by"; "מ" -> "after"; else -> "" }
        if (cue.isEmpty()) cue = prefixCue
        val strong = core.strong || per != null || cue.isNotEmpty()
        if (!strong && !allowBare) return null
        if (word(end) in NOT_AFTER_TIME) return null
        if (core.h > 24) return null
        var h = core.h
        var known = core.known
        per?.let { h = applyPeriod(h, it); known = true }
        if (h == 24) { h = 0; known = true }
        if (!known && h !in 1..12) return null
        return Span(start, end, TimeVal(h, core.m, known), cue)
    }

    fun findTime(allowBare: Boolean, allowLamed: Boolean = true): Span<TimeVal>? {
        for (i in 0 until n) timeAt(i, allowBare, allowLamed)?.let { return it }
        return null
    }

    // ---------------------------------------------------------------- durations

    private val UNIT_SECONDS = mapOf(
        "דקות" to 60, "דקה" to 60, "דק" to 60, "דק'" to 60, "שניות" to 1, "שנייה" to 1, "שניה" to 1,
        "שעות" to 3600, "שעה" to 3600, "ימים" to 86400, "יום" to 86400,
    )
    private val DUR_PREFIX = setOf("", "ל", "כ", "ו", "של", "לכ")

    private fun unitAt(i: Int): Int? = word(i)?.let { UNIT_SECONDS[it] }

    /** A duration in seconds starting at word [i]: "עשר דקות", "רבע שעה", "שעה וחצי", "שלוש דקות ו-20 שניות". */
    fun durationAt(i: Int): Span<Int>? {
        if (!free(i)) return null
        val w0 = word(i) ?: return null
        var secs: Int
        var unit: Int
        var end: Int
        val sp = HebrewNumbers.splitPrefix(w0) { it in SPECIAL_DUR || it in UNIT_SECONDS }
        if (sp != null && sp.first in DUR_PREFIX) {
            val stem = sp.second
            when {
                stem == "רבע" && word(i + 1) == "שעה" -> { secs = 900; unit = 60; end = i + 2 }
                stem == "חצי" && word(i + 1) == "שעה" -> { secs = 1800; unit = 60; end = i + 2 }
                stem == "חצי" && word(i + 1) == "דקה" -> { secs = 30; unit = 1; end = i + 2 }
                (stem == "שלושת" || stem == "שלושה") && word(i + 1) == "רבעי" && word(i + 2) == "שעה" -> { secs = 2700; unit = 60; end = i + 3 }
                stem == "שעתיים" -> { secs = 7200; unit = 3600; end = i + 1 }
                stem == "דקותיים" -> { secs = 120; unit = 60; end = i + 1 }
                stem == "יומיים" -> { secs = 172800; unit = 86400; end = i + 1 }
                stem in UNIT_SECONDS && stem !in setOf("דקות", "שניות", "שעות", "ימים", "דק", "דק'") -> {
                    // "שעה" alone, but not the time cue "בשעה שבע" or "מה השעה"
                    if ((stem == "שעה") && nums.getOrNull(i + 1) != null && sp.first != "") return null
                    if (stem == "יום") return null
                    secs = UNIT_SECONDS.getValue(stem); unit = secs; end = i + 1
                }
                else -> return null
            }
        } else {
            val x = nums.getOrNull(i) ?: return null
            if (x.prefix !in DUR_PREFIX || x.suffix.isNotEmpty()) return null
            var e = x.end
            var half = false
            if (word(e) == "וחצי" && unitAt(e + 1) != null) { half = true; e++ }
            val u = unitAt(e) ?: return null
            unit = u
            secs = x.value * u + if (half) u / 2 else 0
            end = e + 1
        }
        // additions: וחצי, ורבע, ו-20 שניות, ועשרים (דקות)
        val nx = word(end)
        if (nx == "וחצי") { secs += unit / 2; end++ }
        else if (nx == "ורבע" && unit >= 60) { secs += unit / 4; end++ }
        else {
            val add = nums.getOrNull(end)
            if (add != null && add.prefix == "ו" && add.suffix.isEmpty()) {
                val u2 = unitAt(add.end)
                if (u2 != null && u2 < unit) { secs += add.value * u2; end = add.end + 1 }
                else if (u2 == null && unit >= 60 && add.value in 1..59) { secs += add.value * (unit / 60); end = add.end }
            }
        }
        return Span(i, end, secs)
    }

    fun findDuration(): Span<Int>? {
        for (i in 0 until n) durationAt(i)?.let { return it }
        return null
    }

    /** "בעוד עשר דקות", "עוד שעה", "לעוד רבע שעה", "תוך חצי שעה", "אחרי רבע שעה" → seconds from now. */
    fun findRelative(): Span<Int>? {
        for (i in 0 until n) {
            if (!free(i)) continue
            val wi = w[i]
            if (wi in setOf("בעוד", "עוד", "לעוד", "תוך", "בתוך", "אחרי")) {
                durationAt(i + 1)?.let { return Span(i, it.end, it.value, wi) }
            }
            // "בעוד" glued to the number is rare; "כעבור עשר דקות"
            if (wi == "כעבור") durationAt(i + 1)?.let { return Span(i, it.end, it.value, wi) }
        }
        return null
    }

    // ---------------------------------------------------------------- dates

    private val WEEKDAYS = mapOf(
        "ראשון" to "sun", "שני" to "mon", "שלישי" to "tue", "רביעי" to "wed", "חמישי" to "thu", "שישי" to "fri", "שבת" to "sat",
    )
    private val WEEKDAY_LETTERS = mapOf(
        "א'" to "sun", "ב'" to "mon", "ג'" to "tue", "ד'" to "wed", "ה'" to "thu", "ו'" to "fri",
        "א" to "sun", "ב" to "mon", "ג" to "tue", "ד" to "wed", "ה" to "thu", "ו" to "fri",
    )
    private val MONTHS = mapOf(
        "ינואר" to 1, "פברואר" to 2, "מרץ" to 3, "מרס" to 3, "אפריל" to 4, "מאי" to 5, "יוני" to 6, "יולי" to 7,
        "אוגוסט" to 8, "ספטמבר" to 9, "אוקטובר" to 10, "נובמבר" to 11, "דצמבר" to 12,
    )
    private val DATE_RE = Regex("^(ב|ל|מ|עד)?-?(\\d{1,2})[/.](\\d{1,2})(?:[/.](\\d{2,4}))?$")
    private val DAY_PREFIX = setOf("", "ב", "ל", "מ", "וב", "ול", "עד", "של")

    private fun iso(ref: LocalDate, d: Int, m: Int, y: Int?): String? {
        return try {
            var date = LocalDate.of(y?.let { if (it < 100) 2000 + it else it } ?: ref.year, m, d)
            if (y == null && date.isBefore(ref)) date = date.plusYears(1)
            date.toString()
        } catch (e: Exception) { null }
    }

    private fun weekdayAfterYom(i: Int): Pair<String, Int>? {
        val a = word(i) ?: return null
        WEEKDAYS[a]?.let { return it to i + 1 }
        WEEKDAY_LETTERS[a]?.let { return it to i + 1 }
        return null
    }

    /** A date starting at word [i] → today | tomorrow | day_after | sun..sat | weekend | YYYY-MM-DD. */
    fun dateAt(i: Int, ref: LocalDate): Span<String>? {
        if (!free(i)) return null
        val wi = word(i) ?: return null
        var end: Int
        var v: String
        val sp = HebrewNumbers.splitPrefix(wi) { it in DATE_WORDS }
        if (sp != null && sp.first in DAY_PREFIX) {
            val s = sp.second
            end = i + 1
            v = when (s) {
                "היום", "הלילה", "הערב", "הבוקר" -> "today"
                "מחר" -> "tomorrow"
                "מחרתיים" -> "day_after"
                "יום" -> {
                    val wd = weekdayAfterYom(i + 1) ?: return null
                    end = wd.second; wd.first
                }
                "שבת", "שבתות" -> if (word(i + 1) == "שלום") return null else "sat"
                "מוצאי", "מוצ\"ש", "מוצש", "מוצאש" -> {
                    if (s == "מוצאי") { if (word(i + 1) != "שבת") return null; end = i + 2 }
                    "sat"
                }
                "ערב", "ליל" -> { if (word(i + 1) != "שבת") return null; end = i + 2; "fri" }
                "סוף" -> {
                    if (word(i + 1) !in setOf("השבוע", "שבוע")) return null
                    end = i + 2; "weekend"
                }
                "סופ\"ש", "סופש" -> "weekend"
                "ראשון" -> {
                    if (sp.first.isEmpty() || word(i + 1) == "לציון") return null
                    "sun"
                }
                "שני" -> {
                    // "בשני" is Monday only when nothing number-like follows
                    if (sp.first != "ב") return null
                    val nx = word(i + 1)
                    if (nx != null && nx !in setOf("הבא", "הקרוב", "בבוקר", "בערב", "בצהריים", "בלילה") && periodAt(i + 1) == null &&
                        timeAt(i + 1, false) == null) return null
                    "mon"
                }
                else -> {
                    val d = WEEKDAYS[s] ?: return null
                    if (sp.first.isEmpty()) return null
                    d
                }
            }
            if (word(end) in setOf("הבא", "הבאה", "הקרוב", "הקרובה", "הזה", "הזאת")) end++
            return Span(i, end, v)
        }
        DATE_RE.matchEntire(wi)?.let { m ->
            val d = m.groupValues[2].toInt(); val mo = m.groupValues[3].toInt()
            val y = m.groupValues[4].takeIf { it.isNotEmpty() }?.toInt()
            if (mo in 1..12 && d in 1..31) iso(ref, d, mo, y)?.let { return Span(i, i + 1, it) }
        }
        // "ב-25 בדצמבר", "בעשרים וחמישה בדצמבר", "ב-1 לינואר"
        val x = nums.getOrNull(i)
        if (x != null && x.value in 1..31 && x.suffix.isEmpty() && x.prefix in DAY_PREFIX) {
            val mw = word(x.end)
            val mm = mw?.let { HebrewNumbers.splitPrefix(it) { s -> s in MONTHS } }
            if (mm != null && mm.first in setOf("ב", "ל")) iso(ref, x.value, MONTHS.getValue(mm.second), null)?.let { return Span(i, x.end + 1, it) }
        }
        return null
    }

    fun findDate(ref: LocalDate, allowLamed: Boolean = true): Span<String>? {
        for (i in 0 until n) dateAt(i, ref)?.let {
            if (allowLamed || !(w[i].startsWith("ל") && w[i] !in setOf("למחר", "למחרתיים"))) return it
        }
        return null
    }

    companion object {
        private val SPECIAL_DUR = setOf("רבע", "חצי", "שלושת", "שלושה", "שעתיים", "דקותיים", "יומיים")
        private val DATE_WORDS = setOf(
            "היום", "הלילה", "הערב", "הבוקר", "מחר", "מחרתיים", "יום", "שבת", "שבתות", "מוצאי", "מוצ\"ש", "מוצש", "מוצאש",
            "ערב", "ליל", "סוף", "סופ\"ש", "סופש", "ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי",
        )

        fun weekdayCode(d: DayOfWeek): String = when (d) {
            DayOfWeek.SUNDAY -> "sun"; DayOfWeek.MONDAY -> "mon"; DayOfWeek.TUESDAY -> "tue"; DayOfWeek.WEDNESDAY -> "wed"
            DayOfWeek.THURSDAY -> "thu"; DayOfWeek.FRIDAY -> "fri"; DayOfWeek.SATURDAY -> "sat"
        }
    }
}
