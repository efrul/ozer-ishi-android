package il.ozer.assistant.nlu

import il.ozer.assistant.nlu.Moovidos.str
import il.ozer.assistant.nlu.Moovidos.strings
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

/**
 * שכבת ההבנה: המודל נטען מהמשאבים, ההסתברויות זהות לאלה שחושבו באימון (ozer13/nlu, numpy),
 * וחילוץ המשבצות נותן בדיוק את התשובות של קבוצות הפיתוח (dev_natural_slots + dev_slots_v2).
 * קובצי הבדיקה נכתבים ב-ozer13/nlu/python/sync_app.py. קבוצת המבחן הנעולה לא כאן - היא נבדקת רק בפרויקט האימון, פעם אחת.
 */
class NluTest {
    private fun lines(name: String): List<JSONObject> {
        val input = NluTest::class.java.getResourceAsStream(name) ?: throw AssertionError("missing test resource $name")
        return input.bufferedReader(Charsets.UTF_8).readLines().filter { it.isNotBlank() }.map { JSONObject(it) }
    }

    @Test
    fun modelLoadsFromResources() {
        val m = Nlu.model
        assertEquals(22, m.labels.size)
        assertTrue(m.labels.containsAll(Nlu.TRANSIT))
        assertTrue(Nlu.executeAt in 0.3..0.9)
        assertTrue(Nlu.askAt < Nlu.executeAt)
    }

    /** אותן הסתברויות כמו באימון (המודל המכומת, חישוב ב-numpy): ההבדל המותר - שגיאת עיגול. */
    @Test
    fun parityWithTraining() {
        var worst = 0.0
        val rows = lines("parity_sample.jsonl")
        for (r in rows) {
            val want = r.getJSONArray("probs")
            val got = Nlu.classify(r.getString("text")).probs
            assertEquals(want.length(), got.size)
            for (i in got.indices) worst = maxOf(worst, abs(got[i] - want.getDouble(i)))
        }
        println("parity: ${rows.size} rows, max |dp| = $worst")
        assertTrue("max |dp| = $worst", worst < 1e-9)
    }

    /** כמו eval_slots.py: כל משבצת בתשובה נכונה (הערך הראשי או חלופה), ואין משבצות מיותרות. */
    @Test
    fun slotsMatchDevSets() {
        val ref = LocalDate.parse("2026-12-13")
        val bad = ArrayList<String>()
        val rows = lines("slots_dev.jsonl")
        for (r in rows) {
            val gold = r.getJSONObject("slots").let { o -> o.keys().asSequence().associateWith { norm(o.get(it).toString()) } }
            val got = Nlu.slots(r.getString("text"), r.getString("intent"), ref)
            for (k in gold.keys + got.values.keys) {
                val g = gold[k]
                val ok = g != null && got.candidates(k).any { norm(it) == g }
                if (!ok) bad.add("${r.getString("text")} [${r.getString("intent")}] $k: want=$g got=${got[k]}")
            }
        }
        println("slots: ${rows.size} rows, ${bad.size} mismatches")
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun classifiesTypicalRequests() {
        val cases = mapOf(
            "מתי מגיע קו 71 לתחנה ברחוב יפו" to "GET_DEPARTURES",
            "איך מגיעים באוטובוס לתחנה המרכזית" to "FIND_ROUTE",
            "אילו תחנות יש לידי" to "NEARBY_STOPS",
            "תעיר אותי מחר בשש וחצי" to "SET_ALARM",
            "תזכיר לי בעוד עשר דקות לכבות את הגז" to "SET_REMINDER",
            "תתקשר לאמא" to "MAKE_CALL",
            "תדליק את הפנס" to "FLASHLIGHT",
        )
        for ((text, intent) in cases) assertEquals(text, intent, Nlu.classify(text).intent)
    }

    /** מהירות: סיווג אחד לוקח עשיריות מילישנייה במחשב; כאן רק לוודא שאין משהו חריג (גבול נדיב ל-CI). */
    @Test
    fun fastEnough() {
        val l0 = System.nanoTime()
        Nlu::class.java.getResourceAsStream(Nlu.MODEL_RESOURCE)!!.use { IntentModel.load(it) }
        println("load: %.1f ms".format(java.util.Locale.ROOT, (System.nanoTime() - l0) / 1e6))
        val texts = lines("slots_dev.jsonl").map { it.getString("text") }
        repeat(2) { texts.forEach { Nlu.classify(it) } } // חימום
        val t0 = System.nanoTime()
        texts.forEach { Nlu.classify(it) }
        val ms = (System.nanoTime() - t0) / 1e6 / texts.size
        println("classify: %.3f ms per request".format(java.util.Locale.ROOT, ms))
        assertTrue("$ms ms", ms < 20)
    }

    // ------------------------------------------------------------ מובידוס: שאילתות, קישורים, תשובות

    @Test
    fun moovidosLinksAreEncoded() {
        assertEquals("moovidos://stop/2186", Moovidos.linkStop("2186"))
        assertEquals("moovidos://search?q=71%20%D7%9C%D7%92%D7%99%D7%9C%D7%94", Moovidos.linkSearch("71 לגילה"))
        assertEquals("moovidos://line_stops?variant_id=2258&stop=2186", Moovidos.linkLineStops(2258, "2186"))
        assertEquals("moovidos://route?to=stop%3A2186&time=08%3A30&arrive_by=1",
            Moovidos.linkRoute(null, Moovidos.Place.Stop("2186"), "08:30", null, true))
    }

    @Test
    fun moovidosAnswers() {
        val ok = Moovidos.parse("""{"ok":true,"type":"stop","data":{"code":"2186"}}""")
        assertTrue(ok.ok)
        assertEquals("2186", ok.data!!.getString("code"))
        val denied = Moovidos.parse("""{"ok":false,"error":"denied","message":null}""")
        assertEquals("denied", denied.error)
        assertNull(denied.message)
        assertEquals("no_answer", Moovidos.parse(null).error)
        assertEquals("internal", Moovidos.parse("not json").error)
    }

    /** ערך null של JSON - null (ולא המחרוזת "null", כמו ב-optString של אנדרואיד). */
    @Test
    fun jsonNullIsNull() {
        val o = JSONObject("""{"number":null,"name":"","code":"2186"}""")
        assertNull(o.str("number"))
        assertNull(o.str("name"))
        assertNull(o.str("missing"))
        assertEquals("2186", o.str("code"))
        assertEquals(listOf("71", "74"), JSONArray("""["71",null,"74"]""").strings())
    }

    private fun norm(v: String): String = v.trim().replace(Regex("[?!.,:;]+$"), "").replace(Regex("\\s+"), " ")
}
