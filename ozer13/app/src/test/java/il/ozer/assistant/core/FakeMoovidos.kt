package il.ozer.assistant.core

import il.ozer.assistant.nlu.Moovidos
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * מובידוס מזויפת לבדיקות: רשת קטנה ובדויה (קודים, זמנים ומיקומים לא אמיתיים) שעונה על שאילתות בפורמט של
 * INTENT_API.md - search, resolve, stop, line, line_stops, schedule, nearby, route, dial, info - והשגיאות שלו.
 * כל כיוון יוצא מתחנת המוצא כל 20 דקות בין 05:40 ל-23:40.
 */
class FakeMoovidos(private val clock: () -> Calendar) {
    /** לבדיקת שגיאות: כל שאילתה תחזיר את השגיאה הזו. */
    var failWith: String? = null

    class Stop(val code: String, val name: String, val lat: Double, val lon: Double, val train: Boolean = false)
    class Variant(val id: Long, val line: String, val agencyId: String, val agency: String, val ref: String, val headsign: String,
                  val stops: List<String>, val offsets: List<Int>)
    class Place(val kind: String, val name: String, val lat: Double, val lon: Double)

    val stops = listOf(
        Stop("2186", "סילבר/הרב הרצוג", 31.7480, 35.2050),
        Stop("2187", "סילבר/הרב הרצוג", 31.7482, 35.2053),
        Stop("3519", "גילה/מסוף", 31.7300, 35.1850),
        Stop("3523", "גבעת התחמושת", 31.7960, 35.2250),
        Stop("4001", "התחנה המרכזית/יפו", 31.7890, 35.2030),
        Stop("4002", "רמות/מסוף", 31.8160, 35.1950),
        Stop("5100", "תחנת רכבת ירושלים - יצחק נבון", 31.7885, 35.2025, train = true),
        Stop("6010", "קניון מלחה", 31.7512, 35.1878),
        Stop("6020", "דרך חברון/גן הפעמון", 31.7605, 35.2232),
        Stop("7001", "הר חומה/מסוף", 31.7210, 35.2240),
        Stop("9001", "בת ים/מסוף", 32.0170, 34.7450),
        Stop("9002", "תל אביב/ארלוזורוב", 32.0830, 34.7980),
        // תחנות בדויות לבדיקות של פענוח שמות (גם השמות, הקודים והמיקומים בדויים)
        Stop("8102", "נחום מרגולין/אבא הלל סילבר", 31.7470, 35.2010),
        Stop("8110", "דניאל הנשיא/קפלן", 31.7960, 35.2200),
        Stop("8201", "שדרות הברוש/האלון", 31.9000, 35.0100),
        Stop("8202", "כיכר התמר", 31.9100, 35.0200),
    ).associateBy { it.code }

    val variants = listOf(
        Variant(2258, "71", "16", "סופרבוס", "17071", "גילה", listOf("4002", "3523", "8110", "4001", "2186", "8102", "3519"), listOf(0, 8, 12, 18, 30, 35, 40)),
        Variant(2259, "71", "16", "סופרבוס", "17071", "רמות", listOf("3519", "8102", "2187", "4001", "8110", "3523", "4002"), listOf(0, 5, 10, 22, 27, 32, 40)),
        Variant(2301, "74", "16", "סופרבוס", "17074", "הר חומה", listOf("4001", "6020", "2186", "7001"), listOf(0, 10, 18, 30)),
        Variant(2302, "74", "16", "סופרבוס", "17074", "התחנה המרכזית", listOf("7001", "2187", "6020", "4001"), listOf(0, 12, 20, 30)),
        Variant(1801, "18", "3", "אגד", "30018", "קניון מלחה", listOf("3523", "4001", "6020", "6010"), listOf(0, 9, 20, 32)),
        Variant(1802, "18", "3", "אגד", "30018", "גבעת התחמושת", listOf("6010", "6020", "4001", "3523"), listOf(0, 12, 23, 32)),
        Variant(7101, "71", "5", "דן", "50071", "בת ים", listOf("9002", "9001"), listOf(0, 35)),
        Variant(7102, "71", "5", "דן", "50071", "תל אביב", listOf("9001", "9002"), listOf(0, 35)),
        // קו בדוי (גם המספר), דרך התחנות הבדויות
        Variant(3051, "305", "16", "סופרבוס", "17305", "כיכר התמר", listOf("8201", "8202"), listOf(0, 14)),
        Variant(3052, "305", "16", "סופרבוס", "17305", "שדרות הברוש", listOf("8202", "8201"), listOf(0, 14)),
    ).associateBy { it.id }

