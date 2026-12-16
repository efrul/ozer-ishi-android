package il.ozer.assistant.core

import il.ozer.assistant.nlu.Moovidos
import il.ozer.assistant.nlu.Moovidos.objects
import il.ozer.assistant.nlu.Moovidos.str
import il.ozer.assistant.nlu.Moovidos.strings
import il.ozer.assistant.nlu.Nlu
import il.ozer.assistant.nlu.SlotResult
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

/**
 * תחבורה ציבורית דרך מובידוס: זמני יציאה, מסלול, תחנות קרובות, חיפוש תחנה, מידע על קו, לוח זמנים וחיוג למוקד.
 *
 * מי מחליט שזו שאלת תחבורה: מסווג הכוונות ({@link Nlu}) - כוונת תחבורה שמחזיקה את רוב ההסתברות, ועוגן במשפט
 * (מילת תחבורה, מספר קו או קוד תחנה, או שאלה שממשיכה שיחה על תחבורה). את המשבצות (קו, תחנה, יעד, שעה...)
 * מחלץ SlotExtractor. השאילתות - דרך Env.moovidos (ב-sys: Intent עם PendingIntent לתשובה).
 *
 * כמו בשאר המוח: בחירות וצ'יפים שולחים בקשה מלאה ("מתי האוטובוס הבא בתחנה 2186"), כך שהם עובדים גם בלחיצה
 * מאוחרת; תשובה קולית קצרה לשאלה "לאיזה כיוון?" נתפסת דרך choices.
 */
class TransitSkills internal constructor(private val b: Brain) {
    private val env: Env get() = b.env

    // ---------- הקשר ----------
    private class Stop(val code: String, val name: String, val nearMe: Boolean = false, val nearPlace: String? = null) {
        fun label(): String = if (name.isNotEmpty()) name else "תחנה $code"
    }

    private var lastStop: Stop? = null
    private var lastLine: String? = null
    private var lastAt = Long.MIN_VALUE / 2

    /** השאלה הקודמת (כוונה ומשבצות) - לשאלת המשך קצרה ("ומה עם קו 18?", "ומחר?"). */
    private var lastIntent: String? = null
    private var lastSlots: SlotResult? = null

    /** תשובות אפשריות לשאלה שנשאלה ("גילה" -> הבקשה המלאה), ומתי נשאלה. */
    private var choices: Map<String, String> = emptyMap()
    private var choicesAt = 0L

    /** שאלה שנשאלה על פרט חסר ("לאן?", "מאיזו תחנה?"): התשובה הקצרה הבאה ממלאת אותו. */
    private class Asked(val intent: String, val slots: SlotResult, val key: String, val at: Long)
    private var asked: Asked? = null
    private var currentIntent: String? = null
    private var currentSlots: SlotResult? = null

    /** בקשה שמחכה למיקום (אחרי LOCATE), ומיקום טרי שהתקבל. */
    private var waiting: String? = null
    private var fix: DoubleArray? = null

    /** כמה שאילתות נשלחו (לבדיקות ולמעקב אחרי המכסה של מובידוס). */
    var queries = 0
        private set

    private class Fail(val reply: Reply) : RuntimeException()

    // ================================================================== כניסה

    /** תשובה לבקשת תחבורה, או null אם זו לא בקשת תחבורה (וממשיכים לכללים הבאים). */
    fun handle(t: String, raw: String): Reply? {
        val choice = pendingChoice(t)
        val text = choice ?: lineAtStop(t) ?: t
        val today = now().toLocalDate()
        if (choice == null && BARE.matches(t.trim()) && env.moovidosApp()) return bare()
        if (choice == null) {
            pendingAsk(t, today)?.let { (intent, s) -> return answer(intent, s, raw) }
            followUp(t, today)?.let { (intent, s) -> return answer(intent, s, raw) }
        }
        val p = Nlu.classify(text)
        // האם זו שאלת תחבורה (mass) - לפי המודל שבשימוש; איזו - לפי המסווג הקטן (Nlu.transitSplit)
        val pt = Nlu.classifyTransitIntent(text)
        var (ti, tp) = Nlu.TRANSIT.map { it to pt.prob(it) }.maxByOrNull { it.second }!!
        val mass = Nlu.TRANSIT.sumOf { p.prob(it) }
        var s = Nlu.slots(text, ti, today)
        val words = TRANSIT_WORD.containsMatchIn(text) && !NOT_TRANSIT.containsMatchIn(text)
        val anchor = words || s.has("line") || s.has("stop_code")
        val recent = env.elapsed() - lastAt < CONTEXT_MS
        // המבנה של המשפט ("קו N בתחנה X", "מ-X ל-Y") - לפני המסווג, שלא מכיר את השמות
        val parsed = if (words || recent) TransitNames.parse(text) else null
        val refined = if (parsed != null) refine(ti, s, parsed, words || recent) else null
        if (refined != null) {
            ti = refined.first
            s = refined.second
        }
        val accept = choice != null || refined != null ||
            (mass >= 0.5 && anchor) ||
            (recent && p.intent in Nlu.TRANSIT && p.confidence >= 0.5)
        if (!accept) return null
        // "איך מגיעים לחיפה" בלי מילת תחבורה - זה ניווט (DeviceSkills.navigate), לא שאלה למובידוס.
        // "נווט ..." - רק מסלול (ואת "נווט לחיפה במובידוס" פותח הניווט, עם האפליקציה שנאמרה)
        if (ti == "FIND_ROUTE" && !words && choice == null && refined == null) return null
        if (NAV_VERB.containsMatchIn(t) && (ti != "FIND_ROUTE" || !words)) return null
        env.log("תחבורה: $ti (${"%.2f".format(Locale.ROOT, tp)}) ${s.values}")
        return answer(ti, s, raw)
    }

    /**
     * "74 בגן הפעמון" - מספר של קו ושם של תחנה, בלי המילה "קו": מחזיר "קו 74 בגן הפעמון". רק אחרי שאלת תחבורה,
     * או כשבמובידוס יש תחנה בשם הזה - "5 בצהריים" ו"20 באוקטובר" הם לא תחנות.
     */
    private fun lineAtStop(t: String): String? {
        val m = LINE_AT.matchEntire(t.trim().trimEnd('?', '.', '!')) ?: return null
        val line = m.groupValues[1]
        val place = m.groupValues[2]
        if (NOT_STOP.containsMatchIn(place) || TRANSIT_WORD.containsMatchIn(t) || !env.moovidosApp()) return null
        val recent = lastAt > 0 && env.elapsed() - lastAt < CONTEXT_MS
        if (!recent) {
            val found = try { findStop(listOf(place), line, t) } catch (e: Fail) { null }
            if (found == null) return null
        }
        return "קו $line ב$place"
    }

    /** המשבצות לפי המבנה שנמצא ({@link TransitNames}): מחליפות את של המסווג. null = אין מה לשנות. */
    private fun refine(ti: String, s: SlotResult, p: TransitNames.Parsed, ok: Boolean): Pair<String, SlotResult>? {
        if (!ok) return null
        // "האם קו 18 עובר בקניון מלחה" - שאלה על הקו (via), לא זמני יציאה
        if (ti == "LINE_INFO" && s.has("via")) return null
        if (p.route) {
            val r = SlotResult()
            p.from?.let { if (it != "@HERE") r["from"] = it }
            r["to"] = p.to!!
            for (k in listOf("time", "date", "arrive_by", "display")) s[k]?.let { r[k] = it }
            s.meta["time_ambiguous"]?.let { r.meta["time_ambiguous"] = it }
            return "FIND_ROUTE" to r
        }
        val r = SlotResult()
        for ((k, v) in s.values) {
            if (k == "direction" || p.lineStop && (k == "stop" || k == "stop_code")) continue
            r[k] = v
        }
        for ((k, l) in s.alts) if (r.has(k) && k != "stop") l.forEach { r.alt(k, it) }
        r.meta.putAll(s.meta)
        if (p.lineStop) {
            if (p.stopCode != null) r["stop_code"] = p.stopCode!! else r["stop"] = p.stop!!
            s["direction"]?.let { r["direction"] = it }
            val intent = when {
                ti == "LINE_SCHEDULE" || ti == "TRANSIT_DIAL" -> ti
                s.has("line") || ti != "FIND_ROUTE" -> "GET_DEPARTURES"
                else -> return null
            }
            return intent to r
        }
        if (p.direction != null && s.has("line")) {
            r["direction"] = s["direction"] ?: p.direction!!
            return (if (ti == "FIND_ROUTE" || ti == "NEARBY_STOPS" || ti == "SEARCH_STOP") "LINE_INFO" else ti) to r
        }
        return null
    }

