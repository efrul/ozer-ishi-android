package il.ozer.assistant.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * מודל ההבנה מגיע רק אחרי הכללים והמסווג, ומה שהוא כותב רץ דרך הכללים. הפלט כאן קבוע (FakeEnv.llmOut),
 * כך שנבדק החיבור, לא המודל עצמו.
 */
class LlmFallbackTest {
    private lateinit var env: FakeEnv
    private lateinit var brain: Brain

    companion object {
        @BeforeClass
        @JvmStatic
        fun israel() {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"))
        }

        /** משפט שאף כלל לא מכיר, והמסווג לא בטוח בו. */
        const val ODD = "פלופ זיגזג קומקום"
    }

    @Before
    fun setUp() {
        env = FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0)
        env.contacts.add(Env.Contact("משה כהן", "050-1234567"))
        brain = Brain(env)
    }

    private fun say(s: String): Reply {
        val r = brain.handle(s)
        println(s + " -> " + r + "  {" + r.speakText() + "}")
        return r
    }

    private fun notUnderstood(r: Reply) = r.error && r.title == "לא הבנתי"

    @Test
    fun withoutModelNothingChanges() {
        assertTrue(notUnderstood(say(ODD)))
        assertEquals(listOf(ODD), env.llmAsked)
    }

    @Test
    fun rulesFirst() {
        env.llmOut["מה השעה"] = "flashlight(state=\"on\")"
        assertFalse(notUnderstood(say("מה השעה")))
        assertTrue(env.llmAsked.isEmpty())
        assertEquals(null, env.torchOn)
    }

    @Test
    fun answerRunsThroughRules() {
        env.llmOut[ODD] = "battery()"
        val r = say(ODD)
        assertFalse(notUnderstood(r))
        assertEquals("סוללה", r.title)
    }

    /** מה שמשנה משהו במכשיר - רק הצעה; לחיצה עליה מבצעת ונלמדת, ובפעם הבאה אותו משפט מבוצע ישר. */
    @Test
    fun deviceChangeIsOnlyOffered() {
        env.llmOut[ODD] = "flashlight(state=\"on\")"
        val r = say(ODD)
        assertEquals(null, env.torchOn)
        val chip = r.actions.first { it.kind == Action.SAY }
        assertEquals("הדלק פנס", chip.arg)
        say(chip.arg)
        assertEquals(true, env.torchOn)
        env.torchOn = false
        env.llmOut.clear()
        say(ODD)
        assertEquals(true, env.torchOn)
    }

    @Test
    fun severalCallsInOrder() {
        env.llmOut[ODD] = "battery()\nbattery()\ntime()"
        val r = say(ODD)
        assertFalse(notUnderstood(r))
        assertTrue(r.toString(), r.speakText().contains("8:00"))
    }

    @Test
    fun severalWithDeviceChangeAreOffered() {
        env.llmOut[ODD] = "flashlight(state=\"on\")\ntimer(duration=\"5m\")"
        val r = say(ODD)
        assertEquals(null, env.torchOn)
        assertEquals(listOf("הדלק פנס", "טיימר ל-5 דקות"), r.actions.filter { it.kind == Action.SAY }.map { it.arg })
    }

    @Test
    fun noneAndGarbageAreIgnored() {
        env.llmOut[ODD] = "none()"
        assertTrue(notUnderstood(say(ODD)))
        env.llmOut[ODD] = "תדליק את הפנס"
        assertTrue(notUnderstood(say(ODD)))
        env.llmOut[ODD] = "fly(to=\"ירח\")"
        assertTrue(notUnderstood(say(ODD)))
        assertEquals(null, env.torchOn)
    }

    @Test
    fun sendingStillAsks() {
        env.llmOut[ODD] = "sms(contact=\"משה\", message=\"אני מאחר\")"
        val r = say(ODD)
        assertTrue(r.toString(), r.ask)
        assertTrue(env.sent.isEmpty())
    }

    @Test
    fun weatherOffersSearch() {
        env.llmOut[ODD] = "weather(place=\"ירושלים\", when=\"tomorrow\")"
        val r = say(ODD)
        assertFalse(notUnderstood(r))
        assertTrue(r.toString(), r.actions.any { it.kind == Action.WEB })
    }
}
