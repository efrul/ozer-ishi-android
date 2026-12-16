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

    /**
     * מה שהמסווג חשב שביקשו כשלא היה בטוח מספיק כדי לבצע (ראו [sureAt]) - בניסוח של הכללים. המוח מציע אותו
     * בכפתור ("התכוונת ל…?") במקום לבצע.
     */
    @JvmField var offered: String? = null

    /** בתוך הרצה חוזרת של בקשה שהמסווג ניסח. */
    fun busy(): Boolean = depth > 0

    /**
     * בקשה שהמסווג בטוח בה, בניסוח שהכללים מכירים - או null. first = לפני הכללים (ההגדרה "ישר מודל"): שם לא
     * מציעים חיפוש באינטרנט על כל משפט שהמסווג לא מכיר - קודם שהכללים ינסו.
     */
    @JvmOverloads
    fun handle(raw: String, t: String, first: Boolean = false): Reply? {
        offered = null
        if (depth > 0 || t.isBlank()) return null
        val p = Nlu.parse(t, today())
        if (p.intent == "OUT_OF_SCOPE" || p.intent in Nlu.TRANSIT || p.confidence < Nlu.executeAt) return null
        when (p.intent) {
            "WEATHER_QUERY" -> return if (first) null else weather(p.slots)
            "WEB_SEARCH" -> return if (first) null else p.slots["query"]?.let { webSearch(it) }
        }
        if (opposite(t, p.intent)) return null
        val canon = canonical(p.intent, p.slots) ?: return null
        val ct = Txt.normalize(canon)
        if (ct == t) return null
        if (p.confidence < sureAt(p.intent) || shaky(t, p.intent, ct)) {
            offered = canon
            return null
        }
        b.env.log("הבנה: \"$t\" -> \"$canon\" (${p.intent})")
        depth++
        try {
            val r = b.handleInner(canon, ct) ?: return null
            if (notUnderstood(r)) return null
            b.via = (if (first) "first:" else "") + "nlu:" + p.intent + ":" + String.format(Locale.ROOT, "%.2f", p.confidence)
            return r
        } finally {
            depth--
        }
    }

    /**
     * הביטחון שממנו המסווג מבצע בעצמו. שיחה והודעה - מהסף הרגיל, כי הכללים שואלים "להתקשר ל…?" לפני הביצוע.
     * שאלה שרק עונים עליה (שעה, סוללה) - מ-0.9. פעולה שמשנה משהו בלי לשאול (שעון מעורר, טיימר, תזכורת,
     * עוצמה, פתיחת אפליקציה) - רק מ-0.95. פנס - אף פעם: "תדליק את האור בסלון" נשמע למסווג כמו פנס.
     * מתחת לסף - הצעה בכפתור. המספרים עצמם בקובץ הכלים ([ToolBook], sure).
     */
    internal fun sureAt(intent: String): Double = ToolBook.current().sureAt(intent)

    /**
     * בקשה שהפועל שלה הפוך ממה שהמסווג זיהה: "אל תעיר אותי", "תמחק את התזכורת", "תכבה את הטיימר". המסווג
     * רואה רק את הנושא (שעון, תזכורת) ולא את השלילה - אז לא מבצעים וגם לא מציעים את ההפך.
     */
    internal fun opposite(t: String, intent: String): Boolean {
        if (NEGATION.containsMatchIn(t)) return true
        if (intent in CREATES && UNDO_VERB.containsMatchIn(t)) return true
        if (intent == "SEND_SMS" && (EMAIL.containsMatchIn(t) || PARCEL.containsMatchIn(t))) return true
        if (intent == "SET_VOLUME" && DeviceSkills.notSound(t)) return true
        return false
    }

    /**
     * משפט שהמסווג בטוח בו אבל השעה שבו לא באמת שעה: "אחד ועוד אחד תעיר" הוא חשבון עם מילה של שעון מעורר.
     * שם לא קובעים שעון, טיימר או תזכורת לבד - רק מציעים בכפתור. כך גם כשבבקשה יש "כל יום שישי" או "שעה לפני
     * שבת" והניסוח של המסווג איבד אותם: תזכורת חד-פעמית במקום קבועה היא לא מה שביקשו.
     */
    internal fun shaky(t: String, intent: String, canon: String = ""): Boolean =
        intent in CLOCK && (SUM.containsMatchIn(t) || (LOST.containsMatchIn(t) && !LOST.containsMatchIn(canon)))

    /** עד שתי הצעות ל"לא הבנתי": הניסוח המובן של הכוונות הסבירות (גם מתחת לסף הביצוע). */
    fun suggestions(t: String): MutableList<String> {
        val out = ArrayList<String>()
        if (depth > 0 || t.isBlank()) return out
        val pred = Nlu.classify(t)
        for ((intent, prob) in pred.top(3)) {
            if (prob < Nlu.askAt || intent == "OUT_OF_SCOPE" || intent in Nlu.TRANSIT) continue
            if (opposite(t, intent)) continue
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
            "up" -> "הגבר את הקול"
            else -> null   // בלי כיוון לא מנחשים "להגביר"
        }
        "TOGGLE_WIFI" -> "הגדרות WiFi"
        "TOGGLE_BLUETOOTH" -> "הגדרות בלוטות׳"
        "OPEN_APP" -> s["app"]?.let { "פתח את " + (APP_NAMES[it] ?: it) }
        else -> null
    }

    private fun weather(s: SlotResult): Reply {
        val q = "מזג אוויר" + (s["place"]?.let { " ב$it" } ?: "") + (WHEN[s["when"]]?.let { " $it" } ?: "")
        return NoSkill.weather(q)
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
        private val NEGATION = Regex("^(אל(?! תשכח| תיתן לי לשכוח| תתן לי לשכוח)|לא|בלי|אסור) ")
        private val CREATES = setOf("SET_ALARM", "SET_TIMER", "SET_REMINDER", "MAKE_CALL", "SEND_SMS", "OPEN_APP")
        // הפועל של הבקשה (בתחילתה), לא "לכבות" בתוך מה שצריך להזכיר: "תזכיר לי לכבות את התנור" היא תזכורת
        private val UNDO_VERB = Regex(
            "^(?:בבקשה |אפשר |אני רוצה |אני צריך |אני צריכה )?(?:מחק|תמחק|תמחוק|למחוק|בטל|תבטל|לבטל|הסר|תסיר|להסיר|כבה|תכבה|לכבות|תפסיק|הפסק|" +
                "להפסיק|תעצור|עצור|לעצור|תסגור|סגור|לסגור|תנתק|נתק|לנתק|תשתיק|השתק)( |$)"
        )
        private val CLOCK = setOf("SET_ALARM", "SET_TIMER", "SET_REMINDER")
        private const val NUM = "(?:\\d+|אחד|אחת|שתיים|שתים|שניים|שלוש|שלושה|ארבע|ארבעה|חמש|חמישה|שש|שישה|שבע|שבעה|שמונה|" +
            "תשע|תשעה|עשר|עשרה|עשרים|שלושים|ארבעים|חמישים|מאה)"
        private val LOST = Regex("(^| )(כל (יום|שבוע|חודש|בוקר|ערב|לילה|שעה|שעתיים|כמה)|לפני (ה?שבת|ה?חג|ה?שקיעה|ה?זריחה|הדלקת נרות|צאת))( |$)")
        private val SUM = Regex("(^| )$NUM (ועוד|פלוס|פחות|מינוס|כפול|חלקי) $NUM( |$)")
        private val EMAIL = Regex("(^| )(ב|ל|ה)?(מייל|אימייל|אי מייל|דוא\"ל|דואל|מיילים)( |$)")
        /** "תשלח חבילה לאמא", "שלח פקס למשרד": שולחים דבר שהוא לא הודעה, והעוזר לא שולח דברים כאלה. */
        private val PARCEL = Regex("^(שלח|תשלח|שלחי|תשלחי|תשלחו|לשלוח)( לי)? (ה)?(חבילה|חבילות|פקס|מכתב|מכתבים|גלויה|פרחים|זר|משלוח|מתנה|דואר)( |$)")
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