    /** תשובה לשאלה "לאן?" / "מאיזו תחנה?" ששאלתי: "לקניון מלחה", "סילבר", "3519". */
    private fun pendingAsk(t: String, today: LocalDate): Pair<String, SlotResult>? {
        val a = asked ?: return null
        asked = null
        if (env.elapsed() - a.at > CHOICE_MS) return null
        val v0 = t.trim().trimEnd('?', '.', '!').trim()
        if (v0.isEmpty() || v0.split(' ').size > 6) return null
        val p = Nlu.classify(t)
        if (p.intent !in Nlu.TRANSIT && p.intent != "OUT_OF_SCOPE" && p.confidence >= Nlu.executeAt) return null
        val v = v0.replaceFirst(Regex("^(אל |עד |ל|ב|מ)?(ה)?(תחנה|תחנת)\\s+"), "")
            .replaceFirst(Regex("^(אל |עד |לכיוון )"), "")
            .let { if (it != v0) it else it.replaceFirst(Regex("^[לבמ](?=\\S{2,})"), "") }
            .trim()
        if (v.isEmpty()) return null
        val s = SlotResult()
        for ((k, x) in a.slots.values) s[k] = x
        s.meta.putAll(a.slots.meta)
        when {
            a.key == "stop" && v.matches(Regex("\\d{3,6}")) -> s["stop_code"] = v
            a.key == "to" && v.matches(Regex("^(ה)?(בית|ביתה|בית שלי)$")) -> s["to"] = "@HOME"
            else -> s[a.key] = v
        }
        return a.intent to s
    }

    /** "אוטובוס", "תחבורה ציבורית" לבד: מה אפשר לשאול. */
    private fun bare(): Reply {
        val r = Reply("מה לבדוק בתחבורה ציבורית?").asking().icon("navigation")
        r.text += "\nאפשר לשאול למשל \"מתי מגיע קו 18 לתחנה קניון מלחה\", \"איך מגיעים באוטובוס לגילה\" או \"תחנות קרובות\"."
        r.speech = "מה לבדוק? אפשר לשאול מתי מגיע קו לתחנה, איך מגיעים באוטובוס, או על תחנות קרובות."
        r.act(Action.SAY, "האוטובוס הבא", "מתי האוטובוס הבא בתחנה הקרובה", "schedule")
        r.act(Action.SAY, "תחנות קרובות", "תחנות קרובות", "location")
        r.act(Action.SAY, "הביתה באוטובוס", "איך מגיעים באוטובוס הביתה", "navigation")
        return r
    }

    private fun askFor(q: String, hint: String?, key: String): Reply {
        val i = currentIntent
        val sl = currentSlots
        if (i != null && sl != null) asked = Asked(i, sl, key, env.elapsed())
        return ask(q, hint)
    }

    private fun answer(intent: String, s: SlotResult, raw: String): Reply? {
        if (!env.moovidosApp()) {
            if (intent == "FIND_ROUTE") return null // הניווט יפתח אפליקציית תחבורה ציבורית אחרת
            return Reply.fail("כדי לענות על שאלות על קווים, תחנות וזמני יציאה צריך את האפליקציה מובידוס (להתקין או לעדכן).")
                .icon("navigation")
        }
        return try {
            run(intent, s, raw).also {
                lastIntent = intent
                lastSlots = s
            }
        } catch (f: Fail) {
            f.reply
        }
    }

    /**
     * שאלת המשך קצרה, עד 10 דקות אחרי תשובת תחבורה: "ומה עם קו 18?", "ובתחנה 3519?", "ומחר?", "ולכיוון רמות?".
     * הכוונה - של השאלה הקודמת; המשבצות - הקודמות, ומה שנאמר עכשיו מחליף אותן. רק כשהמשפט קצר, המסווג לא בטוח
     * שזו בקשה מסוג אחר ("ומה השעה?"), ומה שנאמר שייך לכוונה הקודמת. שם חופשי (תחנה, יעד) - רק אחרי ב/ל/מ/ליד.
     */
    private fun followUp(t: String, today: LocalDate): Pair<String, SlotResult>? {
        val intent = lastIntent ?: return null
        val prev = lastSlots ?: return null
        if (env.elapsed() - lastAt >= CONTEXT_MS) return null
        val m = FOLLOW_UP.find(t) ?: return bareDirection(t, intent, prev)
        val rest = t.substring(m.range.last + 1).trim().trimEnd('?', '.', '!').trim()
        if (rest.isEmpty() || rest.split(' ').size > 4) return null
        val p = Nlu.classify(t)
        if (p.intent !in Nlu.TRANSIT && p.intent != "OUT_OF_SCOPE" && p.confidence >= Nlu.executeAt) return null
        val now = Nlu.slots(rest, intent, today)
        val keys = FOLLOW_KEYS[intent] ?: return null
        val said = now.values.keys.filter { it in keys }
        if (said.isEmpty()) return null
        if (said.all { it in FREE_TEXT } && !PLACE_START.containsMatchIn(rest)) return null
        return intent to merge(prev, now)
    }

    /** אחרי תשובה על יציאות: "לגילה" לבד = אותה שאלה, לכיוון הזה. */
    private fun bareDirection(t: String, intent: String, prev: SlotResult): Pair<String, SlotResult>? {
        if (intent != "GET_DEPARTURES" && intent != "LINE_SCHEDULE") return null
        val m = BARE_DIRECTION.matchEntire(t.trim().trimEnd('?', '.', '!')) ?: return null
        val p = Nlu.classify(t)
        if (p.intent !in Nlu.TRANSIT && p.intent != "OUT_OF_SCOPE" && p.confidence >= Nlu.executeAt) return null
        val now = SlotResult()
        now["direction"] = m.groupValues[1]
        return intent to merge(prev, now)
    }

    /** המשבצות של השאלה הקודמת, ומה שנאמר עכשיו במקומן. קו חדש - בלי הכיוון של הקודם; התחנה - זו שנענתה. */
    private fun merge(prev: SlotResult, now: SlotResult): SlotResult {
        val drop = hashSetOf("display", "stop", "stop_code")
        if (now.has("line")) drop += listOf("direction", "via")
        val r = SlotResult()
        for ((k, v) in prev.values) if (k !in drop && !now.has(k)) r[k] = v
        for ((k, l) in prev.alts) if (r.has(k)) l.forEach { r.alt(k, it) }
        if (r.has("time")) prev.meta["time_ambiguous"]?.let { r.meta["time_ambiguous"] = it }
        val ctx = lastStop
        if (!now.has("stop") && !now.has("stop_code") && ctx != null) {
            if (now.has("line") && ctx.nearMe) r["stop"] = "@HERE" // הקרובה - שוב, אבל עם הקו החדש
            else if (prev.has("stop") || prev.has("stop_code")) r["stop_code"] = ctx.code
        }
        for ((k, v) in now.values) r[k] = v
        for ((k, l) in now.alts) l.forEach { r.alt(k, it) }
        r.meta.putAll(now.meta)
        return r
    }

    /** האם יש בקשה שמחכה למיקום (Brain.located מעביר אליה את המיקום). */
    fun waitingForLocation(): Boolean = waiting != null

    /** המיקום הגיע (או לא): ממשיכים את הבקשה שחיכתה לו. */
    fun located(loc: DoubleArray?): Reply {
        val req = waiting ?: return Reply("אין בקשה שמחכה למיקום.")
        waiting = null
        if (loc == null) {
            return Reply.fail("לא הצלחתי למצוא מיקום. אפשר לומר את שם התחנה או המקום במקום.").icon("location")
                .act(Action.SETTINGS, "הגדרות מיקום", "location", "settings")
        }
        fix = loc
        return try {
            b.handle(req)
        } finally {
            fix = null
        }
    }

    private fun run(intent: String, s: SlotResult, raw: String): Reply {
        currentIntent = intent
        currentSlots = s
        asked = null
        return runIntent(intent, s, raw)
    }

    private fun runIntent(intent: String, s: SlotResult, raw: String): Reply = when (intent) {
        "GET_DEPARTURES" -> departures(s, raw)
        "FIND_ROUTE" -> route(s, raw)
        "NEARBY_STOPS" -> nearby(s, raw)
        "SEARCH_STOP" -> searchStop(s, raw)
        "LINE_INFO" -> lineInfo(s, raw)
        "LINE_SCHEDULE" -> schedule(s, raw)
        "TRANSIT_DIAL" -> dial(s, raw)
        else -> throw IllegalArgumentException(intent)
    }

    // ================================================================== זמני יציאה

