package il.ozer.assistant.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** הגיבוי הסטטיסטי: ניסוחים שהכללים לא מכירים מגיעים לכלל הנכון, והניסוח הקנוני של כל כוונה מובן לכללים. */
class NluFallbackTest {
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
        env = FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0) // יום רביעי, 8:00
        env.contacts.add(Env.Contact("משה כהן", "050-1234567"))
        env.apps.add(Env.App("WhatsApp", "com.whatsapp"))
        brain = Brain(env)
    }

    private fun say(s: String): Reply {
        val r = brain.handle(s)
        println(s + " -> " + r + "  {" + r.speakText() + "}")
        assertNotNull(r)
        return r
    }

    private fun understood(r: Reply) = !(r.error && r.title == "לא הבנתי")

    /** כל ניסוח שהגיבוי מייצר - הכללים מבינים אותו. */
    @Test
    fun canonicalFormsAreUnderstood() {
        val forms = listOf(
            "תעיר אותי בעוד 15 דקות", "תעיר אותי ב-7:00", "תעיר אותי ב-6:30", "תעיר אותי מחר ב-7:00", "תעיר אותי ביום שלישי ב-7:00",
            "תעיר אותי ב-7:00 בבוקר", "תעיר אותי ב-2:00 בלילה", "תעיר אותי ב-12:00 בצהריים", "תעיר אותי ב-19:30",
            "תעיר אותי בעוד דקה", "תעיר אותי בעוד 90 דקות",
            "טיימר ל-5 דקות", "טיימר ל-45 שניות", "טיימר ל-90 דקות", "טיימר לדקה",
            "תזכיר לי בעוד 10 דקות לכבות את הגז", "תזכיר לי מחר ב-9:00 להתקשר לרופא", "תזכיר לי מחר לשלם חשבון",
            "תזכיר לי לקנות חלב",
            "תתקשר למשה", "תתקשר ל-0501234567", "שלח הודעה למשה אני מאחר",
            "מה השעה", "מה התאריך", "מה התאריך העברי", "כמה סוללה", "הדלק פנס", "כבה פנס",
            "הגבר את הקול", "הנמך את הקול", "השתק", "מצב רטט", "עוצמה מקסימלית", "עוצמה 30 אחוז",
            "הגדרות WiFi", "הגדרות בלוטות׳", "פתח את וואטסאפ", "פתח את המצלמה",
        )
        val bad = forms.filter { !understood(say(it)) }
        assertTrue("לא הובנו: $bad", bad.isEmpty())
    }

    @Test
    fun paraphrasesReachTheRules() {
        val r1 = say("שים לי תזכורת לעוד עשר דקות להוציא את הכביסה")
        assertTrue(r1.toString(), r1.title?.startsWith("אזכיר") == true)

        val r2 = say("אני צריך שתעיר אותי בעוד חצי שעה")
        assertNotNull(r2.toString(), r2.find(Action.ALARM))

        val r3 = say("תכין לי טיימר של רבע שעה")
        assertEquals(r3.toString(), "900|", r3.find(Action.TIMER)?.arg)

        val r4 = say("אפשר להנמיך קצת את הווליום")
        assertEquals(r4.toString(), 40, env.volume)

        val r5 = say("אני רוצה לדבר עם משה בטלפון")
        assertTrue(r5.toString(), r5.ask && r5.title.contains("משה כהן"))

        // מתחת לסף הביצוע (0.47 < 0.56) - רק הצעה, בכפתור
        val r6 = say("בא לי לדבר עם משה")
        assertTrue(r6.toString(), r6.actions.any { it.kind == Action.SAY && it.arg == "תתקשר למשה" })
    }

    /** שעה מפורשת נשארת מפורשת: "בשבע בבוקר" ב-8:00 - מחר ב-7:00, לא היום ב-19:00. */
    @Test
    fun explicitMorningStaysMorning() {
        val r = say("אני צריך שתעיר אותי בשבע בבוקר")
        assertEquals(r.toString(), "7|0|", r.find(Action.ALARM)?.arg)
        val r2 = say("שים לי תזכורת לשבע וחצי בערב להתקשר לאמא")
        assertTrue(r2.toString(), r2.title?.contains("19:30") == true)
    }

    @Test
    fun canonicalPhrasing() {
        val nlu = NluFallback(brain)
        fun slots(vararg kv: Pair<String, String>) = il.ozer.assistant.nlu.SlotResult().also { r -> kv.forEach { r[it.first] = it.second } }
        assertEquals("תעיר אותי ב-7:00 בבוקר", nlu.canonical("SET_ALARM", slots("time" to "7:00")))
        assertEquals("תעיר אותי ב-7:00", nlu.canonical("SET_ALARM", slots("time" to "7:00").also { it.meta["time_ambiguous"] = "true" }))
        assertEquals("תעיר אותי מחר ב-0:30 בלילה", nlu.canonical("SET_ALARM", slots("time" to "0:30", "date" to "tomorrow")))
        assertEquals("טיימר ל-90 דקות", nlu.canonical("SET_TIMER", slots("duration" to "5400")))
        assertEquals("טיימר לדקה", nlu.canonical("SET_TIMER", slots("duration" to "60")))
        assertEquals("תזכיר לי בעוד 10 דקות לצאת", nlu.canonical("SET_REMINDER", slots("in" to "600", "task" to "לצאת")))
    }

    @Test
    fun weatherAndWebSearchOfferTheBrowser() {
        val r = say("איך יהיה מזג האוויר מחר בתל אביב")
        assertTrue(r.toString(), r.actions.any { it.kind == Action.WEB })
    }

    @Test
    fun notUnderstoodSuggestsWhatTheClassifierGuessed() {
        val r = say("משהו עם השעון של הבוקר")
        assertFalse(r.toString(), understood(r))
    }
    /** מדיניות הביצוע: כוונה שמשנה משהו בטלפון רצה רק בביטחון גבוה מאוד; אחרת - הצעה בכפתור, ושום דבר לא מבוצע. */
    @Test
    fun lowConfidenceIsOfferedNotExecuted() {
        val nlu = NluFallback(brain)
        assertTrue(nlu.sureAt("FLASHLIGHT") > 1.0)                       // פנס - אף פעם לא מהמסווג לבד
        assertTrue(nlu.sureAt("SET_ALARM") >= 0.95)
        assertTrue(nlu.sureAt("GET_TIME_DATE") < nlu.sureAt("SET_ALARM")) // שאלה שרק קוראת - סף נמוך יותר
        assertEquals(il.ozer.assistant.nlu.Nlu.executeAt, nlu.sureAt("MAKE_CALL"), 1e-6) // הכלל שואל לפני החיוג
    }

    /** ההפך ממה שנאמר לא מוצע ולא מבוצע: "אל...", פועל של ביטול מול כוונה שיוצרת, מייל מול SMS. */
    @Test
    fun oppositeIsNeverGuessed() {
        val nlu = NluFallback(brain)
        assertTrue(nlu.opposite("אל תעיר אותי מחר", "SET_ALARM"))
        assertTrue(nlu.opposite("תבטל את השעון של מחר", "SET_ALARM"))
        assertTrue(nlu.opposite("תשלח מייל למשה", "SEND_SMS"))
        assertFalse(nlu.opposite("אל תיתן לי לשכוח את הפגישה", "SET_REMINDER"))
        assertFalse(nlu.opposite("תזכיר לי לבטל את המנוי", "SET_REMINDER"))  // "לבטל" בתוך התוכן - לא בתחילת הבקשה
        assertFalse(nlu.opposite("תעיר אותי בשבע", "SET_ALARM"))
        val r = say("אל תעיר אותי מחר בבוקר")
        assertEquals(null, r.find(Action.ALARM))
        // עוצמה של משהו שאינו קול, ודבר ששולחים והוא לא הודעה: המסווג בטוח, אבל זו לא הבקשה שהוא מכיר
        assertTrue(nlu.opposite("תנמיך את האש", "SET_VOLUME"))
        assertFalse(nlu.opposite("תנמיך את המוזיקה", "SET_VOLUME"))
        assertTrue(nlu.opposite("תשלח חבילה לאמא", "SEND_SMS"))
        assertTrue(nlu.opposite("שלח פקס למשרד", "SEND_SMS"))
        assertFalse(nlu.opposite("תשלח הודעה לאמא", "SEND_SMS"))
    }

    /** "תנמיך/תגביר" בלי כיוון ברור - לא מנחשים עוצמה. */
    @Test
    fun volumeWithoutDirectionIsNotGuessed() {
        val nlu = NluFallback(brain)
        assertEquals(null, nlu.canonical("SET_VOLUME", il.ozer.assistant.nlu.SlotResult()))
    }

    /** משפט חשבון עם מילה של שעון, ובקשה קבועה שהניסוח איבד את ה"כל": לא קובעים לבד, רק מציעים. */
    @Test
    fun clockIntentIsOnlyOfferedWhenTheSentenceIsShaky() {
        val nlu = NluFallback(brain)
        assertTrue(nlu.shaky("שלוש ועוד ארבע תעיר", "SET_ALARM"))
        assertTrue(nlu.shaky("5 כפול 6 טיימר", "SET_TIMER"))
        assertFalse(nlu.shaky("תעיר אותי בשלוש", "SET_ALARM"))
        assertFalse(nlu.shaky("שלוש ועוד ארבע", "GET_TIME_DATE"))
        assertTrue(nlu.shaky("כל יום חמישי תזכיר לי להשקות", "SET_REMINDER", "תזכיר לי ביום חמישי להשקות"))
        assertFalse(nlu.shaky("כל יום חמישי תזכיר לי להשקות", "SET_REMINDER", "תזכיר לי כל יום חמישי להשקות"))
        assertTrue(nlu.shaky("שעה לפני שבת תזכיר לי להשקות", "SET_REMINDER", "תזכיר לי להשקות"))
    }
}
