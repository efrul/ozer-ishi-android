package il.ozer.assistant.core

import il.ozer.assistant.nlu.HebrewNumbers
import il.ozer.assistant.nlu.Moovidos

/**
 * פענוח של שמות בשאלות תחבורה, לפי המבנה של המשפט ולא לפי המסווג: "קו N בתחנה X", "קו N 8102", "קו N לגילה",
 * "מ-X ל-Y", "בין X ל-Y". המשבצות של SlotExtractor נשארות כשהמבנה לא נמצא; כשהוא נמצא, הוא מחליף אותן
 * (שם, תחנה, מוצא ויעד - כמו שנאמרו, בלי לקצוץ אותיות מהשם).
 *
 * ובנוסף - השוואת שמות "לפי הצליל": ההכתבה מחליפה אותיות שנשמעות דומה (כ/ח/ק, ט/ת, ס/ש, ו/ב, א/ע/ה),
 * ולכן "דניה נשיא קפלר" צריך להתאים ל"דניאל הנשיא/קפלן".
 */
object TransitNames {
    /** מה שנמצא במשפט. stop/from/to/direction - טקסט כמו שנאמר (בלי התחילית ב/ל/מ), או @HERE / @HOME. */
    class Parsed {
        var stop: String? = null
        var stopCode: String? = null
        var direction: String? = null
        var from: String? = null
        var to: String? = null
        val route: Boolean get() = to != null
        val lineStop: Boolean get() = stop != null || stopCode != null
    }

    private val LINE = Regex("(?<![א-ת])(ל|ב|ש|ה|ו|של |את |על )?קו(?:\\s+מספר)?\\s+")
    private val STOP_WORD = Regex("^(ב|ל|מ|מה|וב|ול)?(תחנה|תחנת|התחנה)\\s+(.+)$")
    private val ARRIVE = Regex("^(עובר|עוברת|מגיע|מגיעה|יגיע|יעבור|יוצא|יוצאת|עוצר|עוצרת|יעצור|נוסע|נוסעת|יוצא|מתי)\\s+")
    private val DIRECTION = Regex("^(לכיוון|כיוון|ל)\\s*(.+)$")
    private val CODE = Regex("^(\\d{3,6})(\\s|$)")

    /** "התחנה הקרובה", "התחנה הזאת" - לא שם. */
    private val NOT_NAME = Regex("^(ה)?(קרובה|קרוב|זאת|זו|זה|באה|הבאה|שלי|שלידי|ליד|פה|כאן|הכי קרובה|הקרובה ביותר|מרכזית)( |$)")

    /** מילות פתיחה של שאלת מסלול, לפני המוצא. */
    private val ROUTE_CUE = Regex(
        "^(אוטובוס|אוטובוסים|נסיעה|נסיעות|מסלול|רכבת|תחבורה ציבורית|איך מגיעים|איך להגיע|איך אני מגיע|איך אגיע|איך נוסעים|איך לנסוע)" +
            "( ב?אוטובוס| ב?רכבת| בתחבורה ציבורית| באוטובוסים)?\\s+"
    )
    private val BETWEEN = Regex("^(?:.*\\s)?בין\\s+(.+?)\\s+(?:לבין\\s+|ובין\\s+|ל)(\\S.*)$")

    /** מילים שמתחילות ב-מ' ואינן מוצא. */
    private val NOT_FROM = setOf("מתי", "מה", "מאיפה", "מאיזו", "מאיזה", "מגיע", "מגיעה", "מגיעים", "מחר", "מסלול", "מהר", "מספר", "מוקד",
        "מכאן", "מפה", "מאוחר", "מוקדם", "מיד", "מעכשיו")

    /** סוף המשפט שאינו חלק מהשם: זמן ("עכשיו", "מחר בבוקר", "בשעה 8"). */
    private val TAIL = Regex("(\\s+(?:עכשיו|היום|מחר|מחרתיים|הערב|הלילה|בבוקר|בצהריים|בערב|בלילה|ב?שעה\\s+\\S+|ב?אוטובוס|ברכבת|בתחבורה ציבורית|בבקשה))+$")