    private fun departures(s: SlotResult, raw: String): Reply {
        val line = lineOf(s)
        val stop = stopOf(s, line, raw, missing = "מאיזו תחנה?")
        val at = whenOf(s)
        if (s["display"] == "screen") return open(Moovidos.linkStop(stop.code), "פותח במובידוס את ${stop.label()}")
        val count = s["count"]?.toIntOrNull()?.coerceIn(1, 10) ?: 3
        val d = data(Moovidos.stop(stop.code, count, at?.let { hhmm(it) }, at?.let { yyyymmdd(it) }))
        val name = d.str("name") ?: stop.label()
        val code = d.str("code") ?: stop.code
        remember(Stop(code, name, stop.nearMe, stop.nearPlace), line)
        val ref = at ?: now()

        class Dep(val line: String, val headsign: String, val time: String, val inMin: Int)
        val all = ArrayList<Dep>()
        for (l in d.optJSONArray("lines").objects()) for (dir in l.optJSONArray("directions").objects()) {
            for (x in dir.optJSONArray("departures").objects()) {
                all.add(Dep(l.optString("line"), dir.optString("headsign"), x.optString("time"), x.optInt("in_minutes", 0)))
            }
        }
        var deps: List<Dep> = if (line != null) all.filter { sameLine(it.line, line) } else all
        val where = (if (stop.nearMe) "בתחנה הקרובה, " else if (stop.nearPlace != null) "ליד ${stop.nearPlace}, בתחנה " else "בתחנה ") + name
        if (line != null && deps.isEmpty()) {
            val lines = d.optJSONArray("lines").objects().map { it.optString("line") }.distinct()
            val r = Reply.fail("קו $line לא עובר $where." + (if (lines.isNotEmpty()) "\nקווים בתחנה: " + lines.joinToString(", ") else ""))
                .icon("navigation")
            r.act(Action.SAY, "כל הקווים בתחנה", "מתי האוטובוס הבא בתחנה $code", "schedule")
            return r
        }
        var dirNote = ""
        val dirSaid = s.candidates("direction")
        if (dirSaid.isNotEmpty()) {
            val f = deps.filter { dep -> dirSaid.any { close(dep.headsign, it) } }
            if (f.isNotEmpty()) deps = f else dirNote = "\n(לא מצאתי כיוון \"${dirSaid[0]}\" - מוצגים כל הכיוונים.)"
        }
        deps = deps.sortedBy { it.inMin }
        if (deps.isEmpty()) {
            return Reply("אין יציאות קרובות $where" + (if (line != null) " בקו $line" else "") + ".").icon("schedule")
                .act(Action.VIEW, "פתח במובידוס", Moovidos.linkStop(code), "open")
        }
        // לכל קו וכיוון - עד שתי יציאות; ברשימה - עד 6 שורות
        val groups = LinkedHashMap<String, MutableList<Dep>>()
        for (x in deps) groups.getOrPut(x.line + "|" + x.headsign) { ArrayList() }.add(x)
        val shown = if (line != null) deps.take(if (groups.size > 1) 6 else count.coerceAtLeast(2)) else deps.take(6)
        val sb = StringBuilder()
        for (x in shown) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(x.line).append(" לכיוון ").append(x.headsign).append(" · ").append(clock(x.time))
                .append(" · ").append(whenText(x.inMin, x.time, ref))
        }
        sb.append(dirNote)
        val rows = shown.map { x ->
            Row(Row.DEPARTURE, "לכיוון " + x.headsign).badge(x.line).time(clock(x.time)).time2(soon(x.inMin, ref))
        }
        val spoken = ArrayList<String>()
        if (line != null) {
            for ((_, g) in groups.entries.take(2)) {
                val first = g[0]
                var p = "קו ${first.line} לכיוון ${first.headsign} " + whenText(first.inMin, first.time, ref)
                if (g.size > 1) p += ", והבא אחריו " + whenText(g[1].inMin, g[1].time, ref)
                spoken.add(p)
            }
        } else {
            for (x in deps.take(3)) spoken.add("קו " + x.line + " לכיוון " + x.headsign + " " + whenText(x.inMin, x.time, ref))
        }
        val title = (if (line != null) "קו $line · " else "") + name
        val r = Reply(title, "schedule", sb.toString())
        r.rows.addAll(rows)
        r.foot = dirNote.trim().ifEmpty { null }
        r.hero = heroOf(deps[0].inMin, deps[0].time, ref)
        r.speech = where + ": " + andList(spoken) + "."
        if (s.has("realtime")) {
            r.text += "\nהזמנים לפי לוח הזמנים המתוכנן: במובידוס אין זמן אמת."
            r.foot = listOfNotNull(r.foot, "הזמנים לפי לוח הזמנים המתוכנן: במובידוס אין זמן אמת.").joinToString("\n")
            r.speech += " הזמנים לפי הלוח המתוכנן, אין זמן אמת. אפשר לחייג למוקד הקווים של התחנה."
            r.act(Action.SAY, "חיוג למוקד", "חייג למוקד של תחנה $code" + (if (line != null) " קו $line" else ""), "call")
        }
        r.act(Action.VIEW, "פתח במובידוס", Moovidos.linkStop(code), "open")
        if (line == null && groups.size > 1) {
            for (l in deps.map { it.line }.distinct().take(2)) {
                r.act(Action.SAY, "רק קו $l", "מתי מגיע קו $l לתחנה $code", "schedule")
            }
        }
        return r
    }

    // ================================================================== מסלול

    private fun route(s: SlotResult, raw: String): Reply {
        // "לחיפה לרחוב הנשיא" - עיר ואחריה הרחוב שבה: היעד הוא "רחוב הנשיא חיפה"
        val toSaid = s.candidates("to").map { c ->
            CITY_STREET.matchEntire(c)?.takeIf { Places.coords(it.groupValues[1]) != null }?.let { it.groupValues[2] + " " + it.groupValues[1] } ?: c
        }
        if (toSaid.isEmpty()) return askFor("לאן?", "אפשר לומר למשל \"איך מגיעים באוטובוס לתחנה המרכזית\".", "to")
        val at = whenOf(s)
        val arriveBy = s["arrive_by"] == "true"
        val from: Moovidos.Place? = when (val f = s["from"]) {
            null, "@HERE" -> null
            "@HOME" -> Moovidos.Place.Text(homeAddress())
            "@WORK" -> throw Fail(Reply.fail("אין כתובת עבודה שמורה. אפשר לומר את הכתובת עצמה.").icon("navigation"))
            else -> Moovidos.Place.Text(f)
        }
        val firstTo = placeFromSaid(toSaid[0])
        // "נווט באוטובוס ל..." - בקשה לפתוח ניווט, לא שאלה: המסלול נפתח במובידוס
        if (s["display"] == "screen" || NAV_VERB.containsMatchIn(raw)) {
            return open(Moovidos.linkRoute(from, firstTo, at?.let { hhmm(it) }, at?.let { yyyymmdd(it) }, arriveBy),
                "פותח במובידוס מסלול " + when (toSaid[0]) { "@HOME" -> "הביתה"; "@HERE" -> "לכאן"; else -> "אל " + toSaid[0] })
        }
        var origin: Moovidos.Place = from ?: here(raw).let { Moovidos.Place.Point(it[0], it[1], "המיקום שלי") }
        var res: Moovidos.Result? = null
        var to = firstTo
        // מה שנאמר, ואם לא נמצא - בלי תחילית שנדבקה לשם ("לבשקד" -> "שקד")
        val toTry = (toSaid.take(2) + listOfNotNull(toSaid[0].takeIf { !it.startsWith("@") }?.let { TransitNames.stripPrefix(it) })).distinct()
        for (cand in toTry) {
            to = placeFromSaid(cand)
            res = query(Moovidos.route(origin, to, at?.let { hhmm(it) }, at?.let { yyyymmdd(it) }, arriveBy))
            if (res.error == "from_not_found" && from is Moovidos.Place.Text) {
                val f2 = TransitNames.stripPrefix(from.text)
                if (f2 != null) {
                    val r2 = query(Moovidos.route(Moovidos.Place.Text(f2), to, at?.let { hhmm(it) }, at?.let { yyyymmdd(it) }, arriveBy))
                    if (r2.error != "from_not_found") { origin = Moovidos.Place.Text(f2); res = r2 }
                }
            }
            if (res!!.error != "to_not_found") break
        }
        val r0 = res!!
        if (!r0.ok) {
            val msg = when (r0.error) {
                "to_not_found" -> "לא מצאתי במובידוס את היעד \"${toSaid[0]}\"."
                "from_not_found" -> "לא מצאתי במובידוס את המוצא" + (if (from is Moovidos.Place.Text) " \"${from.text}\"." else ".")
                else -> Moovidos.errorText(r0.error)
            }
            return Reply.fail(msg).icon("navigation")
                .act(Action.VIEW, "חיפוש במובידוס", Moovidos.linkSearch(toSaid[0]), "search")
        }
        val d = r0.data!!
        val toName = d.optJSONObject("to")?.optString("name").orEmpty().ifEmpty { toSaid[0] }
        val link = Moovidos.linkRoute(from, to, at?.let { hhmm(it) }, at?.let { yyyymmdd(it) }, arriveBy)
        val journeys = d.optJSONArray("journeys").objects()
        if (journeys.isEmpty()) {
            return Reply("לא מצאתי מסלול בתחבורה ציבורית אל $toName" + (if (at != null) " בשעה הזו." else ".")).icon("navigation")
                .act(Action.VIEW, "פתח במובידוס", link, "open")
        }
        val j = journeys[0]
        val dep = clock(j.optString("departure"))
        val arr = clock(j.optString("arrival"))
        val dur = j.optInt("duration_minutes", -1)
        val transfers = j.optInt("transfers", 0)
        val walk = j.optInt("walk_minutes", 0)
        val sb = StringBuilder()
        val rides = ArrayList<String>()
        // ציר הזמן בכרטיס: קטע לכל נסיעה והליכה, ובסוף היעד
        val rows = ArrayList<Row>()
        for (leg in j.optJSONArray("legs").objects()) {
            if (sb.isNotEmpty()) sb.append('\n')
            if (leg.optString("type") == "ride") {
                val lf = leg.optJSONObject("from")?.optString("name").orEmpty()
                val lt = leg.optJSONObject("to")?.optString("name").orEmpty()
                sb.append(clock(leg.optString("departure"))).append(" · קו ").append(leg.optString("line"))
                    .append(" לכיוון ").append(leg.optString("headsign"))
                if (lf.isNotEmpty()) sb.append(" · מ").append(lf)
                if (lt.isNotEmpty()) sb.append(" עד ").append(lt)
                sb.append(" (").append(clock(leg.optString("arrival"))).append(")")
                rides.add("קו " + leg.optString("line") + (if (lf.isNotEmpty()) " מהתחנה $lf" else ""))
                val legArr = leg.str("arrival")?.let { clock(it) }
                val sub = listOfNotNull(
                    lf.ifEmpty { null }?.let { "עלייה: $it" },
                    lt.ifEmpty { null }?.let { "ירידה: $it" + (if (legArr != null) " · $legArr" else "") })
                rows.add(Row(Row.RIDE, "לכיוון " + leg.optString("headsign")).badge(leg.optString("line"))
                    .time(leg.str("departure")?.let { clock(it) }).sub(sub.joinToString("\n").ifEmpty { null }))
            } else {
                val m = leg.optInt("minutes", leg.optInt("duration_minutes", 0))
                sb.append("הליכה").append(if (m > 0) " " + Txt.minutesText(m) else "")
                // שם היעד והמרחק - רק אם מובידוס שלחה אותם
                val to = leg.optJSONObject("to")?.str("name")
                val dist = leg.optInt("distance_m", 0)
                rows.add(Row(Row.WALK, "הליכה" + (if (m > 0) " " + Txt.minutesText(m) else ""))
                    .time(leg.str("departure")?.let { clock(it) })
                    .sub(listOfNotNull(to?.let { "עד $it" }, if (dist > 0) meters(dist) else null).joinToString(" · ").ifEmpty { null }))
            }
        }
        if (rows.isNotEmpty()) rows.add(Row(Row.END, toName).time(arr))
        val summary = ArrayList<String>()
        if (dur > 0) summary.add(Txt.minutesText(dur))
        summary.add(if (transfers == 0) "בלי החלפות" else if (transfers == 1) "החלפה אחת" else "$transfers החלפות")
        if (walk > 0) summary.add(Txt.minutesText(walk) + " הליכה")
        sb.append('\n').append(summary.joinToString(" · "))
        val more = if (journeys.size > 1) "עוד יציאות: " + journeys.drop(1).take(3).joinToString(", ") { clock(it.optString("departure")) } else null
        if (more != null) sb.append('\n').append(more)
        val r = Reply("מסלול אל $toName", "navigation", sb.toString())
        r.rows.addAll(rows)
        r.foot = listOfNotNull(summary.joinToString(" · "), more).joinToString("\n")
        r.hero = "$dep – $arr"
        r.speech = "יציאה ב-$dep" + (if (rides.isNotEmpty()) " ב" + rides.joinToString(", ואחר כך ") else "") +
            ", והגעה ב-$arr" + (if (dur > 0) ", " + Txt.minutesText(dur) + " בסך הכול." else ".")
        r.act(Action.VIEW, "פתח במובידוס", link, "open")
        return r
    }

    private fun placeFromSaid(v: String): Moovidos.Place = when (v) {
        "@HOME" -> Moovidos.Place.Text(homeAddress())
        "@WORK" -> throw Fail(Reply.fail("אין כתובת עבודה שמורה. אפשר לומר את הכתובת עצמה.").icon("navigation"))
        "@HERE" -> here(null).let { Moovidos.Place.Point(it[0], it[1], "המיקום שלי") }
        else -> Moovidos.Place.Text(v)
    }

    private fun homeAddress(): String {
        val h = env.pref("home_address", "").trim()
        if (h.isEmpty()) {
            throw Fail(Reply.fail("לא הוגדרה כתובת בית. אפשר להגדיר בהגדרות, או לומר את הכתובת עצמה.").icon("navigation")
                .act(Action.OUR_SETTINGS, "הגדרות", "places", "settings"))
        }
        return h
    }

    // ================================================================== תחנות קרובות

    private fun nearby(s: SlotResult, raw: String): Reply {
        val said = s["place"]
        var name: String? = null
        val point: DoubleArray = when (said) {
            null, "@HERE" -> here(raw)
            "@HOME" -> resolvePlace(listOf(homeAddress())).also { name = "הבית" }.let { doubleArrayOf(it.lat, it.lon) }
            else -> resolvePlace(s.candidates("place")).also { name = it.name }.let { doubleArrayOf(it.lat, it.lon) }
        }
        if (s["display"] == "screen") return open(Moovidos.linkNearby(point[0], point[1], name), "פותח במובידוס את התחנות הקרובות")
        val d = data(Moovidos.nearby(point[0], point[1], 5))
        val stops = d.optJSONArray("stops").objects()
        if (stops.isEmpty()) return Reply("לא מצאתי תחנות בקרבת " + (name ?: "המקום") + ".").icon("location")
        // שתי תחנות באותו שם (משני צדי הכביש) - עם הקוד, כדי שיהיה ברור מה כל אחת
        val twins = stops.groupingBy { it.optString("name") }.eachCount().filterValues { it > 1 }.keys
        val sb = StringBuilder()
        val rows = ArrayList<Row>()
        for (x in stops) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(x.optString("name"))
            if (x.optString("name") in twins) sb.append(" (").append(x.optString("code")).append(")")
            sb.append(" · ").append(meters(x.optInt("distance_m"))).append(" · קווים ")
                .append(x.optJSONArray("lines").strings().joinToString(", "))
            rows.add(Row(Row.STOP, x.optString("name")).sub("קוד " + x.optString("code"))
                .time(meters(x.optInt("distance_m"))).tags(x.optJSONArray("lines").strings()))
        }
        val first = stops[0]
        remember(Stop(first.optString("code"), first.optString("name"), nearMe = name == null), null)
        val r = Reply(if (name != null) "תחנות ליד $name" else "תחנות קרובות", "location", sb.toString())
        r.rows.addAll(rows)
        r.hero = meters(first.optInt("distance_m"))
        val lines = first.optJSONArray("lines").strings()
        r.speech = (if (name != null) "ליד $name, התחנה הקרובה: " else "התחנה הקרובה: ") + first.optString("name") + ", " +
            metersSpoken(first.optInt("distance_m")) + (if (lines.isNotEmpty()) ". קווים " + andList(lines.take(6)) else "") + "."
        for (x in stops.take(3)) {
            val n = x.optString("name")
            r.act(Action.SAY, if (n in twins) "יציאות מתחנה " + x.optString("code") else "יציאות מ$n",
                "מתי האוטובוס הבא בתחנה " + x.optString("code"), "schedule")
        }
        r.act(Action.VIEW, "פתח במובידוס", Moovidos.linkNearby(point[0], point[1], name), "open")
        return r
    }

    private class Pt(val name: String, val lat: Double, val lon: Double)

    private fun resolvePlaceOrNull(cands: List<String>): Pt? {
        for (c in (cands.take(2) + listOfNotNull(cands.firstOrNull()?.let { TransitNames.stripPrefix(it) })).distinct()) {
            val r = query(Moovidos.resolve(c))
            if (!r.ok) {
                if (r.error == "not_found") continue
                throw Fail(errorReply(r))
            }
            val places = r.data!!.optJSONArray("places").objects().filter { it.has("lat") }
            val best = places.firstOrNull { it.optBoolean("exact") } ?: places.firstOrNull()
            if (best != null) return Pt(best.str("name") ?: c, best.optDouble("lat"), best.optDouble("lon"))
        }
        return null
    }

    private fun resolvePlace(cands: List<String>): Pt {
        for (c in cands.take(2)) {
            val places = data(Moovidos.resolve(c)).optJSONArray("places").objects().filter { it.has("lat") }
            val best = places.firstOrNull { it.optBoolean("exact") } ?: places.firstOrNull()
            if (best != null) return Pt(best.str("name") ?: c, best.optDouble("lat"), best.optDouble("lon"))
        }
        throw Fail(Reply.fail("לא מצאתי במובידוס את \"${cands.firstOrNull() ?: ""}\".").icon("location")
            .act(Action.VIEW, "חיפוש במובידוס", Moovidos.linkSearch(cands.firstOrNull() ?: ""), "search"))
    }

    // ================================================================== חיפוש תחנה

    private fun searchStop(s: SlotResult, raw: String): Reply {
        val code = s["stop_code"]
        if (code != null) {
            if (s["display"] == "screen") return open(Moovidos.linkStop(code), "פותח במובידוס את תחנה $code")
            val r = query(Moovidos.stop(code, 1))
            if (r.error == "not_found") return Reply.fail("אין במובידוס תחנה עם הקוד $code.").icon("search")
            val d = r.data ?: throw Fail(errorReply(r))
            val name = d.optString("name")
            val lines = d.optJSONArray("lines").objects().map { it.optString("line") }.distinct()
            remember(Stop(code, name), null)
            val rep = Reply("תחנה $code", "search", name + (if (lines.isNotEmpty()) "\nקווים: " + lines.joinToString(", ") else ""))
            rep.row(Row(Row.STOP, name).sub("קוד $code").tags(lines))
            rep.speech = "תחנה $code היא $name." + (if (lines.isNotEmpty()) " עוברים בה קווים " + andList(lines.take(8)) + "." else "")
            rep.act(Action.SAY, "יציאות מהתחנה", "מתי האוטובוס הבא בתחנה $code", "schedule")
            rep.act(Action.VIEW, "פתח במובידוס", Moovidos.linkStop(code), "open")
            return rep
        }
        val said = s.candidates("stop").filter { !it.startsWith("@") }
        if (said.isEmpty()) {
            val ctx = contextStop()
            if (ctx != null) return searchStop(SlotResult().also { it["stop_code"] = ctx.code }, raw)
            return ask("איזו תחנה לחפש?", "אפשר לומר שם של תחנה או את הקוד שלה.")
        }
        if (s["display"] == "screen") return open(Moovidos.linkSearch(said[0]), "פותח במובידוס חיפוש של \"${said[0]}\"")
        for (q in said.take(2)) {
            val stops = data(Moovidos.search(q, "lines", 6)).optJSONArray("stops").objects()
            if (stops.isEmpty()) continue
            val sb = StringBuilder()
            val rows = ArrayList<Row>()
            for (x in stops) {
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(x.optString("name")).append(" · קוד ").append(x.optString("code"))
                val l = x.optJSONArray("lines").strings()
                if (l.isNotEmpty()) sb.append(" · קווים ").append(l.joinToString(", "))
                rows.add(Row(Row.STOP, x.optString("name")).sub("קוד " + x.optString("code")).tags(l))
            }
            val first = stops[0]
            remember(Stop(first.optString("code"), first.optString("name")), null)
            val rep = Reply(if (stops.size == 1) "תחנה " + first.optString("code") else "תחנות: $q", "search", sb.toString())
            rep.rows.addAll(rows)
            rep.speech = if (stops.size == 1) "מצאתי את התחנה ${first.optString("name")}, קוד ${speakCode(first.optString("code"))}."
            else "מצאתי ${stops.size} תחנות. הראשונה: ${first.optString("name")}, קוד ${speakCode(first.optString("code"))}."
            for (x in stops.take(3)) rep.act(Action.SAY, "יציאות מ" + x.optString("name"), "מתי האוטובוס הבא בתחנה " + x.optString("code"), "schedule")
            rep.act(Action.VIEW, "פתח במובידוס", Moovidos.linkSearch(q), "open")
            return rep
        }
        return Reply.fail("לא מצאתי תחנה בשם \"${said[0]}\".").icon("search")
            .act(Action.VIEW, "חיפוש במובידוס", Moovidos.linkSearch(said[0]), "search")
    }

    // ================================================================== מידע על קו

    private class Route(val line: String, val agencyId: String?, val agency: String, val ref: String?, val dirs: List<Pair<String, Long>>)

    private fun routesOf(line: String): List<Route> {
        val r = query(Moovidos.line(line))
        if (r.error == "not_found") return emptyList()
        val d = r.data ?: throw Fail(errorReply(r))
        return d.optJSONArray("routes").objects().map { o ->
            Route(o.str("line") ?: line, o.str("agency_id"), o.str("agency").orEmpty(), o.str("ref"),
                o.optJSONArray("directions").objects().map { it.optString("headsign") to it.optLong("variant_id") })
        }
    }

    private fun lineInfo(s: SlotResult, raw: String): Reply {
        val line = lineOf(s) ?: return ask("על איזה קו?", "אפשר לומר למשל \"לאן נוסע קו 71\".")
        var routes = routesOf(line)
        if (routes.isEmpty()) return Reply.fail("לא מצאתי במובידוס את קו $line.").icon("navigation")
        remember(null, line)
        if (s["display"] == "screen") {
            return open(if (routes.size == 1) Moovidos.linkLine(line, routes[0].agencyId) else Moovidos.linkLine(line, null),
                "פותח במובידוס את קו $line")
        }
        val dirSaid = s.candidates("direction")
        if (dirSaid.isNotEmpty()) {
            val f = routes.filter { r -> r.dirs.any { d -> dirSaid.any { close(d.first, it) } } }
            if (f.isNotEmpty()) routes = f
        }
        val via = s.candidates("via").filter { !it.startsWith("@") }
        val target = via.ifEmpty { dirSaid }
        if (target.isNotEmpty() && (via.isNotEmpty() || routes.none { r -> r.dirs.any { d -> target.any { close(d.first, it) } } })) {
            // "האם 71 עובר ב..." - מחפשים בתחנות של כיווני הקו (עד שני כיוונים)
            for (route in routes.take(2)) for ((head, variant) in route.dirs.take(2)) {
                val st = data(Moovidos.lineStops(variant)).optJSONArray("stops").objects()
                val hit = st.firstOrNull { x -> target.any { close(x.optString("name"), it) } }
                if (hit != null) {
                    val rep = Reply("קו $line לכיוון $head", "navigation", "עובר בתחנה " + hit.optString("name") + " (קוד " + hit.optString("code") + ").")
                    rep.hero = "כן"
                    rep.speech = "כן, קו $line לכיוון $head עובר בתחנה ${hit.optString("name")}."
                    rep.act(Action.SAY, "יציאות מהתחנה", "מתי מגיע קו $line לתחנה " + hit.optString("code"), "schedule")
                    rep.act(Action.VIEW, "פתח במובידוס", Moovidos.linkLineStops(variant, hit.optString("code")), "open")
                    return rep
                }
            }
            val rep = Reply("קו $line", "navigation", "לא מצאתי את \"${target[0]}\" בתחנות של קו $line.")
            rep.hero = "לא"
            rep.speech = "לא מצאתי את ${target[0]} בתחנות של קו $line."
            rep.act(Action.VIEW, "פתח במובידוס", Moovidos.linkLine(line, routes[0].agencyId), "open")
            return rep
        }
        val sb = StringBuilder()
        for (r in routes.take(4)) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append("קו ").append(r.line).append(if (r.agency.isNotEmpty()) " (" + r.agency + ")" else "").append(": ")
                .append(r.dirs.joinToString(" ↔ ") { it.first })
        }
        if (routes.size > 4) sb.append("\nועוד ").append(routes.size - 4)
        val first = routes[0]
        val rep = Reply(if (routes.size == 1) "קו $line" else "${routes.size} קווים בשם $line", "navigation", sb.toString())
        for (r in routes.take(4)) {
            rep.row(Row(Row.ITEM, r.dirs.map { it.first }.distinct().joinToString(" ↔ ")).badge(r.line).sub(r.agency.ifEmpty { null }))
        }
        if (routes.size > 4) rep.foot = "ועוד " + (routes.size - 4)
        val heads = first.dirs.map { it.first }.distinct()
        rep.speech = (if (routes.size > 1) "יש ${routes.size} קווים בשם $line. " else "") +
            "קו $line" + (if (first.agency.isNotEmpty()) " של ${first.agency}" else "") +
            (if (heads.size >= 2) " נוסע בין ${heads[0]} לבין ${heads[1]}." else if (heads.size == 1) " נוסע לכיוון ${heads[0]}." else ".")
        for ((head, _) in first.dirs.take(2)) {
            rep.act(Action.SAY, "האחרון לכיוון $head", "מתי האוטובוס האחרון של קו $line לכיוון $head", "schedule")
        }
        rep.act(Action.VIEW, "פתח במובידוס", Moovidos.linkLine(line, if (routes.size == 1) first.agencyId else null), "open")
        return rep
    }

    // ================================================================== לוח זמנים

    private fun schedule(s: SlotResult, raw: String): Reply {
        val line = lineOf(s) ?: return ask("של איזה קו?", "אפשר לומר למשל \"מתי האוטובוס האחרון של קו 71\".")
        val which = s["which"]
        val date = whenOf(s)?.toLocalDate() ?: serviceDay(now())
        val dirSaid = s.candidates("direction")
        var stop: Stop? = null
        var variant: Long? = null
        var head: String? = null
        if (s.has("stop") || s.has("stop_code")) {
            stop = stopOf(s, line, raw, missing = null)
            val d = data(Moovidos.stop(stop.code, 1))
            stop = Stop(stop.code, d.str("name") ?: stop.name, stop.nearMe, stop.nearPlace)
            val l = d.optJSONArray("lines").objects().firstOrNull { sameLine(it.optString("line"), line) }
                ?: throw Fail(Reply.fail("קו $line לא עובר בתחנה ${stop.label()}.").icon("schedule"))
            val dirs = l.optJSONArray("directions").objects().map { it.optString("headsign") to it.optLong("variant_id") }
            val pick = pickDirection(dirs, dirSaid, line, which, stop)
            if (pick is Reply) return pick
            pick as Pair<*, *>
            head = pick.first as String
            variant = pick.second as Long
        } else {
            val routes = routesOf(line)
            if (routes.isEmpty()) return Reply.fail("לא מצאתי במובידוס את קו $line.").icon("schedule")
            val dirs = routes.flatMap { it.dirs }
            val pick = pickDirection(if (routes.size == 1 || dirSaid.isNotEmpty()) dirs else routes[0].dirs, dirSaid, line, which, null)
            if (pick is Reply) return pick
            pick as Pair<*, *>
            head = pick.first as String
            variant = pick.second as Long
        }
        remember(stop, line)
        val link = Moovidos.linkLineStops(variant, stop?.code)
        if (s["display"] == "screen") return open(link, "פותח במובידוס את קו $line לכיוון $head")
        val d = data(Moovidos.schedule(variant, stop?.code, date.format(DateTimeFormatter.BASIC_ISO_DATE)))
        val times = d.optJSONArray("times").strings()
        val day = dayText(date)
        val at = if (stop != null) " מ${stop.label()}" else ""
        if (times.isEmpty()) {
            return Reply("אין נסיעות של קו $line לכיוון $head$at $day.").icon("schedule").act(Action.VIEW, "פתח במובידוס", link, "open")
        }
        val title = "קו $line לכיוון $head"
        val r: Reply
        when (which) {
            "first" -> {
                r = Reply(title, "schedule", "הראשון $day$at: ${clock(times.first())}")
                r.hero = clock(times.first())
                r.speech = "האוטובוס הראשון של קו $line לכיוון $head$at $day יוצא ב-${clock(times.first())}."
            }
            "last" -> {
                r = Reply(title, "schedule", "האחרון $day$at: ${clock(times.last())}")
                r.hero = clock(times.last())
                r.speech = "האוטובוס האחרון של קו $line לכיוון $head$at $day יוצא ב-${clock(times.last())}."
            }
            else -> {
                val nowT = now()
                val next = if (date == serviceDay(nowT)) times.firstOrNull { minutesOf(it) >= serviceMinutes(nowT) } else null
                r = Reply(title, "schedule", "$day$at: ${times.size} נסיעות, מ-${clock(times.first())} עד ${clock(times.last())}\n" +
                    times.joinToString("  ") { clock(it) })
                r.row(Row(Row.ITEM, "${times.size} נסיעות $day$at").sub("מ-${clock(times.first())} עד ${clock(times.last())}")
                    .tags(times.map { clock(it) }))
                r.hero = clock(next ?: times.first())
                r.speech = "קו $line לכיוון $head$at $day: ${times.size} נסיעות, הראשונה ב-${clock(times.first())} והאחרונה ב-${clock(times.last())}." +
                    (if (next != null) " הבאה ב-${clock(next)}." else "")
            }
        }
        r.act(Action.VIEW, "פתח במובידוס", link, "open")
        return r
    }

    /** הכיוון לפי מה שנאמר, הכיוון היחיד, או שאלה "לאיזה כיוון?" (Reply). */
    private fun pickDirection(dirs: List<Pair<String, Long>>, said: List<String>, line: String, which: String?, stop: Stop?): Any {
        val uniq = dirs.distinctBy { it.first }
        if (said.isNotEmpty()) {
            val hit = uniq.firstOrNull { d -> said.any { close(d.first, it) } }
            if (hit != null) return hit
        }
        if (uniq.size == 1) return uniq[0]
        if (uniq.isEmpty()) throw Fail(Reply.fail("לא מצאתי כיוונים לקו $line.").icon("schedule"))
        val word = when (which) { "first" -> "הראשון"; "last" -> "האחרון"; else -> "הבא" }
        val r = Reply("לאיזה כיוון?").asking().icon("schedule")
        r.speech = "לאיזה כיוון? " + Txt.orList(uniq.take(3).map { it.first })
        val map = LinkedHashMap<String, String>()
        for ((h, _) in uniq.take(4)) {
            val req = "מתי האוטובוס $word של קו $line לכיוון $h" + (if (stop != null) " מתחנה ${stop.code}" else "")
            r.choice(h, req)
            map[Moovidos.fold(h)] = req
        }
        choices = map
        choicesAt = env.elapsed()
        return r
    }

    // ================================================================== חיוג למוקד

    private fun dial(s: SlotResult, raw: String): Reply {
        val line = lineOf(s)
        val stop = stopOf(s, line, raw, missing = "לאיזו תחנה לחייג?")
        val d = data(Moovidos.dial(stop.code, line))
        val name = d.str("name") ?: stop.label()
        remember(Stop(stop.code, name), line)
        val number = d.str("number")
        if (number.isNullOrEmpty()) return Reply.fail("לתחנה $name אין חיוג למוקד (כך בתחנות רכבת).").icon("call")
        val who = "מוקד הקווים של $name" + (if (line != null) " (קו $line)" else "")
        b.pendingCall = number
        b.pendingCallName = who
        val r = Reply("לחייג ל$who?", "call", number).asking()
        r.speech = "לחייג ל$who?"
        r.act(Action.CONFIRM, "חייג", number, "call").act(Action.CANCEL, "ביטול", null, "close")
        return r
    }

    // ================================================================== תחנה, קו, מיקום

    private fun lineOf(s: SlotResult): String? {
        val l = s["line"] ?: return null
        if (l == "@CONTEXT") return contextLine() ?: throw Fail(ask("איזה קו?", null))
        return l
    }

    private fun contextLine(): String? = if (env.elapsed() - lastAt < CONTEXT_MS) lastLine else null
    private fun contextStop(): Stop? = if (env.elapsed() - lastAt < CONTEXT_MS) lastStop else null

    /**
     * התחנה: קוד, "התחנה הזאת" (מההקשר), "כאן" (הקרובה למיקום), או שם (search, ואם לא נמצא - resolve ואז nearby).
     * בלי תחנה בכלל: ההקשר, ואחריו המיקום. missing == null - חובה שתהיה תחנה במשפט.
     */
    private fun stopOf(s: SlotResult, line: String?, raw: String, missing: String?): Stop {
        s["stop_code"]?.let { return Stop(it, "") }
        val said = s.candidates("stop")
        val v = said.firstOrNull()
        if (v == "@CONTEXT" || (v == null && contextStop() != null)) {
            contextStop()?.let { return it }
            if (v == "@CONTEXT") throw Fail(askFor(missing ?: "איזו תחנה?", null, "stop"))
        }
        if (v == null || v == "@HERE") {
            if (v == null && missing == null) throw Fail(askFor("איזו תחנה?", null, "stop"))
            return nearestStop(here(raw), line)
        }
        val texts = said.filter { !it.startsWith("@") }
        findStop(texts, line, raw)?.let { return it }
        // לא תחנה בשם הזה: מקום (שכונה, כתובת, נקודת עניין) - והתחנה הקרובה אליו
        val pt = resolvePlaceOrNull(texts) ?: throw Fail(stopNotFound(texts.firstOrNull() ?: ""))
        val near = nearestStop(doubleArrayOf(pt.lat, pt.lon), line)
        return Stop(near.code, near.name, nearPlace = pt.name)
    }

    private fun stopNotFound(said: String): Reply =
        Reply.fail("לא מצאתי תחנה בשם \"$said\".").icon("search")
            .act(Action.VIEW, "חיפוש במובידוס", Moovidos.linkSearch(said), "search")

    /**
     * תחנה לפי שם, גם כשההכתבה שיבשה אותו: חיפוש כמו שנאמר (ובלי תחילית שנדבקה), ואם אין התאמה טובה - חיפוש לפי
     * המילים הארוכות, וההתאמה הכי טובה לפי הצליל ({@link TransitNames#similarity}). שתי תחנות קרובות בשמות שונים -
     * שאלה "לאיזו?". null = אין תחנה דומה מספיק.
     */
    private fun findStop(texts: List<String>, line: String?, raw: String): Stop? {
        if (texts.isEmpty()) return null
        val said = texts[0]
        val variants = (texts.take(2) + listOfNotNull(TransitNames.restore(said, Txt.normalize(raw)), TransitNames.stripPrefix(said))).distinct()
        val seen = LinkedHashMap<String, JSONObject>()
        fun collect(q: String) {
            val r = query(Moovidos.search(if (line != null) "$line $q" else q, "lines", 8))
            if (!r.ok) {
                if (r.error == "not_found") return
                throw Fail(errorReply(r))
            }
            for (x in r.data!!.optJSONArray("stops").objects()) seen.putIfAbsent(x.optString("code"), x)
        }
        fun score(x: JSONObject): Double {
            val sim = variants.maxOf { TransitNames.similarity(x.optString("name"), it) }
            val ctx = line != null && sameLine(x.optJSONObject("line_context")?.optString("line").orEmpty(), line)
            return sim + (if (ctx) 0.02 else 0.0)
        }
        for (q in variants) {
            collect(q)
            if (seen.values.any { score(it) >= 1.0 }) break
        }
        if (seen.values.none { score(it) >= MATCH_GOOD }) {
            for (w in TransitNames.searchWords(said).take(2)) collect(w)
        }
        val ranked = seen.values.map { it to score(it) }.filter { it.second >= MATCH_MIN }.sortedByDescending { it.second }
        if (ranked.isEmpty()) return null
        val (best, bs) = ranked[0]
        val other = ranked.firstOrNull { it.first.optString("name") != best.optString("name") }
        if (other != null && bs < 1.0 && other.second >= bs - MATCH_MARGIN) {
            // שתי תחנות דומות: שואלים (הבחירה שולחת את השאלה עם קוד התחנה)
            val q = Reply("לאיזו תחנה?").asking().icon("search")
            val two = listOf(best, other.first)
            q.speech = "לאיזו תחנה? " + Txt.orList(two.map { it.optString("name") })
            val map = LinkedHashMap<String, String>()
            for (x in two) {
                val req = replaceStop(x.optString("code"))
                q.choice(x.optString("name"), req)
                map[Moovidos.fold(x.optString("name"))] = req
            }
            choices = map
            choicesAt = env.elapsed()
            throw Fail(q)
        }
        return Stop(best.optString("code"), best.optString("name"))
    }

    /** הבקשה הנוכחית עם קוד תחנה במקום השם (לבחירה בין שתי תחנות). */
    private fun replaceStop(code: String): String {
        val line = currentSlots?.get("line")
        return when (currentIntent) {
            "TRANSIT_DIAL" -> "חייג למוקד של תחנה $code" + (if (line != null) " קו $line" else "")
            "LINE_SCHEDULE" -> "מתי האוטובוס " + (when (currentSlots?.get("which")) { "first" -> "הראשון"; "last" -> "האחרון"; else -> "הבא" }) +
                (if (line != null) " של קו $line" else "") + " מתחנה $code"
            "SEARCH_STOP" -> "מה זו תחנה $code"
            else -> if (line != null) "מתי מגיע קו $line לתחנה $code" else "מתי האוטובוס הבא בתחנה $code"
        }
    }

    private fun nearestStop(at: DoubleArray, line: String?): Stop {
        val stops = data(Moovidos.nearby(at[0], at[1], if (line != null) 10 else 3)).optJSONArray("stops").objects()
        val pick = (if (line != null) stops.firstOrNull { x -> x.optJSONArray("lines").strings().any { sameLine(it, line) } } else null)
            ?: stops.firstOrNull()
            ?: throw Fail(Reply.fail("לא מצאתי תחנות בקרבת המיקום.").icon("location"))
        return Stop(pick.optString("code"), pick.optString("name"), nearMe = true)
    }

    /** {רוחב, אורך}: מיקום שהתקבל עכשיו, או האחרון אם הוא טרי. אחרת - הרשאה או חיפוש מיקום (והבקשה ממשיכה אחריו). */
    private fun here(raw: String?): DoubleArray {
        fix?.let { return it }
        if (!env.granted(Env.LOCATION)) {
            throw Fail(Brain.needPerm("כדי למצוא את התחנה הקרובה צריך הרשאת מיקום.", raw, Env.LOCATION))
        }
        val l = env.lastLocation()
        if (l != null && l.size >= 4 && env.now().timeInMillis - l[3].toLong() <= LOCATION_MAX_AGE_MS) return l
        if (raw == null) throw Fail(Reply.fail("אין מיקום עדכני.").icon("location"))
        waiting = raw
        val r = Reply("מחפש מיקום…").icon("location")
        r.speech = "מחפש מיקום"
        r.act(Action.LOCATE, null, null)
        throw Fail(r)
    }

    private fun remember(stop: Stop?, line: String?) {
        if (stop != null) lastStop = stop
        if (line != null) lastLine = line
        lastAt = env.elapsed()
    }

    private fun pendingChoice(t: String): String? {
        if (choices.isEmpty()) return null
        if (env.elapsed() - choicesAt > CHOICE_MS) {
            choices = emptyMap()
            return null
        }
        val f = Moovidos.fold(t.replaceFirst(Regex("^(ל|אל |לכיוון |כיוון |ה)"), ""))
        val list = choices.entries.toList()
        val hit = when {
            t.matches(Regex("^(ה)?(ראשון|ראשונה)$")) -> list.getOrNull(0)
            t.matches(Regex("^(ה)?(שני|שנייה|שניה)$")) -> list.getOrNull(1)
            else -> list.firstOrNull { (k, _) -> f.isNotEmpty() && (k == f || (f.length >= 2 && (k.contains(f) || f.contains(k)))) }
        }
        choices = emptyMap()
        return hit?.value
    }

    // ================================================================== שאילתות ותשובות

    private fun query(q: JSONObject): Moovidos.Result {
        queries++
        return Moovidos.parse(env.moovidos(q.toString()))
    }

    private fun data(q: JSONObject): JSONObject {
        val r = query(q)
        if (r.ok) return r.data!!
        if (r.error == "not_found") throw Fail(Reply.fail("מובידוס לא מצאה את מה שחיפשתי.").icon("navigation"))
        throw Fail(errorReply(r))
    }

    private fun errorReply(r: Moovidos.Result): Reply =
        Reply.fail(Moovidos.errorText(r.error)).icon("navigation").act(Action.OPEN_APP, "פתח את מובידוס", Moovidos.PKG, "open")

    private fun ask(q: String, hint: String?): Reply {
        val r = Reply(q + (if (hint != null) "\n$hint" else "")).asking().icon("navigation")
        r.speech = q
        return r
    }

    private fun open(link: String, say: String): Reply {
        val r = Reply("$say…").icon("navigation")
        r.act(Action.VIEW, null, link)
        return r
    }

    // ================================================================== זמן

    private fun now(): LocalDateTime {
        val c: Calendar = env.now()
        return LocalDateTime.of(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
            c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }

    /** יום השירות מתחיל ב-04:00: 01:30 בלילה שייך ליום הקודם. */
    private fun serviceDay(t: LocalDateTime): LocalDate = if (t.hour < 4) t.toLocalDate().minusDays(1) else t.toLocalDate()

    private fun serviceMinutes(t: LocalDateTime): Int = (if (t.hour < 4) 24 * 60 else 0) + t.hour * 60 + t.minute

    private fun minutesOf(hhmm: String): Int {
        val p = hhmm.split(":")
        return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    /**
     * date + time מהמשבצות -> רגע מוחלט. שעה בלי בוקר/ערב ("בשמונה") - המופע הקרוב שעוד לא עבר; ביום אחר - 6-11 בבוקר,
     * 12 בצהריים, 1-5 אחר הצהריים. "הלילה בשתיים" - אחרי חצות. null = עכשיו.
     */
    private fun whenOf(s: SlotResult): LocalDateTime? {
        val now = now()
        val today = now.toLocalDate()
        val date = dateOf(s["date"], today)
        val t = s["time"]
        if (t == null) {
            if (date == null || date == today) return null
            return date.atTime(4, 0)
        }
        val p = t.split(":")
        val h = p[0].toIntOrNull() ?: return null
        val m = p.getOrNull(1)?.toIntOrNull() ?: 0
        val amb = s.meta["time_ambiguous"] == "true"
        val hours = if (amb) (if (h == 12) listOf(12, 0) else listOf(h % 12, h % 12 + 12)) else listOf(h % 24)
        val slack = now.minusMinutes(2)
        if (date == null || date == today) {
            val days = if (date == null) listOf(today, today.plusDays(1)) else listOf(today)
            val c = days.flatMap { d -> hours.map { d.atTime(LocalTime.of(it, m)) } }.sorted()
            val next = c.firstOrNull { !it.isBefore(slack) }
            if (next != null) return next
            val last = c.last()
            return if (last.hour < 4) last.plusDays(1) else last
        }
        val hh = if (!amb) h % 24 else when (h) { in 6..11 -> h; 12 -> 12; else -> (h % 12) + 12 }
        return date.atTime(LocalTime.of(hh, m))
    }

    private fun dateOf(code: String?, today: LocalDate): LocalDate? = when (code) {
        null -> null
        "today" -> today
        "tomorrow" -> today.plusDays(1)
        "day_after" -> today.plusDays(2)
        "weekend" -> { var d = today; while (d.dayOfWeek != DayOfWeek.FRIDAY && d.dayOfWeek != DayOfWeek.SATURDAY) d = d.plusDays(1); d }
        "sun", "mon", "tue", "wed", "thu", "fri", "sat" -> {
            val want = DAYS.indexOf(code)
            var d = today
            while ((d.dayOfWeek.value % 7) != want) d = d.plusDays(1)
            d
        }
        else -> runCatching { LocalDate.parse(code) }.getOrNull()
    }

    private fun hhmm(t: LocalDateTime) = String.format(Locale.ROOT, "%02d:%02d", t.hour, t.minute)
    private fun yyyymmdd(t: LocalDateTime) = t.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)

    private fun dayText(d: LocalDate): String {
        val today = now().toLocalDate()
        return when (d) {
            serviceDay(now()) -> "היום"
            today.plusDays(1) -> "מחר"
            else -> "ביום " + DAY_NAMES[d.dayOfWeek.value % 7]
        }
    }

    // ================================================================== ניסוח

    /** "08:04" -> "8:04" (כמו בשאר העוזר). */
    private fun clock(t: String): String = if (t.length == 5 && t[0] == '0') t.substring(1) else t

    private fun whenText(inMin: Int, time: String, ref: LocalDateTime): String {
        if (inMin in 0..59) return if (inMin == 0) "עכשיו" else Txt.inMinutes(inMin)
        val at = ref.plusMinutes(inMin.toLong())
        return (if (at.toLocalDate() != ref.toLocalDate()) "מחר " else "") + "ב-" + clock(time)
    }

    /** מתחת לשעת היציאה ברשימה: "בעוד 4 דק׳", "עכשיו", "מחר" - או כלום כשהשעה עצמה מספיקה. */
    private fun soon(inMin: Int, ref: LocalDateTime): String? = when {
        inMin == 0 -> "עכשיו"
        inMin in 1..59 -> "בעוד $inMin דק׳"
        ref.plusMinutes(inMin.toLong()).toLocalDate() != ref.toLocalDate() -> "מחר"
        else -> null
    }

    private fun heroOf(inMin: Int, time: String, ref: LocalDateTime): String =
        if (inMin in 0..59) (if (inMin == 0) "עכשיו" else "$inMin דק׳") else whenText(inMin, time, ref).removePrefix("ב-")

    private fun meters(m: Int): String = if (m < 1000) "$m מ׳" else String.format(Locale.ROOT, "%.1f ק״מ", m / 1000.0)

    private fun metersSpoken(m: Int): String = if (m < 1000) "$m מטר" else String.format(Locale.ROOT, "%.1f קילומטר", m / 1000.0)

    /** קוד תחנה מוקרא ספרה-ספרה ("2 1 8 6"). */
    private fun speakCode(c: String): String = c.toCharArray().joinToString(" ")

    private fun andList(l: List<String>): String = when (l.size) {
        0 -> ""
        1 -> l[0]
        else -> l.dropLast(1).joinToString(", ") + (if (l.last().firstOrNull()?.let { it in 'א'..'ת' } == true) " ו" else " ו-") + l.last()
    }

    /** שם (כיוון, תחנה בקו) שמתאים למה שנאמר - גם כשההכתבה שינתה אות ("רמוט" / "רמות"). */
    private fun close(name: String, said: String): Boolean =
        Moovidos.nameMatches(name, said) || TransitNames.similarity(name, said) >= 0.75

    private fun sameLine(a: String, b: String): Boolean = a.trim().equals(b.trim(), ignoreCase = true)

    /** בקשת תחבורה שמודל ההבנה ([LlmFallback]) כבר פענח למשבצות - בלי הסיווג והעוגן של [handle]. */
    fun fromModel(intent: String, s: SlotResult, raw: String): Reply? {
        env.log("תחבורה (מודל): $intent ${s.values}")
        return answer(intent, s, raw)
    }

    companion object {
        /** עד כמה זמן אחרי שאלת תחבורה שאלת המשך קצרה ("ומה עם 74?") עדיין נחשבת תחבורה. */
        private const val CONTEXT_MS = 10 * 60 * 1000L
        private const val CHOICE_MS = 3 * 60 * 1000L
        private const val LOCATION_MAX_AGE_MS = 10 * 60 * 1000L

        /** התאמה של שם תחנה לפי הצליל: מתחת ל-MIN - לא אותה תחנה; מעל GOOD - לא מחפשים לפי מילים; פער לשאלה "לאיזו?". */
        private const val MATCH_MIN = 0.6
        private const val MATCH_GOOD = 0.85
        private const val MATCH_MARGIN = 0.05

        private val DAYS = listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")
        private val DAY_NAMES = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת")

        /** מילה שמעידה על תחבורה ציבורית (עם תחיליות). */
        val TRANSIT_WORD = Regex(
            "(?<![א-ת])(ו|ש|ה|ב|ל|מ|כ|וה|וב|ול|ומ|שה|שב|כש|מה|לה|בה)?" +
                "(אוטובוס|אוטובוסים|קו|קווים|תחנה|תחנת|תחנות|רכבת|רכבות|רכבת קלה|רק\"ל|תחבורה ציבורית|תחב\"צ|מוקד הקווים)(?![א-ת])"
        )

        /** תחנות שאינן של תחבורה ציבורית. */
        val NOT_TRANSIT = Regex("תחנ(ת|ות) (ה)?(דלק|משטרה|כיבוי|כבאות|כבאים|רדיו|מד\"א|מדא|טעינה|הצלה|שאיבה|מזג|חלל|עבודה|מוניות|מונית)")

        /** "נווט ל..." - פותחים את המסלול במובידוס במקום לענות בשיחה. */
        /** מילת תחבורה לבד. */
        private val BARE = Regex("^(אוטובוס|אוטובוסים|תחבורה ציבורית|תחב\"צ|קווים|רכבת|רכבות|מסלול באוטובוס|נסיעה באוטובוס)$")

        private val NAV_VERB = Regex("^\\s*(נווט|תנווט|נווטי|תנווטי)(?![א-ת])")

        /** פתיחה של שאלת המשך: "ומה עם", "מה לגבי", "ולגבי", או ו' החיבור. */
        private val FOLLOW_UP = Regex("^(ו?מה (עם|לגבי|בנוגע ל)\\s*|ו?לגבי\\s*|ו-?(?=[א-ת0-9]))")

        /** מה שאפשר להחליף בשאלת המשך, לפי הכוונה הקודמת. */
        private val FOLLOW_KEYS = mapOf(
            "GET_DEPARTURES" to setOf("line", "stop", "stop_code", "time", "date", "direction"),
            "LINE_SCHEDULE" to setOf("line", "stop", "stop_code", "date", "which", "direction"),
            "LINE_INFO" to setOf("line", "direction", "via"),
            "FIND_ROUTE" to setOf("to", "time", "date"),
            "SEARCH_STOP" to setOf("stop", "stop_code"),
            "NEARBY_STOPS" to setOf("place"),
            "TRANSIT_DIAL" to setOf("line", "stop", "stop_code"),
        )
        private val BARE_DIRECTION = Regex("^(?:לכיוון |ל)(?!הדליק|כבות|התקשר|פתוח|שלוח|כתוב|הפעיל|הגביר|הנמיך)([א-ת][א-ת\\-]+(?: [א-ת][א-ת\\-]+)?)$")
        private val FREE_TEXT = setOf("stop", "to", "place", "via")
        private val PLACE_START = Regex("^(ב|ל|מ|אל |ליד |עד )")

        private val CITY_STREET = Regex("^(.+?) ל(רחוב .+)$")
        private val LINE_AT = Regex("^(\\d{1,3}[א-ת]?) ב([א-ת][א-ת\"\'\\- ]{2,})$")
        private val NOT_STOP = Regex("^(ה)?(בוקר|צהריים|צהרים|ערב|לילה|ינואר|פברואר|מרץ|מרס|אפריל|מאי|יוני|יולי|אוגוסט|ספטמבר|אוקטובר|נובמבר|דצמבר|" +
            "תשרי|חשוון|חשון|כסלו|טבת|שבט|אדר|ניסן|אייר|סיוון|סיון|תמוז|אב|אלול|חודש|שבוע|שנה|יום|עוד|ערך|אחוז|אחוזים|שקל|שקלים|דקות|שעות|" +
            "בית|עבודה|קול|רמקול)( |$)")
        private val DIAL_VERB = Regex("^(תתקשר|התקשר|חייג|תחייג|צלצל|תצלצל|תתקשרי|התקשרי|תחייגי)\\s")
        private val DIAL_ANCHOR = Regex("מוקד|(?<![א-ת])(ל|של |ב|מ)?תחנה \\d{3,6}(?!\\d)|(?<![א-ת])(ל|של )?קו \\S+.*(?<![א-ת])(ב|ל|מ)?(תחנה|תחנת) |" +
            "(?<![א-ת])(ל|של )?(כל )?ה?קווים(?![א-ת])|(?<![א-ת])ל(קו|אוטובוס) \\d{1,3}[א-ת]?(?![\\dא-ת])")

        /** "חייג למוקד של תחנה 2186" - חיוג דרך מובידוס (Brain בודק את זה לפני שמשפט חיוג הולך לאנשי הקשר). */
        @JvmStatic
        fun isDialRequest(t: String): Boolean = DIAL_VERB.containsMatchIn(t) && DIAL_ANCHOR.containsMatchIn(t)
    }
}
