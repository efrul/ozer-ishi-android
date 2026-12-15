package il.ozer.assistant.core

import il.ozer.assistant.nlu.SlotResult

/**
 * מה שמודל ההבנה (Gemma 3 270M מכוונן, ראו [LlmFallback]) כותב: קריאה אחת בכל שורה - `name(arg="value", ...)`,
 * או `none()` כשזו לא בקשה לעוזר. כאן: הפענוח, ולכל קריאה - הבקשה בניסוח שהכללים מכירים (או, לתחבורה, המשבצות
 * של [TransitSkills]). זהה ל-tools.py בפרויקט האימון; `LlmCallsTest` משווה מול קובץ דוגמאות שנכתב משם.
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

    /** הפעולות והפרטים שכל אחת מקבלת (כמו FUNCS ב-tools.py). */
    @JvmField
    val FUNCS: Map<String, List<String>> = linkedMapOf(
        "time" to listOf(), "date" to listOf("hebrew"), "parasha" to listOf("next"), "zmanim" to listOf("which"),
        "holiday" to listOf("name"), "daf_yomi" to listOf(), "daily" to listOf(), "agenda" to listOf("day"),
        "call" to listOf("contact", "phone"), "number" to listOf("contact"), "sms" to listOf("contact", "phone", "message"),
        "whatsapp" to listOf("contact", "message"), "recent_calls" to listOf(), "messages" to listOf(),
        "notifications" to listOf(), "reminder" to listOf("task", "time", "in", "date"), "reminders" to listOf(),
        "alarm" to listOf("time", "in", "date"), "timer" to listOf("duration"), "stopwatch" to listOf(),
        "note" to listOf("text"), "notes" to listOf(), "shopping_add" to listOf("item"), "shopping_list" to listOf(),
        "calc" to listOf("expr"), "battery" to listOf(), "battery_saver" to listOf(), "flashlight" to listOf("state"),
        "sound_mode" to listOf("mode"), "volume" to listOf("dir", "level"), "brightness" to listOf("dir", "level"),
        "music" to listOf("action"), "camera" to listOf("selfie"), "record" to listOf(), "where_am_i" to listOf(),
        "navigate" to listOf("to", "from", "mode", "app"), "open_app" to listOf("app"), "wifi" to listOf("state"),
        "bluetooth" to listOf("state"), "read_screen" to listOf(), "my_commands" to listOf(), "my_tools" to listOf(),
        "my_rules" to listOf(), "help" to listOf(), "new_command" to listOf("phrase", "action"),
        "minyan" to listOf("prayer", "place"), "wiki" to listOf("query"), "weather" to listOf("place", "when"),
        "web_search" to listOf("query"),
        "departures" to listOf("line", "stop", "stop_code", "direction", "time", "date"),
        "route" to listOf("to", "from", "time", "date", "arrive_by"), "nearby_stops" to listOf("place"),
        "search_stop" to listOf("stop", "stop_code"), "line_info" to listOf("line", "direction", "via", "operator"),
        "schedule" to listOf("line", "which", "stop", "stop_code", "direction", "date"),
        "transit_dial" to listOf("line", "stop", "stop_code"), "none" to listOf(),
    )

    /** קריאות תחבורה -> הכוונה של [TransitSkills] (הן לא עוברות דרך ניסוח, כי המשבצות כבר מפוענחות). */
    @JvmField
    val TRANSIT: Map<String, String> = mapOf(
        "departures" to "GET_DEPARTURES", "route" to "FIND_ROUTE", "nearby_stops" to "NEARBY_STOPS",
        "search_stop" to "SEARCH_STOP", "line_info" to "LINE_INFO", "schedule" to "LINE_SCHEDULE",
        "transit_dial" to "TRANSIT_DIAL",
    )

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

    private fun le(x: String) = if (x.firstOrNull()?.isDigit() == true) "ל-$x" else "ל$x"
    private fun mi(x: String) = if (x.firstOrNull()?.isDigit() == true) "מ-$x" else "מ$x"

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

    private fun whenHe(c: Call): String? {
        c["in"]?.let { i -> return durHe(i)?.let { "בעוד $it" } }
        val day = DAYS[c["date"] ?: "today"] ?: ""
        c["time"]?.let { t -> return atHe(t)?.let { day + it } }
        return day.trim().ifEmpty { null }
    }

    private val PLACE = mapOf("@HOME" to "הביתה", "@WORK" to "לעבודה")

    /** הבקשה בניסוח של הכללים, או null כשחסר פרט הכרחי (או none). */
    @JvmStatic
    fun canonical(c: Call): String? {
        val g = c::get
        return when (c.name) {
            "time" -> "מה השעה"
            "date" -> if (g("hebrew") == "yes") "מה התאריך העברי" else "מה התאריך"
            "parasha" -> if (g("next") == "yes") "מה פרשת השבוע הבא" else "מה פרשת השבוע"
            "zmanim" -> when (g("which")) {
                "sunrise" -> "מתי הזריחה"; "sunset" -> "מתי השקיעה"; "candles" -> "מתי הדלקת נרות"
                "havdala" -> "מתי יוצאת שבת"; else -> "זמני היום"
            }
            "holiday" -> g("name")?.let { "כמה ימים " + le(it) }
            "daf_yomi" -> "מה הדף היומי"
            "daily" -> "בוקר טוב"
            "agenda" -> when (g("day")) { "tomorrow" -> "מה יש לי מחר"; "week" -> "מה יש לי השבוע"; else -> "מה יש לי היום" }
            "call" -> (g("phone") ?: g("contact"))?.let { "תתקשר " + le(it) }
            "number" -> g("contact")?.let { "מה המספר של $it" }
            "sms" -> (g("phone") ?: g("contact"))?.let { "שלח הודעה " + le(it) + (g("message")?.let { m -> " $m" } ?: "") }
            "whatsapp" -> g("contact")?.let { "שלח בוואטסאפ " + le(it) + (g("message")?.let { m -> " $m" } ?: "") }
            "recent_calls" -> "מי התקשר"
            "messages" -> "יש לי הודעות חדשות"
            "notifications" -> "מה ההתראות שלי"
            "reminder" -> g("task")?.let { task -> whenHe(c)?.let { "תזכיר לי $it $task" } ?: "תזכיר לי $task" }
            "reminders" -> "מה התזכורות"
            "alarm" -> whenHe(c)?.takeIf { g("in") != null || g("time") != null }?.let { "תעיר אותי $it" }
            "timer" -> durHe(g("duration"))?.let { "טיימר " + le(it) }
            "stopwatch" -> "הפעל סטופר"
            "note" -> g("text")?.let { "רשום פתק $it" }
            "notes" -> "מה רשמתי"
            "shopping_add" -> g("item")?.let { "תוסיף $it לרשימת הקניות" }
            "shopping_list" -> "הצג את רשימת הקניות"
            "calc" -> g("expr")?.let { "כמה זה $it" }
            "battery" -> "כמה סוללה"
            "battery_saver" -> "הגדרות חיסכון בסוללה"
            "flashlight" -> if (g("state") == "off") "כבה את הפנס" else "הדלק פנס"
            "sound_mode" -> when (g("mode")) {
                "silent" -> "מצב שקט"; "vibrate" -> "מצב רטט"; "ring" -> "הפעל צלצול"; "dnd" -> "נא לא להפריע"; else -> null
            }
            "volume" -> when (g("dir")) {
                "set" -> g("level")?.let { "עוצמה $it אחוז" }
                "down" -> "הנמך את הקול"; "mute" -> "השתק"; "max" -> "עוצמה מקסימלית"; else -> "הגבר את הקול"
            }
            "brightness" -> when (g("dir")) {
                "set" -> g("level")?.let { "בהירות $it אחוז" }
                "down" -> "תוריד את הבהירות"; else -> "תעלה את הבהירות"
            }
            "music" -> when (g("action")) { "pause" -> "השהה"; "next" -> "השיר הבא"; "stop" -> "עצור את המוזיקה"; else -> "נגן מוזיקה" }
            "camera" -> if (g("selfie") == "yes") "צלם סלפי" else "צלם תמונה"
            "record" -> "תקליט"
            "where_am_i" -> "איפה אני"
            "navigate" -> g("to")?.let { t ->
                val to = PLACE[t] ?: le(t)
                val from = g("from")
                var s = if (from == null || from == "@HERE") "נווט $to" else "נווט ${mi(from)} $to"
                if (g("mode") == "walk") s += " ברגל"
                g("app")?.let { s += " עם $it" }
                s
            }
            "open_app" -> g("app")?.let { "פתח את $it" }
            "wifi" -> "הגדרות WiFi"
            "bluetooth" -> "הגדרות בלוטות׳"
            "read_screen" -> "הקרא את המסך"
            "my_commands" -> "הפקודות שלי"
            "my_tools" -> "הכלים שלי"
            "my_rules" -> "הכללים שלי"
            "help" -> "עזרה"
            "new_command" -> {
                val p = g("phrase"); val a = g("action")
                if (p != null && a != null) "כשאני אומר $p תעשה $a" else "הוסף פקודה"
            }
            "minyan" -> ("מניין " + (g("prayer") ?: "")).trim() + (g("place")?.let { " ב$it" } ?: "")
            "wiki" -> g("query")?.let { "מה זה $it" }
            "weather" -> "מזג אוויר" + (g("place")?.let { " ב$it" } ?: "")
            "web_search" -> g("query")?.let { "חפש באינטרנט $it" }
            "departures" -> {
                val where = g("stop_code") ?: g("stop")
                val line = g("line")
                when {
                    line != null && where != null -> "מתי מגיע קו $line לתחנה $where"
                    line != null && g("direction") != null -> "מתי מגיע קו $line לכיוון ${g("direction")}"
                    where == null || where == "@HERE" ->
                        if (line != null) "מתי מגיע קו $line לתחנה הקרובה" else "מתי האוטובוס הבא בתחנה הקרובה"
                    else -> "מתי האוטובוס הבא בתחנה $where"
                }
            }
            "route" -> g("to")?.let { t ->
                val to = PLACE[t] ?: le(t)
                val fr = g("from")
                if (fr != null && fr != "@HERE") "איך מגיעים באוטובוס ${mi(fr)} $to" else "איך מגיעים באוטובוס $to"
            } ?: "איך מגיעים באוטובוס"
            "nearby_stops" -> g("place").let { if (it == null || it == "@HERE") "תחנות קרובות" else "תחנות ליד $it" }
            "search_stop" -> (g("stop_code") ?: g("stop"))?.let { "חפש תחנה $it" }
            "line_info" -> g("line")?.let { "לאן נוסע קו $it" + (g("operator")?.let { o -> " של $o" } ?: "") }
            "schedule" -> g("line")?.let { "מתי האוטובוס " + (if (g("which") == "first") "הראשון" else "האחרון") + " של קו $it" }
            "transit_dial" -> {
                val w = g("stop_code") ?: g("stop")
                val line = g("line")
                if (line != null && w != null) "חייג למוקד של קו $line בתחנה $w" else null
            }
            else -> null
        }
    }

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
                else -> s[k] = v
            }
        }
        return s
    }
}