    val places = listOf(
        Place("address", "יפו 97, ירושלים", 31.7840, 35.2140),
        Place("place", "הכותל המערבי", 31.7767, 35.2345),
        Place("place", "קניון מלחה", 31.7510, 35.1876),
        Place("place", "בית ישראל", 31.7890, 35.2230),
        Place("place", "גן הפעמון", 31.7600, 35.2230),
        Place("place", "גילה", 31.7310, 35.1860),
        Place("place", "רמות", 31.8150, 35.1960),
        Place("place", "ספריית מוריה", 31.7920, 35.2210),
        Place("address", "נחום מרגולין 12, ירושלים", 31.7468, 35.2008),
        Place("place", "מוזיאון שקד", 32.0460, 34.8430),
    )

    private val trips = (0 until 55).map { 5 * 60 + 40 + 20 * it } // דקות מחצות, ביציאה מתחנת המוצא

    fun answer(query: String): String {
        val q = try {
            JSONObject(query)
        } catch (e: Exception) {
            return err("bad_request", "not json")
        }
        failWith?.let { return err(it, null) }
        return try {
            when (q.optString("type")) {
                "info" -> ok(q, JSONObject().put("api_version", 1).put("app_version", "fake").put("data_from", "20261201").put("data_to", "20261231"))
                "search" -> search(q)
                "resolve" -> ok(q, JSONObject().put("places", JSONArray(resolve(q.optString("q")).map { it.second })))
                "stop" -> stop(q)
                "line" -> line(q)
                "line_stops" -> lineStops(q)
                "schedule" -> schedule(q)
                "nearby" -> nearby(q)
                "route" -> route(q)
                "dial" -> dial(q)
                else -> err("bad_request", "type")
            }
        } catch (e: NotFound) {
            err(e.code, e.message)
        }
    }

    private class NotFound(val code: String, msg: String) : Exception(msg)

    private fun ok(q: JSONObject, data: JSONObject): String =
        JSONObject().put("ok", true).put("type", q.optString("type")).put("data", data).also { if (q.has("id")) it.put("id", q.get("id")) }.toString()

    private fun err(code: String, msg: String?): String =
        JSONObject().put("ok", false).put("error", code).also { if (msg != null) it.put("message", msg) }.toString()

    // ---------------------------------------------------------------- זמן

