package il.ozer.assistant.nlu

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * הממשק של מובידוס לאפליקציות אחרות, גרסת-ממשק 1 (המסמך INTENT_API.md של מובידוס, 9.12.2026):
 * בניית שאילתות JSON, קישורי moovidos:// לפתיחת מסכים, ופענוח תשובות. בלי אנדרואיד - השליחה עצמה ב-sys
 * (Env.moovidos), כך שהכול נבדק ב-JVM.
 *
 * תזכורות מהמסמך: אין זמן אמת (הלוח המתוכנן); יום השירות מתחיל ב-04:00; עד 30 שאילתות בדקה ו-600 ביום;
 * time = "HH:MM", date = "yyyyMMdd"; שאילתת stop צריכה קוד - תחנה בטקסט עוברת קודם דרך search / resolve.
 */
object Moovidos {
    const val PKG = "ari.moovidos.com"
    const val ACTION_QUERY = "ari.moovidos.com.action.QUERY"
    const val EXTRA_QUERY = "query"
    const val EXTRA_RESULT = "result"
    const val EXTRA_REPLY = "reply"

    // ------------------------------------------------------------------ שאילתות

    fun info(): JSONObject = JSONObject().put("type", "info")

    fun search(q: String, tab: String = "all", limit: Int = 10): JSONObject =
        JSONObject().put("type", "search").put("q", q).put("tab", tab).put("limit", limit.coerceIn(1, 30))

    fun resolve(q: String): JSONObject = JSONObject().put("type", "resolve").put("q", q)

    fun stop(code: String, departures: Int = 3, time: String? = null, date: String? = null): JSONObject {
        val o = JSONObject().put("type", "stop").put("code", code).put("departures", departures.coerceIn(1, 10))
        if (time != null) o.put("time", time)
        if (date != null) o.put("date", date)
        return o
    }

    fun line(line: String, agencyId: String? = null): JSONObject {
        val o = JSONObject().put("type", "line").put("line", line)
        if (agencyId != null) o.put("agency_id", agencyId)
        return o
    }

    fun lineStops(variantId: Long): JSONObject = JSONObject().put("type", "line_stops").put("variant_id", variantId)

    fun schedule(variantId: Long, stopCode: String?, date: String?): JSONObject {
        val o = JSONObject().put("type", "schedule").put("variant_id", variantId)
        if (stopCode != null) o.put("stop_code", stopCode)
        if (date != null) o.put("date", date)
        return o
    }

    fun nearby(lat: Double, lon: Double, limit: Int = 5): JSONObject =
        JSONObject().put("type", "nearby").put("lat", lat).put("lon", lon).put("limit", limit.coerceIn(1, 30))

    /** מקום במסלול: טקסט, תחנה או נקודה. */
    sealed class Place {
        abstract fun json(): Any
        /** הצורה בקישור moovidos://route: stop:2186 / 31.77,35.21 / טקסט. */
        abstract fun link(): String

        data class Text(val text: String) : Place() {
            override fun json(): Any = text
            override fun link(): String = text
        }

        data class Stop(val code: String) : Place() {
            override fun json(): Any = JSONObject().put("stop", code)
            override fun link(): String = "stop:$code"
        }

        data class Point(val lat: Double, val lon: Double, val name: String?) : Place() {
            override fun json(): Any = JSONObject().put("lat", lat).put("lon", lon).also { if (name != null) it.put("name", name) }
            override fun link(): String = String.format(Locale.ROOT, "%.6f,%.6f", lat, lon)
        }
    }

    fun route(from: Place, to: Place, time: String?, date: String?, arriveBy: Boolean, limit: Int = 3): JSONObject {
        val o = JSONObject().put("type", "route").put("from", from.json()).put("to", to.json())
            .put("limit", limit.coerceIn(1, 8))
        if (time != null) o.put("time", time)
        if (date != null) o.put("date", date)
        if (arriveBy) o.put("arrive_by", true)
        return o
    }

    /** line: קו אחד, כמה קווים מופרדים ב-* ("71*74"), או null לכל הקווים בתחנה. */
    fun dial(code: String, line: String?): JSONObject {
        val o = JSONObject().put("type", "dial").put("code", code)
        if (line != null) o.put("line", line)
        return o
    }

    // ------------------------------------------------------------------ קישורים (בלי אישור המשתמש - רק פותחים מסך)

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun linkStop(code: String) = "moovidos://stop/${enc(code)}"

    fun linkLine(line: String, agencyId: String?) =
        "moovidos://line/${enc(line)}" + (if (agencyId != null) "?agency_id=${enc(agencyId)}" else "")

