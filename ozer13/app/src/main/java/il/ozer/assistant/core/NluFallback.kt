package il.ozer.assistant.core

import il.ozer.assistant.nlu.Nlu
import il.ozer.assistant.nlu.SlotResult
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale

/**
 * גיבוי סטטיסטי לכללים: כשאף כלל לא תפס בקשה, המסווג מזהה את הכוונה ו-SlotExtractor את המשבצות, והבקשה
 * נשלחת שוב למוח בניסוח שהכללים מכירים ("תעשה לי שעון שיעיר אותי עוד רבע שעה" -> "תעיר אותי בעוד 15 דקות").
 * כך הביצוע, האישורים והניסוח של התשובה נשארים של הכללים. מתחת לסף הביצוע - רק הצעה ב"לא הבנתי".
 */
class NluFallback internal constructor(private val b: Brain) {
    private var depth = 0

    /** בקשה שהמסווג בטוח בה, בניסוח שהכללים מכירים - או null. */
    fun handle(raw: String, t: String): Reply? {
        if (depth > 0 || t.isBlank()) return null
        val p = Nlu.parse(t, today())
        if (p.intent == "OUT_OF_SCOPE" || p.intent in Nlu.TRANSIT || p.confidence < Nlu.executeAt) return null
        when (p.intent) {
            "WEATHER_QUERY" -> return weather(p.slots)
            "WEB_SEARCH" -> return p.slots["query"]?.let { webSearch(it) }
        }
        val canon = canonical(p.intent, p.slots) ?: return null
        val ct = Txt.normalize(canon)
        if (ct == t) return null
        b.env.log("הבנה: \"$t\" -> \"$canon\" (${p.intent})")
        depth++
        try {
            val r = b.handleInner(canon, ct) ?: return null
            return if (notUnderstood(r)) null else r
        } finally {
            depth--
        }
    }

    /** עד שתי הצעות ל"לא הבנתי": הניסוח המובן של הכוונות הסבירות (גם מתחת לסף הביצוע). */
    fun suggestions(t: String): MutableList<String> {
        val out = ArrayList<String>()
        if (depth > 0 || t.isBlank()) return out
        val pred = Nlu.classify(t)
        for ((intent, prob) in pred.top(3)) {
            if (prob < Nlu.askAt || intent == "OUT_OF_SCOPE" || intent in Nlu.TRANSIT) continue
            val c = canonical(intent, Nlu.slots(t, intent, today())) ?: continue
            if (c != t && c !in out) out.add(c)
            if (out.size == 2) break
        }
        return out
    }

    /** הבקשה בניסוח של הכללים (ראו Suggest.KNOWN ו-Brain.help), או null כשחסר מה שצריך. */
    fun canonical(intent: String, s: SlotResult): String? = when (intent) {
        "SET_ALARM" -> s["in"]?.toLongOrNull()?.let { "תעיר אותי בעוד " + duration(it) }
            ?: at(s)?.let { "תעיר אותי " + day(s["date"]) + it }
        "SET_TIMER" -> s["duration"]?.toLongOrNull()?.let { "טיימר " + le(duration(it)) }
        "SET_REMINDER" -> s["task"]?.let { task ->
            val w = s["in"]?.toLongOrNull()?.let { "בעוד " + duration(it) }
                ?: at(s)?.let { day(s["date"]) + it }
                ?: s["date"]?.let { day(it).trim() }
            if (w == null) "תזכיר לי $task" else "תזכיר לי $w $task"
        }
        "MAKE_CALL" -> (s["phone"] ?: s["contact"]?.takeIf { !it.startsWith("@") })?.let { "תתקשר " + le(it) }
        "SEND_SMS" -> (s["phone"] ?: s["contact"]?.takeIf { !it.startsWith("@") })?.let { to ->
            "שלח הודעה " + le(to) + (s["message"]?.let { " $it" } ?: "")
        }
        "GET_TIME_DATE" -> when (s["what"]) {
            "hebrew_date" -> "מה התאריך העברי"
            "date", "weekday" -> "מה התאריך"
            else -> if (s.has("date")) "מה התאריך" else "מה השעה"
        }
        "BATTERY_STATUS" -> "כמה סוללה"
        "FLASHLIGHT" -> if (s["state"] == "off") "כבה פנס" else "הדלק פנס"
        "SET_VOLUME" -> when (s["vol_dir"]) {
            "down" -> "הנמך את הקול"
            "mute" -> "השתק"
            "vibrate" -> "מצב רטט"
            "max" -> "עוצמה מקסימלית"
            "set" -> s["level"]?.let { "עוצמה $it אחוז" }
            else -> "הגבר את הקול"
        }
        "TOGGLE_WIFI" -> "הגדרות WiFi"
        "TOGGLE_BLUETOOTH" -> "הגדרות בלוטות׳"
        "OPEN_APP" -> s["app"]?.let { "פתח את " + (APP_NAMES[it] ?: it) }
        else -> null
    }