    private fun refMinutes(q: JSONObject): Int {
        val t = q.optString("time", "")
        if (t.matches(Regex("\\d{2}:\\d{2}"))) return t.substring(0, 2).toInt() * 60 + t.substring(3).toInt()
        val c = clock()
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    private fun hm(m: Int): String = String.format(Locale.ROOT, "%02d:%02d", (m / 60) % 24, m % 60)

    private fun linesAt(code: String): List<Variant> = variants.values.filter { code in it.stops }

    private fun timesAt(v: Variant, code: String): List<Int> {
        val i = v.stops.indexOf(code)
        return trips.map { it + v.offsets[i] }
    }

    // ---------------------------------------------------------------- שאילתות

    private fun stopJson(s: Stop) = JSONObject().put("code", s.code).put("name", s.name).put("address", s.name)
        .put("lat", s.lat).put("lon", s.lon).put("lines", JSONArray(linesAt(s.code).map { it.line }.distinct()))

    private fun search(q: JSONObject): String {
        val words = q.optString("q").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lineTok = words.firstOrNull { it.matches(Regex("\\d{1,3}[א-ת]?")) }
        val text = words.filter { it != lineTok }.joinToString(" ")
        val outLines = JSONArray()
        val outStops = JSONArray()
        if (lineTok != null) {
            for ((ref, vs) in variants.values.filter { it.line == lineTok }.groupBy { it.ref }) {
                val v = vs[0]
                outLines.put(JSONObject().put("line", v.line).put("agency_id", v.agencyId).put("agency", v.agency).put("ref", ref)
                    .put("destinations", JSONArray(vs.map { it.headsign })))
            }
        }
        val codeTok = words.firstOrNull { it.matches(Regex("\\d{4,6}")) }
        val matched = when {
            codeTok != null -> listOfNotNull(stops[codeTok])
            text.isNotEmpty() -> stops.values.filter { wordsMatch(it.name, text) }
            else -> emptyList()
        }
        for (s in matched) {
            val o = stopJson(s)
            if (lineTok != null) {
                linesAt(s.code).firstOrNull { it.line == lineTok && it.agencyId != "5" }?.let { v ->
                    o.put("line_context", JSONObject().put("line", v.line).put("agency_id", v.agencyId).put("variant_id", v.id).put("headsign", v.headsign))
                }
            }
            outStops.put(o)
        }
        return ok(q, JSONObject().put("lines", outLines).put("stops", outStops).put("places", JSONArray()))
    }

    /**
     * החיפוש: כל מילה שנאמרה היא תחילת מילה בשם (כך נראה החיפוש של מובידוס ביומן: שם שנקצצה
     * ממנו האות הראשונה לא נמצא). זו הנחה מהיומן, לא מהקוד של מובידוס.
     */
    private fun wordsMatch(name: String, said: String): Boolean {
        val n = Moovidos.fold(name).split(' ')
        val s = Moovidos.fold(said).split(' ').filter { it.isNotEmpty() }
        return s.isNotEmpty() && s.all { w -> n.any { it.startsWith(w) } }
    }

    /** טקסט -> מקומות (תחנות ואז מקומות), כמו resolve: exact = שם זהה. */
    private fun resolve(text: String): List<Pair<Pair<Double, Double>, JSONObject>> {
        val out = ArrayList<Pair<Pair<Double, Double>, JSONObject>>()
        val t = text.trim()
        stops[t]?.let { s -> out.add((s.lat to s.lon) to stopJson(s).put("kind", "stop").put("exact", true)) }
        for (p in places) {
            if (Moovidos.fold(p.name).startsWith(Moovidos.fold(t)) || Moovidos.fold(t).startsWith(Moovidos.fold(p.name)) || wordsMatch(p.name, t)) {
                out.add((p.lat to p.lon) to JSONObject().put("kind", p.kind).put("name", p.name).put("lat", p.lat).put("lon", p.lon)
                    .put("exact", Moovidos.fold(p.name) == Moovidos.fold(t)))
            }
        }
        for (s in stops.values) {
            if (Moovidos.fold(s.name).startsWith(Moovidos.fold(t))) {
                out.add((s.lat to s.lon) to stopJson(s).put("kind", "stop").put("exact", Moovidos.fold(s.name) == Moovidos.fold(t)))
            }
        }
        return out
    }

    private fun stop(q: JSONObject): String {
        val s = stops[q.optString("code")] ?: throw NotFound("not_found", "stop " + q.optString("code"))
        val n = q.optInt("departures", 3).coerceIn(1, 10)
        val ref = refMinutes(q)
        val o = stopJson(s)
        o.put("dial", if (s.train) JSONObject.NULL else dialJson(s, null))
        val lines = JSONArray()
        for ((ref2, vs) in linesAt(s.code).groupBy { it.ref }) {
            val dirs = JSONArray()
            for (v in vs) {
                if (v.stops.last() == s.code) continue // תחנה אחרונה: אין יציאות
                val times = timesAt(v, s.code)
                val next = times.filter { it >= ref }.take(n).toMutableList()
                var extra = 0
                while (next.size < n) next.add(times[extra++] + 24 * 60) // מחר
                dirs.put(JSONObject().put("headsign", v.headsign).put("variant_id", v.id).put("variant_ids", JSONArray(listOf(v.id)))
                    .put("departures", JSONArray(next.map { JSONObject().put("time", hm(it)).put("in_minutes", it - ref) })))
            }
            val v = vs[0]
            if (dirs.length() > 0) {
                lines.put(JSONObject().put("line", v.line).put("agency_id", v.agencyId).put("agency", v.agency).put("ref", ref2).put("directions", dirs))
            }
        }
        return ok(q, o.put("lines", lines))
    }

    private fun line(q: JSONObject): String {
        val vs = if (q.has("ref")) variants.values.filter { it.ref == q.optString("ref") }
        else variants.values.filter { it.line == q.optString("line") && (!q.has("agency_id") || it.agencyId == q.optString("agency_id")) }
        val routes = JSONArray()
        for ((ref, g) in vs.groupBy { it.ref }) {
            val v = g[0]
            routes.put(JSONObject().put("line", v.line).put("agency_id", v.agencyId).put("agency", v.agency).put("ref", ref)
                .put("directions", JSONArray(g.map { JSONObject().put("headsign", it.headsign).put("variant_id", it.id) })))
        }
        return ok(q, JSONObject().put("routes", routes))
    }

    private fun variantOf(q: JSONObject): Variant =
        variants[q.optLong("variant_id")] ?: throw NotFound("not_found", "variant " + q.optLong("variant_id"))

    private fun lineStops(q: JSONObject): String {
        val v = variantOf(q)
        val arr = JSONArray()
        v.stops.forEachIndexed { i, c ->
            val s = stops[c]!!
            arr.put(JSONObject().put("seq", i).put("code", c).put("name", s.name).put("lat", s.lat).put("lon", s.lon).put("offset_minutes", v.offsets[i]))
        }
        return ok(q, JSONObject().put("variant_id", v.id).put("line", v.line).put("agency", v.agency).put("headsign", v.headsign)
            .put("ref", v.ref).put("stops", arr))
    }

    private fun schedule(q: JSONObject): String {
        val v = variantOf(q)
        val code = if (q.has("stop_code")) q.optString("stop_code") else v.stops[0]
        if (code !in v.stops) throw NotFound("not_found", "stop $code")
        val o = JSONObject().put("variant_id", v.id).put("line", v.line).put("agency", v.agency).put("headsign", v.headsign)
            .put("ref", v.ref).put("date", q.optString("date", "20261209")).put("times", JSONArray(timesAt(v, code).map { hm(it) }))
        if (q.has("stop_code")) o.put("stop_code", code)
        return ok(q, o)
    }

    private fun meters(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Int {
        val dy = (aLat - bLat) * 111_320.0
        val dx = (aLon - bLon) * 111_320.0 * cos(Math.toRadians((aLat + bLat) / 2))
        return sqrt(dx * dx + dy * dy).roundToInt()
    }

    private fun nearby(q: JSONObject): String {
        val lat = q.getDouble("lat")
        val lon = q.getDouble("lon")
        val n = q.optInt("limit", 10).coerceIn(1, 30)
        val arr = JSONArray()
        for (s in stops.values.sortedBy { meters(lat, lon, it.lat, it.lon) }.filter { meters(lat, lon, it.lat, it.lon) < 3000 }.take(n)) {
            arr.put(stopJson(s).put("distance_m", meters(lat, lon, s.lat, s.lon)))
        }
        return ok(q, JSONObject().put("stops", arr))
    }

    /** מקום במסלול -> נקודה, או null כשלא נמצא. */
    private fun point(p: Any?): Pair<Double, Double>? = when (p) {
        is String -> resolve(p).firstOrNull()?.first
        is JSONObject -> when {
            p.has("stop") -> stops[p.optString("stop")]?.let { it.lat to it.lon }
            p.has("lat") -> p.getDouble("lat") to p.getDouble("lon")
            p.has("text") -> resolve(p.optString("text")).firstOrNull()?.first
            else -> null
        }
        else -> null
    }

    private fun route(q: JSONObject): String {
        val from = point(q.opt("from")) ?: return err("from_not_found", q.opt("from").toString())
        val to = point(q.opt("to")) ?: return err("to_not_found", q.opt("to").toString())
        val ref = refMinutes(q)
        val near = { p: Pair<Double, Double> -> stops.values.filter { meters(p.first, p.second, it.lat, it.lon) <= 1500 } }
        val starts = near(from)
        val ends = near(to)
        class J(val v: Variant, val a: Stop, val b: Stop, val dep: Int, val arr: Int, val walk: Int)
        val js = ArrayList<J>()
        for (v in variants.values) for (a in starts) for (bb in ends) {
            val i = v.stops.indexOf(a.code)
            val j = v.stops.indexOf(bb.code)
            if (i < 0 || j <= i) continue
            val walk = (meters(from.first, from.second, a.lat, a.lon) + meters(to.first, to.second, bb.lat, bb.lon)) / 80
            for (t in trips) {
                val dep = t + v.offsets[i]
                if (dep < ref + walk / 2) continue
                js.add(J(v, a, bb, dep, t + v.offsets[j], walk))
                break
            }
        }
        val best = js.sortedWith(compareBy({ it.arr + it.walk / 2 }, { -it.dep })).distinctBy { it.v.id to it.dep }.take(q.optInt("limit", 5))
        val arr = JSONArray()
        best.forEachIndexed { k, j ->
            arr.put(JSONObject().put("departure", hm(j.dep)).put("arrival", hm(j.arr)).put("duration_minutes", j.arr - j.dep + j.walk)
                .put("transfers", 0).put("walk_minutes", j.walk).put("recommended", k == 0)
                .put("legs", JSONArray().put(JSONObject().put("type", "ride").put("line", j.v.line).put("agency", j.v.agency)
                    .put("headsign", j.v.headsign).put("variant_id", j.v.id)
                    .put("from", JSONObject().put("code", j.a.code).put("name", j.a.name))
                    .put("to", JSONObject().put("code", j.b.code).put("name", j.b.name))
                    .put("departure", hm(j.dep)).put("arrival", hm(j.arr)))))
        }
        val fromName = (q.opt("from") as? JSONObject)?.optString("name")?.takeIf { it.isNotEmpty() } ?: q.opt("from").toString()
        val toName = (q.opt("to") as? String)?.let { t -> resolve(t).firstOrNull()?.second?.optString("name") } ?: "היעד"
        return ok(q, JSONObject().put("from", JSONObject().put("name", fromName).put("lat", from.first).put("lon", from.second))
            .put("to", JSONObject().put("name", toName).put("lat", to.first).put("lon", to.second))
            .put("date", q.optString("date", "20261209")).put("journeys", arr))
    }

    private fun dialJson(s: Stop, line: String?): JSONObject {
        val number = "033090300,1" + s.code + "#" + (line ?: "*") + "#"
        return JSONObject().put("uri", "tel:" + number.replace("#", "%23")).put("number", number)
    }

    private fun dial(q: JSONObject): String {
        val s = stops[q.optString("code")] ?: throw NotFound("not_found", "stop " + q.optString("code"))
        val o = JSONObject().put("code", s.code).put("name", s.name)
        if (s.train) o.put("uri", JSONObject.NULL).put("number", JSONObject.NULL)
        else dialJson(s, if (q.has("line")) q.optString("line") else null).let { o.put("uri", it.get("uri")).put("number", it.get("number")) }
        return ok(q, o)
    }
}