    fun parse(t: String): Parsed? {
        val text = t.trim().trimEnd('?', '.', '!')
        route(text)?.let { return it }
        val p = Parsed()
        val m = LINE.find(text)
        if (m != null) {
            val w = text.substring(m.range.last + 1).split(Regex("\\s+")).filter { it.isNotEmpty() }
            var i = 0
            // המספר: ספרות ("71", "71א") או מילים ("שבעים ואחד")
            if (i < w.size && w[i].matches(Regex("\\d{1,3}[א-ת]?"))) i++
            else while (i < w.size && isNumberWord(w[i])) i++
            if (i == 0) return stopOnly(text)
            var rest = w.drop(i).joinToString(" ")
            var arrive = false
            ARRIVE.find(rest)?.let { arrive = true; rest = rest.substring(it.range.last + 1) }
            rest = rest.replace(TAIL, "").trim()
            if (rest.isEmpty()) return null
            STOP_WORD.find(rest)?.let { s ->
                val v = s.groupValues[3].trim()
                CODE.find(v)?.let { p.stopCode = it.groupValues[1]; return p }
                if (NOT_NAME.containsMatchIn(v)) return null
                p.stop = v
                return p
            }
            CODE.find(rest)?.let { p.stopCode = it.groupValues[1]; return p }
            // "עובר במרגולין", "בסילבר" - תחנה; "לגילה", "לכיוון רמות" - כיוון (אחרי "מגיע ל..." - תחנה)
            if (rest.startsWith("ב") && rest.length > 2 && !arrive || (arrive && (rest.startsWith("ב") || rest.startsWith("ל")) && !rest.startsWith("לכיוון"))) {
                val v = rest.substring(1)
                val first = v.split(' ')[0]
                // "קו 71 בחמש" - שעה, לא תחנה
                if (first.all { it.isDigit() } || isNumberWord(first) || NOT_NAME.containsMatchIn(v)) return null
                p.stop = v
                return p
            }
            // "עובר מרגולין" (בלי ב') - גם תחנה
            if (arrive && !rest.startsWith("ל")) {
                val first = rest.split(' ')[0]
                if (first.all { it.isDigit() } || isNumberWord(first) || NOT_NAME.containsMatchIn(rest)) return null
                p.stop = rest
                return p
            }
            DIRECTION.find(rest)?.let { d ->
                if (d.groupValues[1] == "ל" && rest.length < 3) return null
                p.direction = d.groupValues[2].trim()
                return p
            }
            return null
        }
        return stopOnly(text)
    }

    /** בלי קו: "אוטובוס לתחנה X", "מתי האוטובוס בתחנה X". */
    private fun stopOnly(text: String): Parsed? {
        val m = Regex("(?<![א-ת])(ב|ל|מ)(תחנה|תחנת)\\s+(.+)$").find(text) ?: return null
        val v = m.groupValues[3].replace(TAIL, "").trim()
        if (v.isEmpty() || NOT_NAME.containsMatchIn(v)) return null
        val p = Parsed()
        CODE.find(v)?.let { p.stopCode = it.groupValues[1]; return p }
        p.stop = v
        return p
    }

    /** "אוטובוס מנחום מרגולין 12 לספריית מוריה", "בין X ל-Y", "מהמיקום שלי ל-Y". */
    private fun route(text: String): Parsed? {
        BETWEEN.find(text)?.let { b ->
            val from = b.groupValues[1].trim()
            val to = b.groupValues[2].replace(TAIL, "").trim()
            if (from.isNotEmpty() && to.isNotEmpty()) return Parsed().also { it.from = place(from); it.to = place(to) }
        }
        val cue = ROUTE_CUE.find(text)
        val body = cue?.let { text.substring(it.range.last + 1) } ?: text
        val w = body.split(Regex("\\s+")).filter { it.isNotEmpty() }
        // "מסלול באוטובוס לספריית מוריה" - רק יעד (מכאן), כל השאר הוא השם
        if (cue != null && w.isNotEmpty() && w[0].length > 2 && (w[0].startsWith("ל") || w[0] == "אל" || w[0] == "עד") && !w[0].startsWith("לכיוון") && !w[0].startsWith("לתחנ")) {
            val to = (if (w[0] == "אל" || w[0] == "עד") w.drop(1) else listOf(w[0].substring(1)) + w.drop(1)).joinToString(" ").replace(TAIL, "").trim()
            if (to.isNotEmpty() && w.none { it.length > 1 && it.startsWith("מ") && it !in NOT_FROM && it != w.last() || it == "מ" }) {
                return Parsed().also { it.to = place(to) }
            }
        }
        if (w.size < 2) return null
        val fi = w.indexOfFirst { it.length > 1 && it.startsWith("מ") && it !in NOT_FROM }
        if (fi != 0) return null // המוצא בתחילת המשפט (אחרי מילות הפתיחה)
        val ti = (fi + 1 until w.size).firstOrNull { j -> w[j].length > 1 && (w[j].startsWith("ל") || w[j] == "אל" || w[j] == "עד") }
            ?: return null
        val fromWords = w.subList(fi, ti).toMutableList()
        fromWords[0] = fromWords[0].removePrefix("מ").removePrefix("-")
        val toText = (if (w[ti] == "אל" || w[ti] == "עד") w.subList(ti + 1, w.size).joinToString(" ")
        else (listOf(w[ti].removePrefix("ל").removePrefix("-")) + w.subList(ti + 1, w.size)).joinToString(" "))
            .replace(TAIL, "").trim()
        val from = fromWords.joinToString(" ").trim()
        if (from.isEmpty() || toText.isEmpty()) return null
        return Parsed().also { it.from = place(from); it.to = place(toText) }
    }