    private fun weather(s: SlotResult): Reply {
        val q = "מזג אוויר" + (s["place"]?.let { " ב$it" } ?: "") + (WHEN[s["when"]]?.let { " $it" } ?: "")
        return Reply.fail("אין לעוזר מקור למזג האוויר בלי אינטרנט.").icon("sun").act(Action.WEB, "חיפוש בדפדפן", q, "search")
    }

    private fun webSearch(q: String): Reply =
        Reply("חיפוש באינטרנט", "search", q).act(Action.WEB, "חפש בדפדפן", q, "search")

    private fun notUnderstood(r: Reply): Boolean = r.error && r.title == "לא הבנתי"

    private fun today(): LocalDate {
        val c = b.env.now()
        return LocalDate.of(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    /** "ל" לפני מילה, "ל-" לפני ספרה. */
    private fun le(x: String): String = if (x.firstOrNull()?.isDigit() == true) "ל-$x" else "ל$x"

    /**
     * שניות -> "15 דקות", "90 דקות", "45 שניות", "דקה". תמיד יחידה אחת: הכללים קוראים "שעה ו-30 דקות" כשעה
     * (והשאר נשאר בטקסט), אבל "90 דקות" - נכון.
     */
    private fun duration(sec: Long): String = when {
        sec == 60L -> "דקה"
        sec % 60 == 0L -> "${sec / 60} דקות"
        sec == 1L -> "שנייה"
        else -> "$sec שניות"
    }

    /**
     * השעה בניסוח של הכללים. שעה שנאמרה בלי בוקר/ערב ("בשבע") - "ב-7:00", והכללים בוחרים את המופע הקרוב, כמו
     * בניסוח המקורי. שעה מפורשת - עם בוקר/צהריים/לילה, כי "ב-7:00" לבד הוא 19:00 כשכבר אחרי 7 בבוקר.
     */
    private fun at(s: SlotResult): String? {
        val t = s["time"] ?: return null
        val p = t.split(":")
        val h = p[0].toIntOrNull() ?: return null
        val m = p.getOrNull(1)?.toIntOrNull() ?: 0
        val hm = String.format(Locale.ROOT, "%d:%02d", h, m)
        if (s.meta["time_ambiguous"] == "true") return "ב-$hm"
        return "ב-" + when (h) {
            in 0..4 -> "$hm בלילה"
            in 5..11 -> "$hm בבוקר"
            12 -> "$hm בצהריים"
            else -> hm
        }
    }

    private fun day(code: String?): String = when (code) {
        null, "today" -> ""
        "tomorrow" -> "מחר "
        "day_after" -> "מחרתיים "
        "sun" -> "ביום ראשון "
        "mon" -> "ביום שני "
        "tue" -> "ביום שלישי "
        "wed" -> "ביום רביעי "
        "thu" -> "ביום חמישי "
        "fri" -> "ביום שישי "
        "sat" -> "בשבת "
        else -> ""
    }

    companion object {
        private val WHEN = mapOf(
            "now" to "עכשיו", "today" to "היום", "tonight" to "הלילה", "tomorrow" to "מחר", "weekend" to "בסוף השבוע",
            "sun" to "ביום ראשון", "mon" to "ביום שני", "tue" to "ביום שלישי", "wed" to "ביום רביעי", "thu" to "ביום חמישי",
            "fri" to "ביום שישי", "sat" to "בשבת",
        )
        private val APP_NAMES = mapOf(
            "whatsapp" to "וואטסאפ", "moovidos" to "מובידוס", "camera" to "המצלמה", "gallery" to "הגלריה",
            "settings" to "ההגדרות", "calculator" to "המחשבון", "clock" to "השעון", "calendar" to "היומן",
            "contacts" to "אנשי הקשר", "phone" to "החייגן", "messages" to "ההודעות", "chrome" to "כרום", "youtube" to "יוטיוב",
            "gmail" to "ג׳ימייל", "maps" to "מפות", "waze" to "וייז", "play_store" to "חנות Play", "files" to "הקבצים",
            "recorder" to "הרשמקול", "notes" to "הפתקים", "music" to "המוזיקה", "radio" to "הרדיו", "telegram" to "טלגרם",
            "zoom" to "זום", "spotify" to "ספוטיפיי", "facebook" to "פייסבוק", "instagram" to "אינסטגרם", "moovit" to "מוביט",
            "gett" to "גט", "pango" to "פנגו", "bit" to "ביט",
        )
    }
}