    fun linkLineRef(ref: String) = "moovidos://line?ref=${enc(ref)}"

    fun linkLineStops(variantId: Long, stopCode: String?) =
        "moovidos://line_stops?variant_id=$variantId" + (if (stopCode != null) "&stop=${enc(stopCode)}" else "")

    /** from == null - מהמיקום הנוכחי (מובידוס מחשבת לבד). */
    fun linkRoute(from: Place?, to: Place, time: String?, date: String?, arriveBy: Boolean): String {
        val q = ArrayList<String>()
        if (from != null) q.add("from=" + enc(from.link()))
        q.add("to=" + enc(to.link()))
        if (time != null) q.add("time=" + enc(time))
        if (date != null) q.add("date=" + enc(date))
        if (arriveBy) q.add("arrive_by=1")
        return "moovidos://route?" + q.joinToString("&")
    }

    fun linkSearch(q: String) = "moovidos://search?q=${enc(q)}"

    fun linkNearby(lat: Double, lon: Double, name: String?) =
        String.format(Locale.ROOT, "moovidos://nearby?lat=%.6f&lon=%.6f", lat, lon) + (if (name != null) "&name=${enc(name)}" else "")

    // ------------------------------------------------------------------ תשובות

    /** תשובה: data כשהצליח, אחרת error (מהמסמך, או no_answer כשלא חזרה תשובה בכלל). */
    class Result(val data: JSONObject?, val error: String?, val message: String?) {
        val ok: Boolean get() = data != null
    }

    fun parse(json: String?): Result {
        if (json.isNullOrBlank()) return Result(null, "no_answer", null)
        return try {
            val o = JSONObject(json)
            if (o.optBoolean("ok", false)) Result(o.optJSONObject("data") ?: JSONObject(), null, null)
            else Result(null, o.str("error") ?: "internal", o.str("message"))
        } catch (e: Exception) {
            Result(null, "internal", e.toString())
        }
    }

    /** הסבר בעברית לשגיאה כללית (שגיאות "לא נמצא" מנוסחות במקום שבו ידוע מה חיפשו). */
    fun errorText(error: String?): String = when (error) {
        "denied" -> "מובידוס לא אישרה לעוזר לקבל ממנה מידע. בשאלה הבאה מובידוס תשאל שוב; אם נבחר שם \"לא\", אפשר לבטל את הבחירה " +
            "במובידוס: הגדרות ← כללי ← אפליקציות מחוברות."
        "rate_limited" -> "יותר מדי שאלות למובידוס בזמן קצר. אפשר לנסות שוב בעוד דקה."
        "not_ready" -> "מובידוס עוד לא מוכנה במכשיר: צריך להפעיל אותה או להוריד בה נתונים."
        "no_answer" -> "מובידוס לא ענתה. אפשר לנסות שוב, או לפתוח את מובידוס."
        "bad_request" -> "מובידוס לא הבינה את השאילתה."
        else -> "משהו השתבש בשאלה למובידוס."
    }

    // ------------------------------------------------------------------ עזרים לקריאת התשובות

    fun JSONArray?.objects(): List<JSONObject> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optJSONObject(it) }
    }

    fun JSONArray?.strings(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { if (isNull(it)) null else optString(it) }
    }

    /**
     * מחרוזת, או null כשהשדה חסר, null או ריק. לא optString(key, null): ב-org.json של אנדרואיד ערך null של JSON
     * חוזר משם כמחרוזת "null" (בספרייה שבבדיקות ה-JVM - כ-null), וכך הקוד מתנהג אותו דבר בטלפון ובבדיקות.
     */
    fun JSONObject.str(key: String): String? = if (isNull(key)) null else optString(key).ifEmpty { null }

    /** השוואת שמות: בלי ה' הידיעה, גרשיים, מקפים ורווחים כפולים. */
    fun fold(s: String): String = s.lowercase(Locale.ROOT)
        .replace(Regex("[\"'׳״`.,()\\-/]"), " ")
        .split(Regex("\\s+")).filter { it.isNotEmpty() }
        .joinToString(" ") { if (it.length > 2 && it.startsWith("ה")) it.substring(1) else it }

    /** האם השם [name] מתאים למה שנאמר [said] (אחד מכיל את השני, אחרי קיפול). */
    fun nameMatches(name: String, said: String): Boolean {
        val a = fold(name)
        val b = fold(said)
        if (a.isEmpty() || b.isEmpty()) return false
        return a.contains(b) || b.contains(a)
    }
}