    private fun place(s: String): String {
        val v = s.trim().removePrefix("-")
        return when {
            v.matches(Regex("^(ה)?(מיקום שלי|מיקום הנוכחי|מקום שלי|כאן|פה)$")) -> "@HERE"
            v.matches(Regex("^(ה)?(בית|בית שלי)$")) -> "@HOME"
            else -> v
        }
    }

    private fun isNumberWord(w: String): Boolean =
        HebrewNumbers.isNumberWord(w) || (w.length > 2 && w.startsWith("ו") && HebrewNumbers.isNumberWord(w.substring(1)))

    // ================================================================== השוואה לפי הצליל

    /** מפתח צליל למילה: בלי אמות קריאה (א ה ע י ו), אותיות שההכתבה מחליפה - לאות אחת. */
    fun key(word: String): String {
        val sb = StringBuilder()
        for ((i, c) in word.withIndex()) {
            val k = when (c) {
                'כ', 'ך', 'ח', 'ק' -> 'K'
                'ט', 'ת' -> 'T'
                'ס', 'ש', 'צ', 'ץ', 'ז' -> 'S'
                'ב' -> 'V'
                'ו' -> if (i == 0) 'V' else null
                'פ', 'ף' -> 'P'
                'ם' -> 'מ'
                'ן' -> 'נ'
                'א', 'ה', 'ע', 'י' -> null
                else -> if (c in 'א'..'ת' || c.isLetterOrDigit()) c else null
            }
            if (k != null) sb.append(k)
        }
        return sb.toString()
    }

    private fun words(s: String): List<String> = Moovidos.fold(s).split(' ').filter { it.isNotEmpty() }

    /** 0..1: כמה השם [name] דומה למה שנאמר [said], לפי הצליל, מילה מול מילה. */
    fun similarity(name: String, said: String): Double {
        val a = words(name)
        val b = words(said).filter { it !in GENERIC }
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (Moovidos.nameMatches(name, said)) return 1.0
        var sum = 0.0
        for (w in b) sum += a.maxOf { ratio(key(it), key(w)) }
        val covered = sum / b.size
        // שם ארוך שרק חלק קטן ממנו נאמר - קצת פחות
        val extra = (a.size - b.size).coerceAtLeast(0)
        return covered * (1.0 - 0.05 * extra.coerceAtMost(4))
    }

    /** מילים שלא מבדילות בין תחנות. */
    private val GENERIC = setOf("תחנה", "תחנת", "רחוב", "רח", "שדרות", "שד", "פינת", "ליד", "על", "יד", "של")

    private fun ratio(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val d = lev(a, b)
        return 1.0 - d.toDouble() / maxOf(a.length, b.length)
    }

    private fun lev(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }

    /** מילות חיפוש לשם שלא נמצא כמו שהוא: המילים הארוכות, מהארוכה. */
    fun searchWords(said: String): List<String> =
        words(said).filter { it.length >= 3 && it !in GENERIC && !it.all { c -> c.isDigit() } }.sortedByDescending { it.length }.distinct()

    /** השם כמו שנאמר במשפט, כשהמחלץ קצץ ממנו אות ("רגולין" מתוך "במרגולין" -> "מרגולין"), או null. */
    fun restore(said: String, raw: String): String? {
        val w = said.trim().split(' ')
        if (w.isEmpty() || w[0].length < 2) return null
        val tok = raw.split(Regex("[\\s,.?!]+")).firstOrNull { it.length in (w[0].length + 1)..(w[0].length + 2) && it.endsWith(w[0]) } ?: return null
        val full = (listOf(tok) + w.drop(1)).joinToString(" ")
        // "במרגולין" -> "מרגולין" (בלי מילת היחס), וגם כמו שהוא
        return if (tok.length == w[0].length + 2 && tok[0] in "בלמו") full.substring(1) else full
    }

    /** השם בלי תחילית של מילת יחס במילה הראשונה ("בשקד" -> "שקד"), או null. */
    fun stripPrefix(said: String): String? {
        val t = said.trim()
        val m = Regex("^(ב|ל|מ|ה|ו|וב|ול|ומ)(\\S{2,}.*)$").find(t) ?: return null
        return m.groupValues[2]
    }
}
