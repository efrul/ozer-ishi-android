package il.ozer.assistant.core

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [LlmCalls] זהה ל-tools.py של פרויקט האימון: llm_canonical.json נכתב משם (gen_fixture.py) - לכל קריאה מנתוני
 * האימון הניסוח הקנוני שלה, ולכמה פלטים שלמים - הקריאות אחרי normalize.
 */
class LlmCallsTest {
    private val rows: JSONArray by lazy {
        val s = LlmCallsTest::class.java.getResourceAsStream("llm_canonical.json")!!.bufferedReader(Charsets.UTF_8).readText()
        JSONArray(s)
    }

    @Test
    fun canonicalMatchesTraining() {
        val bad = ArrayList<String>()
        var n = 0
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i)
            if (!o.has("call")) continue
            n++
            val c = LlmCalls.parse(o.getString("call"))
            if (c == null) { bad.add("לא פוענח: " + o.getString("call")); continue }
            val want = if (o.isNull("canon")) null else o.getString("canon")
            val got = LlmCalls.canonical(c)
            if (want != got) bad.add("${o.getString("call")}: צפוי '$want' התקבל '$got'")
        }
        assertEquals("נבדקו $n:\n" + bad.joinToString("\n"), 0, bad.size)
    }

    @Test
    fun normalizeMatchesTraining() {
        for (i in 0 until rows.length()) {
            val o = rows.getJSONObject(i)
            if (!o.has("out")) continue
            val got = LlmCalls.normalize(LlmCalls.parseAll(o.getString("out")) ?: emptyList())
            val exp = o.getJSONArray("calls")
            val want = (0 until exp.length()).map { LlmCalls.parse(exp.getString(it))!! }
            assertEquals(o.getString("out"), want, got)
        }
    }

    @Test
    fun badLinesAreRejected() {
        assertNull(LlmCalls.parseAll("alarm(time=\"7:00\")\nבלה בלה"))
        assertNull(LlmCalls.parse("alarm(hour=\"7\")"))
        assertNull(LlmCalls.parse("fly(to=\"ירח\")"))
        assertNotNull(LlmCalls.parse("none()"))
    }

    @Test
    fun transitSlots() {
        val s = LlmCalls.slots(LlmCalls.parse("route(to=\"@HOME\", time=\"8:30\", arrive_by=\"yes\")")!!)
        assertEquals("@HOME", s.values["to"])
        assertEquals("08:30", s.values["time"])
        assertEquals("true", s.values["arrive_by"])
        assertEquals("true", s.meta["time_ambiguous"])
        val k = LlmCalls.slots(LlmCalls.parse("departures(line=\"1\", stop=\"@HERE\", time=\"19:05\")")!!)
        assertEquals("19:05", k.values["time"])
        assertNull(k.meta["time_ambiguous"])
    }
}
