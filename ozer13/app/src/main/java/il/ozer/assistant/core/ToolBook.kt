package il.ozer.assistant.core

import il.ozer.assistant.nlu.Nlu

/**
 * קובץ הכלים של העוזר: החלק שמתאר, בנפרד מהקוד, מה המודלים יכולים לבקש ומה העוזר עושה עם זה. לכל כלי - שם הקריאה
 * שמודל ההבנה כותב ([LlmCalls]) והפרטים שהיא מקבלת, הבקשה שהיא מפעילה בניסוח שהכללים מכירים (say), והאם היא רק
 * מוצעת בכפתור (ask) או רצה מיד. בנוסף - מאיזה ביטחון המסווג מבצע בעצמו כל כוונה (sure).
 *
 * הקובץ המובנה ארוז באפליקציה (משאב [RESOURCE]); קובץ מעודכן מייבאים בהגדרות (או בפתיחת הקובץ עם העוזר), באישור,
 * ונשמר ב-[FILE] - בלי גרסה חדשה של האפליקציה, וגם יחד עם מודל שאומן מחדש. הקובץ לא מריץ קוד ולא מוריד כלום: כלי
 * יכול רק להפעיל בקשה שהכללים כבר יודעים לבצע (עם האישורים שלהם), שאלת תחבורה מוכרת או חיפוש בדפדפן. הפורמט המלא
 * ב-README ("קובץ הכלים").
 */
