package il.ozer.assistant.core

import il.ozer.assistant.dicta.TinyTesting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * ההגדרה "ישר מודל" (model_first): מודל ההבנה מנסה לפני הכללים המובנים, ומה שהוא הבין רץ דרך הכללים. הפלט של
 * Gemma קבוע כאן (FakeEnv.llmOut), כך שנבדק הסדר ולא המודל. ברירת המחדל - קודם כללים - נבדקת ב-LlmFallbackTest.
 */
class ModelFirstTest {
    private lateinit var env: FakeEnv
    private lateinit var brain: Brain

    companion object {
        @BeforeClass
        @JvmStatic
        fun israel() {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"))
        }
    }

    @Before
    fun setUp() {
        env = FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0)
        env.contacts.add(Env.Contact("משה כהן", "050-1234567"))
        env.prefs[Brain.MODEL_FIRST] = "1"
        brain = Brain(env)
    }

    private fun say(s: String): Reply {
        val r = brain.handle(s)
        println(s + " -> " + r + "  [" + brain.via + "]")
        return r
    }

    @Test
    fun theModelAnswersBeforeTheRules() {
        env.llmOut["מה השעה"] = "battery()"
        assertEquals("סוללה", say("מה השעה").title)
        assertEquals("first:llm", brain.via)
        assertEquals(listOf("מה השעה"), env.llmAsked)
    }

    @Test
    fun rulesFirstByDefault() {
        env.prefs.remove(Brain.MODEL_FIRST)
        env.llmOut["מה השעה"] = "battery()"
        assertFalse(say("מה השעה").title == "סוללה")
        assertTrue(env.llmAsked.isEmpty())
    }

    /** המודל לא הבין (none, פלט לא תקין, אין מודל) - הכללים עונים כרגיל, והמודל לא נשאל פעמיים. */
    @Test
    fun whenTheModelDoesNotUnderstandTheRulesAnswer() {
        env.llmOut["כמה סוללה"] = "none()"
        assertEquals("סוללה", say("כמה סוללה").title)
        assertEquals("סוללה", say("מה מצב הסוללה").title)
        env.llmOut["פלופ זיגזג קומקום"] = "none()"
        assertTrue(say("פלופ זיגזג קומקום").error)
        assertEquals(1, env.llmAsked.count { it == "פלופ זיגזג קומקום" })
    }

    /** גם לפני הכללים: מה שמשנה משהו במכשיר רק מוצע בכפתור, ושיחה עוברת באישור של הכללים. */
    @Test
    fun safetyStays() {
        env.llmOut["תאיר לי"] = "flashlight(state=\"on\")"
        assertEquals("התכוונת ל…?", say("תאיר לי").title)
        assertNull(env.torchOn)
        env.llmOut["דבר עם משה"] = "call(contact=\"משה כהן\")"
        val r = say("דבר עם משה")
        assertTrue(r.ask || r.actions.any { it.kind == Action.CONFIRM })
        assertTrue(env.sent.isEmpty())
    }

    /** מצב חירום, הפקודות של המשתמש ותשובה לשאלה שהעוזר שאל - לפני המודל. */
    @Test
    fun whatStaysBeforeTheModel() {
        env.llmOut["חירום"] = "battery()"
        assertFalse(say("חירום").title == "סוללה")
        env.llmOut["כן"] = "battery()"
        env.llmOut["תתקשר למשה כהן"] = "none()"
        say("תתקשר למשה כהן")
        assertFalse(say("כן").title == "סוללה")
        assertFalse(env.llmAsked.contains("חירום"))
        assertFalse(env.llmAsked.contains("כן"))
    }

    /** "אל ת…" לא מגיע למודל לפני הכללים, ובקשה כפולה מתפצלת קודם - כל חלק נשאל בנפרד. */
    @Test
    fun dontAndCompound() {
        env.llmOut["אל תדליק פנס"] = "flashlight(state=\"on\")"
        say("אל תדליק פנס")
        assertNull(env.torchOn)
        assertFalse(env.llmAsked.contains("אל תדליק פנס"))
        env.llmAsked.clear()
        env.llmOut["מה השעה"] = "none()"
        env.llmOut["כמה סוללה"] = "none()"
        val r = say("מה השעה וכמה סוללה")
        assertFalse(r.error)
        assertFalse(env.llmAsked.contains("מה השעה וכמה סוללה"))
        assertEquals(listOf("מה השעה", "כמה סוללה"), env.llmAsked)
    }

    /** דיקטה לפני הכללים: כוונה שהוא בטוח בה רצה דרך הכללים; חיפוש באינטרנט לא מוצע לפני שהכללים ניסו. */
    @Test
    fun dictaFirst() {
        TinyTesting.install()
        try {
            val r = say("מה השעה עכשיו בבקשה")
            assertFalse(r.error)
            val odd = say("פלופ זיגזג קומקום")
            assertFalse(odd.title == "חיפוש באינטרנט" && brain.via.startsWith("first:"))
        } finally {
            TinyTesting.reset()
        }
    }
}
