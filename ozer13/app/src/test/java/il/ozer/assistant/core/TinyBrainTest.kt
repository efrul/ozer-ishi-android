package il.ozer.assistant.core

import il.ozer.assistant.dicta.TinyTesting
import il.ozer.assistant.nlu.Nlu
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * המוח עם המודל הזעיר במקום המסווג הקטן (כמו באפליקציה, sys/TinyModel): כל מה שהכללים מבינים נשאר כמו שהיה, ניסוחים
 * חופשיים מגיעים לכלל הנכון, ובקשה שאין לה כישור לא מבצעת כלום. שאר בדיקות המוח רצות עם המסווג הקטן (כשהמודל כבוי).
 */
class TinyBrainTest {
    private lateinit var env: FakeEnv
    private lateinit var brain: Brain

    companion object {
        @BeforeClass
        @JvmStatic
        fun tiny() {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"))
            TinyTesting.install()
        }

        @AfterClass
        @JvmStatic
        fun smallClassifierAgain() = TinyTesting.reset()
    }

    @Before
    fun setUp() {
        env = FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0) // יום רביעי, 8:00
        env.contacts.add(Env.Contact("משה כהן", "050-1234567"))
        env.apps.add(Env.App("WhatsApp", "com.whatsapp"))
        brain = Brain(env)
    }

    private fun say(s: String): Reply {
        val r = brain.handle(s)
        println(s + " -> " + r + "  [" + brain.via + "]")
        assertNotNull(r)
        return r
    }

    private fun understood(r: Reply) = !(r.error && r.title == "לא הבנתי")

    @Test
    fun theModelIsTheOneAnswering() {
        assertEquals("tiny", Nlu.classify("מה השעה").source)
    }

    /** כל דוגמה של כל כישור מגיעה לכישור שלה גם עם המודל הזעיר - ובדיוק לאותה תשובה כמו עם המסווג הקטן. */
    @Test
    fun everyExampleAnswersTheSame() {
        val bad = ArrayList<String>()
        var n = 0
        for (k in Examples.ALL) {
            for (e in k.examples) {
                n++
                val tiny = ExamplesTest.ask(e)
                Nlu.scorer = null
                val lr = try { ExamplesTest.ask(e) } finally { TinyTesting.install() }
                if (!ExamplesTest.reaches(tiny, k)) bad.add("${k.id}: $e -> ${tiny.icon} / ${tiny.title}")
                else if (tiny.title != lr.title || tiny.icon != lr.icon) bad.add("${k.id}: $e -> ${tiny.title} במקום ${lr.title}")
            }
        }
        assertTrue("מעט מדי דוגמאות: $n", n > 100)
        assertTrue("דוגמאות שהשתנו עם המודל הזעיר:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** ניסוחים חופשיים שהכללים לא מכירים: המודל מזהה את הכוונה, והכלל מבצע. */
    @Test
    fun paraphrasesReachTheRules() {
        val r1 = say("שים לי תזכורת לעוד עשר דקות להוציא את הכביסה")
        assertTrue(r1.toString(), r1.title?.startsWith("אזכיר") == true)
        val r2 = say("אני צריך שתעיר אותי בעוד חצי שעה")
        assertNotNull(r2.toString(), r2.find(Action.ALARM))
        val r3 = say("תכין לי טיימר של רבע שעה")
        assertEquals(r3.toString(), "900|", r3.find(Action.TIMER)?.arg)
        val r5 = say("אני רוצה לדבר עם משה בטלפון")
        assertTrue(r5.toString(), r5.ask && r5.title.contains("משה כהן"))
    }

    /** בקשות שאין לעוזר כישור בשבילן: לא שעון, לא טיימר, לא פנס, לא שיחה, לא הודעה ולא תזכורת - שום דבר לא קורה בטלפון. */
    @Test
    fun requestsWithoutASkillDoNothing() {
        val none = listOf(
            "תזמין לי פיצה משפחתית עם זיתים", "תזמין לי מונית לשדה התעופה", "תתרגם לי את המילה שולחן לצרפתית",
            "תספר לי בדיחה על חתולים", "מה המתכון לעוגת שוקולד", "תדליק את האור בסלון", "כמה עולה מניה של חברת החשמל",
            "תשלח מייל למנהל שאני מאחר", "תבטל לי את המנוי לחדר הכושר", "מי ניצח אתמול במשחק",
        )
        for (s in none) {
            val r = say(s)
            for (kind in listOf(Action.ALARM, Action.TIMER, Action.CALL)) assertNull("$s: $r", r.find(kind))
        }
        assertNull(env.torchOn)
        assertEquals(50, env.volume)
        assertTrue(env.sent.toString(), env.sent.isEmpty())
        assertTrue(env.scheduled.toString(), env.scheduled.isEmpty())
    }

    /** מודל שנכשל באמצע: המוח ממשיך עם המסווג הקטן, בלי שגיאה. */
    @Test
    fun brokenModelFallsBackToTheSmallClassifier() {
        Nlu.scorer = object : Nlu.Scorer {
            override val name = "broken"
            override fun probs(text: String): DoubleArray = throw IllegalStateException("no model")
        }
        try {
            val r = say("אני צריך שתעיר אותי בעוד חצי שעה")
            assertNotNull(r.toString(), r.find(Action.ALARM))
            assertTrue(understood(say("מה השעה")))
        } finally {
            TinyTesting.install()
        }
    }

    /** הבקשה במוח חדש עם מובידוס (FakeMoovidos): השאילתות שנשלחו. */
    private fun transitQueries(s: String): List<String> {
        val e = FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0)
        e.moovidos = FakeMoovidos { e.now() }
        e.location = TransitTest.NEAR_SILVER.clone().also { it[3] = e.now().timeInMillis.toDouble() }
        Brain(e).handle(s)
        return e.moovidosQueries.toList()
    }

    /**
     * החלוקה בתחבורה (Nlu.transitSplit): המודל הזעיר מחליט אם זו שאלת תחבורה, והמסווג הקטן בוחר איזו. לכן שאלת
     * תחבורה שנענית בשני המצבים נשלחת למובידוס בדיוק באותה שאילתה כמו היום.
     */
    @Test
    fun transitQuestionsAskMoovidosTheSameAsToday() {
        val questions = listOf(
            "מתי מגיע 71 לסילבר", "מתי האוטובוס הבא בתחנה 2186", "מתי מגיע 74",
            "מתי האוטובוס האחרון של קו 71 לכיוון רמות", "איפה האוטובוס של 71 בזמן אמת בתחנה 2186",
            "איך מגיעים באוטובוס לגבעת התחמושת", "איך מגיעים בתחבורה ציבורית לחיפה", "אילו תחנות אוטובוס יש לידי",
            "מה התחנה הקרובה", "תחפש את התחנה גבעת התחמושת", "לאן נוסע קו 74", "האם קו 18 עובר בקניון מלחה",
            "מתי האוטובוס האחרון של קו 71", "מתי האוטובוס הראשון של 18 לכיוון קניון מלחה",
            "תחייג למוקד הקווים של תחנה 2186", "מסלול באוטובוס לספריית מוריה", "מתי האוטובוס הבא",
        )
        var both = 0
        for (q in questions) {
            val tiny = transitQueries(q)
            TinyTesting.reset()
            val lr = try { transitQueries(q) } finally { TinyTesting.install() }
            println(q + " -> lr=" + lr + " tiny=" + tiny)
            if (lr.isNotEmpty() && tiny.isNotEmpty()) {
                both++
                assertEquals(q, lr, tiny)
            }
        }
        assertTrue("answered in both: $both of ${questions.size}", both >= questions.size - 3)
    }
}
