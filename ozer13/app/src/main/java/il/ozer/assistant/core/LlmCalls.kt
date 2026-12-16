package il.ozer.assistant.core

import il.ozer.assistant.nlu.SlotResult

/**
 * מה שמודל ההבנה (Gemma 3 270M מכוונן, ראו [LlmFallback]) כותב: קריאה אחת בכל שורה - `name(arg="value", ...)`,
 * או `none()` כשזו לא בקשה לעוזר. כאן: הפענוח והעזרים לניסוח (שעה, משך, מקום). אילו קריאות יש ומה כל אחת מפעילה -
 * בקובץ הכלים ([ToolBook], ozer-tools.json): לכל קריאה הבקשה בניסוח שהכללים מכירים (או, לתחבורה, המשבצות של
 * [TransitSkills]). הקובץ המובנה זהה ל-tools.py בפרויקט האימון; `LlmCallsTest` משווה מול קובץ דוגמאות שנכתב משם.
 * מוסכמות: שעה "H:MM" כשלא נאמר בוקר/ערב, "HH:MM" כשנאמר; date = today|tomorrow|day_after|sun..sat;
 * משכים "20m", "1h30m", "45s"; מקומות @HERE @HOME @WORK.
 */
object LlmCalls {
    class Call(val name: String, val args: Map<String, String>) {
        operator fun get(k: String): String? = args[k]?.takeIf { it.isNotEmpty() }
        override fun equals(other: Any?) = other is Call && other.name == name && other.args == args
        override fun hashCode() = name.hashCode() * 31 + args.hashCode()
        override fun toString() = name + "(" + args.entries.joinToString(", ") { "${it.key}=\"${it.value}\"" } + ")"
    }

    /**
     * הפעולות והפרטים שכל אחת מקבלת (כמו FUNCS ב-tools.py) - מתוך קובץ הכלים ([ToolBook]): הקובץ המובנה זהה
     * ל-tools.py, וקובץ שיובא יכול לבוא עם מודל שאומן על פעולות אחרות.
     */
    @JvmStatic
    val FUNCS: Map<String, List<String>> get() = ToolBook.current().funcs

    private val CALL = Regex("^([a-z_]+)\\((.*)\\)$")
    private val ARG = Regex("([a-z_]+)=\"((?:[^\"\\\\]|\\\\.)*)\"")

    /** שורה אחת -> קריאה, או null כשהיא לא תקינה (שם או פרט לא מוכרים). */
    @JvmStatic
    fun parse(line: String): Call? {
        val m = CALL.matchEntire(line.trim()) ?: return null
        val name = m.groupValues[1]
        val allowed = FUNCS[name] ?: return null
        val args = LinkedHashMap<String, String>()
        for (a in ARG.findAll(m.groupValues[2])) args[a.groupValues[1]] = a.groupValues[2]
        if (args.keys.any { it !in allowed }) return null
        return Call(name, args)
    }

    /** כל הפלט -> קריאות, או null כשאחת השורות לא תקינה או שאין אף אחת. */
    @JvmStatic
    fun parseAll(text: String): List<Call>? {
        val out = ArrayList<Call>()
        for (line in text.trim().split("\n")) {
            if (line.isBlank()) continue
            out.add(parse(line) ?: return null)
        }
        return out.ifEmpty { null }
    }

    private val PLACE_WORDS = mapOf(
        "@HOME" to setOf("הבית", "בית", "הביתה", "ביתי", "הבית שלי", "בית שלי"),
        "@WORK" to setOf("העבודה", "עבודה", "העבודה שלי", "המשרד", "משרד"),
        "@HERE" to setOf("כאן", "פה", "המקום שלי", "המיקום שלי", "איפה שאני", "הנה"),
    )
    private val PLACE_ARGS = setOf("to", "from", "place", "stop")

    /** מילות מקום -> הסימנים (הבית -> @HOME), ובלי קריאה שחוזרת מיד על הקודמת. */
    @JvmStatic
    fun normalize(calls: List<Call>): List<Call> {
        val out = ArrayList<Call>()
        for (c in calls) {
            val a = LinkedHashMap(c.args)
            for (k in a.keys.toList()) {
                if (k !in PLACE_ARGS) continue
                val v = a[k]!!.trim()
                for ((mark, words) in PLACE_WORDS) if (v in words) a[k] = mark
            }
            val n = Call(c.name, a)
            if (out.isNotEmpty() && out.last() == n) continue
            out.add(n)
        }
        return out
    }