class ToolBook private constructor(
    @JvmField val name: String,
    @JvmField val version: Int,
    @JvmField val tools: Map<String, Tool>,
    private val sure: Map<String, Double>,
    private val sureDefault: Double,
    /** הטקסט שממנו נקרא (לשמירה ולהשוואה). */
    @JvmField val json: String,
) {
    class Tool internal constructor(
        @JvmField val call: String,
        @JvmField val title: String,
        @JvmField val params: List<String>,
        /** רק הצעה בכפתור ("התכוונת ל…?"), לא ביצוע. */
        @JvmField val ask: Boolean,
        /** הכוונה של [TransitSkills] (המשבצות עוברות ישר), או null. */
        @JvmField val transit: String?,
        /** "weather" / "search": תשובה עם כפתור חיפוש בדפדפן, או null. */
        @JvmField val web: String?,
        internal val variants: List<Variant>,
        /** ה-say כפי שנכתב בקובץ (להשוואה בין גרסאות). */
        internal val raw: String,
    )

    internal class Variant(val cond: List<Pair<List<String>, List<String>>>, val template: List<Part>?)

    /** חלק של תבנית: טקסט קבוע, פרט ({a|b:le}), או קטע רשות ([...]) שנשמט כשחסר בו פרט. */
    internal class Part(val text: String?, val keys: List<String>?, val formats: List<String>, val optional: List<Part>?)

    /** הביטחון שממנו המסווג מבצע כוונה בעצמו; מתחתיו - הצעה בכפתור. לא פחות מסף הביצוע הכללי. */
    fun sureAt(intent: String): Double = maxOf(sure[intent] ?: sureDefault, Nlu.executeAt)

    /** הבקשה שהקריאה מפעילה, בניסוח של הכללים - או null כשחסר פרט הכרחי, או שאין כלי כזה. */
    fun say(c: LlmCalls.Call): String? {
        val t = tools[c.name] ?: return null
        for (v in t.variants) {
            if (!v.cond.all { (keys, want) -> matches(first(c, keys), want) }) continue
            return v.template?.let { render(it, c) }?.trim()?.ifEmpty { null }
        }
        return null
    }

    private fun first(c: LlmCalls.Call, keys: List<String>): String? {
        for (k in keys) c[k]?.let { return it }
        return null
    }

    private fun matches(value: String?, want: List<String>): Boolean =
        want.any { w -> if (w == "*") value != null else if (w.isEmpty()) value == null else value == w }

    private fun render(parts: List<Part>, c: LlmCalls.Call): String? {
        val sb = StringBuilder()
        for (p in parts) {
            when {
                p.text != null -> sb.append(p.text)
                p.optional != null -> render(p.optional, c)?.let { sb.append(it) }
                else -> sb.append(value(p, c) ?: return null)
            }
        }
        return sb.toString()
    }

    private fun value(p: Part, c: LlmCalls.Call): String? {
        var v: String = if (p.keys!!.size == 1 && p.keys[0] == WHEN) LlmCalls.whenHe(c) ?: return null else first(c, p.keys) ?: return null
        for (f in p.formats) {
            v = when (f) {
                "le" -> LlmCalls.le(v)
                "mi" -> LlmCalls.mi(v)
                "dur" -> LlmCalls.durHe(v) ?: return null
                "to" -> LlmCalls.PLACE[v] ?: LlmCalls.le(v)
                else -> return null
            }
        }
        return v
    }

    /** מה שונה מול ספר אחר, לשאלת האישור: שמות הכלים שנוספו, שהשתנו ושהוסרו. */
    fun diff(old: ToolBook): Triple<List<String>, List<String>, List<String>> {
        val added = ArrayList<String>()
        val changed = ArrayList<String>()
        for ((k, t) in tools) {
            val o = old.tools[k]
            if (o == null) added.add(t.title) else if (o.sig != t.sig) changed.add(t.title)
        }
        val removed = old.tools.filterKeys { it !in tools }.values.map { it.title }
        return Triple(added, changed, removed)
    }

    /** מה ישתנה מול ספר אחר, בשורות קצרות למשתמש (לשאלת האישור לפני ייבוא). */
    fun summary(old: ToolBook): String {
        val (added, changed, removed) = diff(old)
        fun names(l: List<String>) = l.take(8).joinToString(", ") + if (l.size > 8) " ועוד ${l.size - 8}" else ""
        val sb = StringBuilder("\"$name\", גרסה $version, ${tools.size - 1} כלים.")
        if (added.isNotEmpty()) sb.append("\nחדשים: ").append(names(added))
        if (changed.isNotEmpty()) sb.append("\nמשתנים: ").append(names(changed))
        if (removed.isNotEmpty()) sb.append("\nיוסרו: ").append(names(removed))
        if (added.isEmpty() && changed.isEmpty() && removed.isEmpty()) sb.append("\nהכלים זהים לאלה שבשימוש עכשיו.")
        sb.append("\nהקובץ קובע מה מודלי ההבנה יכולים לבקש ואיך העוזר מבצע. הוא לא מריץ קוד ולא מוריד כלום.")
        return sb.toString()
    }

    private val Tool.sig: String
        get() = params.joinToString(",") + "|" + ask + "|" + transit + "|" + web + "|" + raw

    /** הפרטים שכל קריאה מקבלת (לפענוח הפלט של המודל). */
    @JvmField
    val funcs: Map<String, List<String>> = tools.mapValues { it.value.params }

    companion object {
        const val RESOURCE = "ozer-tools.json"
        /** הקובץ שיובא (באחסון של העוזר). */
        const val FILE = "ozer-tools.json"
        const val MARK = "ozer_tools"
        const val FORMAT = 1
        const val MAX_CHARS = 200000
        const val MAX_TOOLS = 150
        private const val WHEN = "when"
        private val FORMATS = setOf("le", "mi", "dur", "to")
        private val WEB = setOf("weather", "search")
        private val NAME = Regex("[a-z_]{1,30}")
        private val KEY = Regex("[a-z_]{1,24}")
        private val INTENT = Regex("[A-Z_]{1,30}")

        /** הכוונות של [TransitSkills] שקריאה יכולה להפעיל. */
        @JvmField
        val TRANSIT = setOf("GET_DEPARTURES", "FIND_ROUTE", "NEARBY_STOPS", "SEARCH_STOP", "LINE_INFO", "LINE_SCHEDULE", "TRANSIT_DIAL")

        /** הקובץ שארוז באפליקציה. קובץ מובנה לא תקין הוא באג של הבנייה - נכשלים מיד (גם בבדיקות). */
        @JvmStatic
        val builtin: ToolBook by lazy {
            val s = ToolBook::class.java.getResourceAsStream(RESOURCE)!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parse(s)
        }

        @Volatile private var active: ToolBook? = null

        /** הספר שבשימוש: זה שיובא (אם יש ותקין), אחרת המובנה. */
        @JvmStatic
        fun current(): ToolBook = active ?: builtin

        @JvmStatic
        fun imported(): Boolean = active != null

        /**
         * נקרא כשהמוח עולה: קובץ שיובא נכנס לשימוש אם הוא תקין ולא ישן מהמובנה (אחרי עדכון של האפליקציה המובנה
         * חדש יותר, והקובץ שיובא נשאר בצד עד שמייבאים חדש).
         */
        @JvmStatic
        fun load(env: Env) {
            active = null
            val s = try {
                env.read(FILE)
            } catch (e: RuntimeException) {
                null
            }
            if (s.isNullOrBlank()) return
            try {
                val b = parse(s)
                if (b.version < builtin.version) {
                    env.log("קובץ הכלים שיובא (גרסה ${b.version}) ישן מהמובנה (גרסה ${builtin.version}) - משתמשים במובנה")
                    return
                }
                active = b
            } catch (e: IllegalArgumentException) {
                env.log("קובץ הכלים שיובא לא תקין (${e.message}) - משתמשים במובנה")
            }
        }

        /** שמירת קובץ שנבדק ואושר, והפעלתו. */
        @JvmStatic
        fun install(env: Env, book: ToolBook) {
            env.write(FILE, book.json)
            active = book
        }

        /** חזרה לכלים המובנים. */
        @JvmStatic
        fun reset(env: Env) {
            env.write(FILE, "")
            active = null
        }

        /** האם הטקסט נראה כמו קובץ כלים של העוזר (ולא כרטיסי כלים של [Tools]). */
        @JvmStatic
        fun looksLike(json: String?): Boolean = json != null && json.length <= MAX_CHARS && Regex("\"$MARK\"\\s*:").containsMatchIn(json)

        private fun bad(msg: String): Nothing = throw IllegalArgumentException(msg)

        /**
         * קובץ שהמשתמש בחר לייבא: פענוח, ובדיקה שהוא לא ישן מהכלים שארוזים באפליקציה (אחרת [load] היה מתעלם ממנו).
         * לא תקין או ישן - [IllegalArgumentException] עם הסבר.
         */
        @JvmStatic
        fun candidate(json: String): ToolBook {
            val b = parse(json)
            if (b.version < builtin.version) bad("הקובץ (גרסה ${b.version}) ישן מהכלים שבאפליקציה (גרסה ${builtin.version})")
            return b
        }

        /** פענוח ובדיקה. קובץ לא תקין - [IllegalArgumentException] עם הסבר למשתמש. */
        @JvmStatic
        fun parse(json: String): ToolBook {
            if (json.length > MAX_CHARS) bad("הקובץ גדול מדי")
            val root = Json.parse(json) as? Map<*, *> ?: bad("צריך אובייקט JSON עם \"$MARK\" ו-\"tools\"")
            val fmt = (root[MARK] as? Number)?.toInt() ?: bad("חסר \"$MARK\" - זה לא קובץ כלים של העוזר")
            if (fmt != FORMAT) bad("פורמט $fmt לא מוכר לגרסה הזאת של העוזר (מוכר: $FORMAT)")
            val version = (root["version"] as? Number)?.toInt()?.takeIf { it in 1..1000000 } ?: bad("חסר \"version\" (מספר שלם)")
            val name = (root["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() && it.length <= 60 } ?: "כלי העוזר"
            val list = root["tools"] as? List<*> ?: bad("חסר \"tools\" (רשימה)")
            if (list.size > MAX_TOOLS) bad("יותר מ-$MAX_TOOLS כלים")
            val tools = LinkedHashMap<String, Tool>()
            for (o in list) {
                val m = o as? Map<*, *> ?: bad("כלי שאינו אובייקט")
                val call = m["call"] as? String ?: bad("כלי בלי \"call\"")
                if (!NAME.matches(call)) bad("שם קריאה לא תקין: $call")
                if (call in tools) bad("הקריאה $call מופיעה פעמיים")
                try {
                    tools[call] = tool(call, m)
                } catch (e: IllegalArgumentException) {
                    bad("$call: ${e.message}")
                }
            }
            if (tools.isEmpty()) bad("אין כלים בקובץ")
            if ("none" !in tools) tools["none"] = Tool("none", "לא בקשה", emptyList(), false, null, null, emptyList(), "")
            val sure = HashMap<String, Double>()
            var def = 0.95
            (root["sure"] as? Map<*, *>)?.forEach { (k, v) ->
                val x = (v as? Number)?.toDouble() ?: bad("sure.$k צריך להיות מספר")
                if (x < 0.5 || x > 2.0) bad("sure.$k צריך להיות בין 0.5 ל-2")
                if (k == "default") def = x
                else if (k is String && INTENT.matches(k)) sure[k] = x
                else bad("sure: שם כוונה לא תקין: $k")
            }
            return ToolBook(name, version, tools, sure, def, json)
        }

        private fun tool(call: String, m: Map<*, *>): Tool {
            val params = ArrayList<String>()
            val ps = m["params"]
            if (ps != null && ps !is List<*>) bad("\"params\" צריך להיות רשימה")
            for (p in (ps as? List<*>).orEmpty()) {
                if (p !is String || !KEY.matches(p)) bad("שם פרט לא תקין: $p")
                params.add(p)
            }
            if (params.size > 12) bad("יותר מדי פרטים")
            val title = (m["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() && it.length <= 60 } ?: call
            val ask = when (m["ask"]) { null, false -> false; true -> true; else -> bad("\"ask\" צריך להיות true או false") }
            val transit = m["transit"]?.let { it as? String ?: bad("\"transit\" צריך להיות טקסט") }
            if (transit != null && transit !in TRANSIT) bad("שאלת תחבורה לא מוכרת: $transit")
            val web = m["web"]?.let { it as? String ?: bad("\"web\" צריך להיות טקסט") }
            if (web != null && web !in WEB) bad("\"web\" לא מוכר: $web (weather, search)")
            if (web == "search" && "query" !in params) bad("\"web\": \"search\" צריך פרט בשם query")
            val variants = ArrayList<Variant>()
            when (val s = m["say"]) {
                null -> {}
                is String -> variants.add(Variant(emptyList(), template(s, params)))
                is List<*> -> for (x in s) {
                    when (x) {
                        is String -> variants.add(Variant(emptyList(), template(x, params)))
                        is Map<*, *> -> {
                            val cond = ArrayList<Pair<List<String>, List<String>>>()
                            (x["if"] as? Map<*, *>)?.forEach { (k, v) ->
                                val keys = (k as String).split("|")
                                for (key in keys) if (key !in params) bad("תנאי על פרט שלא ברשימה: $key")
                                val want = when (v) {
                                    is String -> listOf(v)
                                    is List<*> -> v.map { it as? String ?: bad("ערך של תנאי צריך להיות טקסט") }
                                    else -> bad("ערך של תנאי צריך להיות טקסט או רשימה")
                                }
                                cond.add(keys to want)
                            }
                            val say = x["say"]
                            if (say != null && say !is String) bad("\"say\" בתוך וריאנט צריך להיות טקסט או null")
                            variants.add(Variant(cond, (say as String?)?.let { template(it, params) }))
                        }
                        else -> bad("וריאנט של \"say\" צריך להיות טקסט או אובייקט")
                    }
                }
                else -> bad("\"say\" צריך להיות טקסט או רשימה")
            }
            if (variants.size > 20) bad("יותר מדי וריאנטים")
            if (call != "none" && variants.isEmpty() && transit == null) bad("אין \"say\" ואין \"transit\" - הכלי לא עושה כלום")
            return Tool(call, title, params, ask, transit, web, variants, m["say"]?.toString() ?: "")
        }

        private val HOLE = Regex("\\{([a-z_|]+)((?::[a-z]+)*)\\}")

        private fun template(s: String, params: List<String>, inner: Boolean = false): List<Part> {
            if (s.length > 200) bad("ניסוח ארוך מדי")
            val out = ArrayList<Part>()
            var i = 0
            val lit = StringBuilder()
            fun flush() {
                if (lit.isNotEmpty()) { out.add(Part(lit.toString(), null, emptyList(), null)); lit.setLength(0) }
            }
            while (i < s.length) {
                val ch = s[i]
                when (ch) {
                    '[' -> {
                        if (inner) bad("קטע רשות בתוך קטע רשות: $s")
                        val end = s.indexOf(']', i)
                        if (end < 0) bad("חסר ] בניסוח: $s")
                        flush()
                        out.add(Part(null, null, emptyList(), template(s.substring(i + 1, end), params, true)))
                        i = end + 1
                    }
                    '{' -> {
                        val m = HOLE.find(s, i)?.takeIf { it.range.first == i } ?: bad("פרט לא תקין בניסוח: $s")
                        val keys = m.groupValues[1].split("|")
                        for (k in keys) if (k != WHEN && k !in params) bad("{$k} - אין פרט כזה ב-params")
                        val fs = m.groupValues[2].split(":").filter { it.isNotEmpty() }
                        for (f in fs) if (f !in FORMATS) bad("עיצוב לא מוכר: $f (le, mi, dur, to)")
                        flush()
                        out.add(Part(null, keys, fs, null))
                        i = m.range.last + 1
                    }
                    ']', '}' -> bad("סוגר מיותר בניסוח: $s")
                    else -> { lit.append(ch); i++ }
                }
            }
            flush()
            return out
        }
    }
}
