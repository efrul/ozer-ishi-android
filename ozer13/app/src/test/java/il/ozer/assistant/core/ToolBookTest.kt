package il.ozer.assistant.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Calendar

/**
 * קובץ הכלים (ozer-tools.json): המובנה תקין ומכסה את מה שהיה בקוד, קובץ שיובא מחליף אותו רק כשהוא תקין ולא ישן,
 * וקובץ לא תקין נדחה עם הסבר. הניסוחים עצמם נבדקים מול קובץ הדוגמאות ב-LlmCallsTest.
 */
class ToolBookTest {
    private val env = FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0)

    @After
    fun builtinAgain() = ToolBook.load(FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0))

    private fun call(name: String, vararg kv: Pair<String, String>) = LlmCalls.Call(name, linkedMapOf(*kv))

    private fun book(version: Int, tools: String, extra: String = "") =
        """{"ozer_tools": 1, "name": "בדיקה", "version": $version, $extra "tools": [$tools]}"""

    private fun rejected(json: String, part: String) {
        try {
            ToolBook.parse(json)
            fail("היה צריך להידחות: $json")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message + " לא מכיל: " + part, e.message!!.contains(part))
        }
    }

    @Test
    fun builtinIsValidAndComplete() {
        val b = ToolBook.builtin
        assertEquals(1, b.version)
        assertEquals(57, b.tools.size)
        assertTrue(b.tools.containsKey("none"))
        // כל שאלות התחבורה מחוברות, וכל כלי עושה משהו
        assertEquals(ToolBook.TRANSIT, b.tools.values.mapNotNull { it.transit }.toSet())
        assertEquals(listOf("contact", "phone", "message"), b.funcs["sms"])
        // מה שמשנה משהו במכשיר רק מוצע
        for (c in listOf("flashlight", "volume", "alarm", "timer", "reminder", "open_app", "navigate")) assertTrue(c, b.tools[c]!!.ask)
        for (c in listOf("time", "battery", "call", "sms", "departures")) assertFalse(c, b.tools[c]!!.ask)
    }

    @Test
    fun sureThresholds() {
        val b = ToolBook.builtin
        assertEquals(0.56, b.sureAt("MAKE_CALL"), 1e-9)
        assertEquals(0.9, b.sureAt("BATTERY_STATUS"), 1e-9)
        assertEquals(0.95, b.sureAt("SET_ALARM"), 1e-9)
        assertTrue(b.sureAt("FLASHLIGHT") > 1.0)   // אף פעם לא מבוצע לבד
        // קובץ לא יכול להוריד סף מתחת לסף הביצוע הכללי
        val low = ToolBook.parse(book(2, """{"call": "time", "say": "מה השעה"}""", """"sure": {"default": 0.5},"""))
        assertEquals(il.ozer.assistant.nlu.Nlu.executeAt, low.sureAt("SET_ALARM"), 1e-9)
    }

    @Test
    fun variantsAndOptionalParts() {
        val b = ToolBook.builtin
        assertEquals("נווט הביתה ברגל", b.say(call("navigate", "to" to "@HOME", "mode" to "walk")))
        assertEquals("נווט מחיפה לירושלים עם וייז", b.say(call("navigate", "to" to "ירושלים", "from" to "חיפה", "app" to "וייז")))
        assertNull(b.say(call("navigate", "from" to "חיפה")))
        assertEquals("תזכיר לי מחר ב-7:30 לקנות חלב", b.say(call("reminder", "task" to "לקנות חלב", "date" to "tomorrow", "time" to "7:30")))
        assertEquals("תזכיר לי לקנות חלב", b.say(call("reminder", "task" to "לקנות חלב")))
        assertEquals("טיימר ל-20 דקות", b.say(call("timer", "duration" to "20m")))
        assertNull(b.say(call("alarm", "date" to "tomorrow")))
        assertNull(b.say(call("sound_mode", "mode" to "משהו")))
        assertEquals("מתי מגיע קו 5 לתחנה הקרובה", b.say(call("departures", "line" to "5")))
        assertNull(b.say(call("אין_כזה")))
    }

    @Test
    fun importedFileReplacesBuiltinWhenValidAndNotOlder() {
        val json = book(3, """{"call": "time", "title": "שעה", "say": "כמה סוללה"}, {"call": "joke", "title": "בדיחה", "say": "עזרה"}""")
        ToolBook.install(env, ToolBook.parse(json))
        assertTrue(ToolBook.imported())
        assertEquals("כמה סוללה", LlmCalls.canonical(call("time")))
        assertEquals(emptyList<String>(), LlmCalls.FUNCS["joke"])
        assertNull(LlmCalls.FUNCS["battery"])
        // מוח חדש (הפעלה מחדש) קורא את הקובץ השמור
        ToolBook.load(FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0))
        assertFalse(ToolBook.imported())
        Brain(env)
        assertTrue(ToolBook.imported())
        assertEquals(3, ToolBook.current().version)
        ToolBook.reset(env)
        assertSame(ToolBook.builtin, ToolBook.current())
        Brain(env)
        assertFalse(ToolBook.imported())
    }

    @Test
    fun olderOrBrokenImportedFileIsIgnored() {
        env.write(ToolBook.FILE, book(1, """{"call": "time", "say": "מה השעה"}""").replace("\"version\": 1", "\"version\": 0"))
        ToolBook.load(env)
        assertFalse(ToolBook.imported())
        env.write(ToolBook.FILE, "{ לא json")
        ToolBook.load(env)
        assertFalse(ToolBook.imported())
        assertEquals("מה השעה", LlmCalls.canonical(call("time")))
    }

    @Test
    fun theModelRunsWhatTheImportedFileSays() {
        ToolBook.install(env, ToolBook.parse(book(2, """{"call": "power", "title": "סוללה", "say": "כמה סוללה"}, {"call": "light", "title": "פנס", "ask": true, "say": "הדלק פנס"}""")))
        val brain = Brain(env)
        env.llmOut["פלופ זיגזג קומקום"] = "power()"
        assertEquals("סוללה", brain.handle("פלופ זיגזג קומקום").title)
        env.llmOut["גרמבל שניצל"] = "light()"
        val r = brain.handle("גרמבל שניצל")
        assertEquals("התכוונת ל…?", r.title)
        assertNull(env.torchOn)
        // קריאה שהייתה במובנה ואין בקובץ שיובא - לא מוכרת
        env.llmOut["בלה בלו בלי"] = "battery()"
        assertTrue(brain.handle("בלה בלו בלי").error)
    }

    @Test
    fun diffForTheConfirmQuestion() {
        val old = ToolBook.parse(book(1, """{"call": "a", "title": "א", "say": "מה השעה"}, {"call": "b", "title": "ב", "say": "כמה סוללה"}"""))
        val new = ToolBook.parse(book(2, """{"call": "a", "title": "א", "say": "מה התאריך"}, {"call": "c", "title": "ג", "say": "עזרה"}"""))
        val (added, changed, removed) = new.diff(old)
        assertEquals(listOf("ג"), added)
        assertEquals(listOf("א"), changed)
        assertEquals(listOf("ב"), removed)
    }

    @Test
    fun looksLike() {
        assertTrue(ToolBook.looksLike(ToolBook.builtin.json))
        assertFalse(ToolBook.looksLike("""{"tools": [{"name": "כלי", "examples": ["דוגמה"]}]}"""))
        assertFalse(ToolBook.looksLike(null))
    }

    @Test
    fun badFilesAreRejectedWithAReason() {
        rejected("[]", "אובייקט")
        rejected("""{"tools": []}""", "ozer_tools")
        rejected("""{"ozer_tools": 2, "version": 1, "tools": []}""", "פורמט")
        rejected("""{"ozer_tools": 1, "tools": []}""", "version")
        rejected(book(1, ""), "אין כלים")
        rejected(book(1, """{"call": "Bad Name", "say": "x"}"""), "שם קריאה")
        rejected(book(1, """{"call": "a", "say": "x"}, {"call": "a", "say": "y"}"""), "פעמיים")
        rejected(book(1, """{"call": "a"}"""), "לא עושה כלום")
        rejected(book(1, """{"call": "a", "say": "שלום {who}"}"""), "אין פרט כזה")
        rejected(book(1, """{"call": "a", "params": ["who"], "say": "שלום {who:zzz}"}"""), "עיצוב")
        rejected(book(1, """{"call": "a", "params": ["who"], "say": "שלום [{who}"}"""), "חסר ]")
        rejected(book(1, """{"call": "a", "transit": "FLY_TO_MOON"}"""), "תחבורה")
        rejected(book(1, """{"call": "a", "web": "search", "say": "x"}"""), "query")
        rejected(book(1, """{"call": "a", "ask": "yes", "say": "x"}"""), "ask")
        rejected(book(1, """{"call": "a", "params": ["p"], "say": [{"if": {"q": "*"}, "say": "x"}]}"""), "תנאי")
        rejected(book(1, """{"call": "a", "say": "x"}""", """"sure": {"MAKE_CALL": 0.1},"""), "sure")
        rejected("x".repeat(ToolBook.MAX_CHARS + 1), "גדול")
    }
}