    internal fun le(x: String) = if (x.firstOrNull()?.isDigit() == true) "ל-$x" else "ל$x"
    internal fun mi(x: String) = if (x.firstOrNull()?.isDigit() == true) "מ-$x" else "מ$x"

    private val DUR = Regex("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?")

    /** "1h30m" -> "90 דקות", "20m" -> "20 דקות", "45s" -> "45 שניות", "1h" -> "שעה". */
    @JvmStatic
    fun durHe(d: String?): String? {
        val m = DUR.matchEntire(d ?: "") ?: return null
        if (m.groupValues.drop(1).all { it.isEmpty() }) return null
        val (h, mn, s) = m.groupValues.drop(1).map { it.toLongOrNull() ?: 0L }
        val sec = h * 3600 + mn * 60 + s
        return when {
            sec == 3600L -> "שעה"
            sec == 60L -> "דקה"
            sec % 60 == 0L -> "${sec / 60} דקות"
            else -> "$sec שניות"
        }
    }

    private val DAYS = mapOf(
        "today" to "", "tomorrow" to "מחר ", "day_after" to "מחרתיים ", "sun" to "ביום ראשון ", "mon" to "ביום שני ",
        "tue" to "ביום שלישי ", "wed" to "ביום רביעי ", "thu" to "ביום חמישי ", "fri" to "ביום שישי ", "sat" to "בשבת ",
    )
    private val TIME = Regex("(\\d{1,2}):(\\d{2})")
    private val NOT_PLACE = Regex(
        "(ב|ל|מ)?(מחר|מחרתיים|היום|עכשיו|הערב|הלילה|הבוקר|בוקר|ערב|צהריים|לילה|אתמול|שבוע הבא)( בבוקר| בערב| בצהריים| בלילה)?"
    )

    /** "7:30" (לא נאמר בוקר/ערב) -> "ב-7:30"; "07:30" -> "ב-7:30 בבוקר"; "19:30" -> "ב-19:30" (כמו NluFallback.at). */
    @JvmStatic
    fun atHe(t: String?): String? {
        val m = TIME.matchEntire(t ?: "") ?: return null
        val h = m.groupValues[1].toInt()
        val hm = "$h:${m.groupValues[2]}"
        if (m.groupValues[1].length == 1) return "ב-$hm"
        return when {
            h <= 4 -> "ב-$hm בלילה"
            h <= 11 -> "ב-$hm בבוקר"
            h == 12 -> "ב-$hm בצהריים"
            else -> "ב-$hm"
        }
    }

    internal fun whenHe(c: Call): String? {
        c["in"]?.let { i -> return durHe(i)?.let { "בעוד $it" } }
        val day = DAYS[c["date"] ?: "today"] ?: ""
        c["time"]?.let { t -> return atHe(t)?.let { day + it } }
        return day.trim().ifEmpty { null }
    }

    internal val PLACE = mapOf("@HOME" to "הביתה", "@WORK" to "לעבודה")

    /** הבקשה בניסוח של הכללים, או null כשחסר פרט הכרחי (או none) - לפי קובץ הכלים ([ToolBook.say]). */
    @JvmStatic
    fun canonical(c: Call): String? = ToolBook.current().say(c)

    /** קריאת תחבורה -> המשבצות כמו ש-SlotExtractor כותב אותן (שעה "HH:MM" ו-time_ambiguous כשלא נאמר בוקר/ערב). */
    @JvmStatic
    fun slots(c: Call): SlotResult {
        val s = SlotResult()
        for ((k, v) in c.args) {
            if (v.isEmpty()) continue
            when (k) {
                "time" -> {
                    val m = TIME.matchEntire(v) ?: continue
                    s["time"] = m.groupValues[1].padStart(2, '0') + ":" + m.groupValues[2]
                    if (m.groupValues[1].length == 1) s.meta["time_ambiguous"] = "true"
                }
                "arrive_by" -> if (v == "yes") s["arrive_by"] = "true"
                // המודל לפעמים שם את היום ("מחר") במוצא או ביעד: זה לא מקום
                "from", "to", "stop", "place", "direction", "via" -> if (!NOT_PLACE.matches(v)) s[k] = v
                else -> s[k] = v
            }
        }
        return s
    }
}
