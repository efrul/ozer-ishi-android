package il.ozer.assistant.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** תחבורה ציבורית מול מובידוס מזויפת: ניתוב, שאילתות, תשובות, הקשר, ושלא "גונבים" בקשות של כללים אחרים. */
class TransitTest {
    private lateinit var env: FakeEnv
    private lateinit var brain: Brain

    companion object {
        @BeforeClass
        @JvmStatic
        fun israel() {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"))
        }

        /** ליד סילבר/הרב הרצוג (2186/2187). */
        val NEAR_SILVER = doubleArrayOf(31.7478, 35.2049, 15.0, 0.0)
    }

    @Before
    fun setUp() {
        env = FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0) // יום רביעי, 8:00
        env.moovidos = FakeMoovidos { env.now() }
        env.location = NEAR_SILVER.clone().also { it[3] = env.now().timeInMillis.toDouble() }
        env.contacts.add(Env.Contact("משה כהן", "050-1234567"))
        brain = Brain(env)
    }

    private fun say(s: String): Reply {
        val before = env.moovidosQueries.size
        val r = brain.handle(s)
        println(s + " -> " + r + "  {" + r.speakText() + "}  queries=" + env.moovidosQueries.drop(before))
        assertNotNull(r)
        return r
    }

    private fun queried(type: String): Boolean = env.moovidosQueries.any { it.contains("\"type\":\"$type\"") }

    private fun has(r: Reply, kind: String): Boolean = r.actions.any { it.kind == kind } || r.choices.any { it.kind == kind }

    // ------------------------------------------------------------ זמני יציאה

    @Test
    fun departuresByLineAndStopName() {
        val r = say("מתי מגיע 71 לסילבר")
        assertFalse(r.toString(), r.error)
        assertTrue(r.title, r.title.contains("קו 71"))
        assertTrue(r.speakText(), r.speakText().contains("בעוד"))
        assertTrue(queried("search") && queried("stop"))
        assertTrue(r.actions.any { it.kind == Action.VIEW && it.arg.startsWith("moovidos://stop/") })
    }

    @Test
    fun departuresByStopCode() {
        val r = say("מתי האוטובוס הבא בתחנה 2186")
        assertFalse(r.toString(), r.error)
        assertTrue(r.text, r.text.contains("71") && r.text.contains("74"))
        assertFalse(queried("search")) // קוד - בלי חיפוש
    }

    @Test
    fun departuresHereUsesNearestStopWithTheLine() {
        val r = say("מתי מגיע 74")
        assertFalse(r.toString(), r.error)
        assertTrue(queried("nearby"))
        assertTrue(r.speakText(), r.speakText().contains("הקרובה"))
    }

    @Test
    fun followUpUsesTheLastStop() {
        say("מתי האוטובוס הבא בתחנה 2186")
        env.advance(1)
        val r = say("ומה עם קו 18?")
        assertTrue(r.toString(), r.error && r.text.contains("קו 18 לא עובר"))
        val r2 = say("ומתי מגיע 74?")
        assertFalse(r2.toString(), r2.error)
        assertTrue(r2.title.contains("סילבר"))
    }

    @Test
    fun followUpChangesStopDayOrDirection() {
        say("מתי מגיע 71 לסילבר")
        val r = say("ובתחנה 3519?")
        assertFalse(r.toString(), r.error)
        assertTrue(r.title, r.title.startsWith("קו 71"))
        assertTrue(env.moovidosQueries.last().contains("\"code\":\"3519\""))

        say("מתי האוטובוס האחרון של קו 71 לכיוון רמות")
        val r2 = say("ומחר?")
        assertTrue(r2.toString(), r2.title.contains("רמות") && r2.text.contains("מחר"))
        val r3 = say("ולכיוון גילה?")
        assertTrue(r3.toString(), r3.title.contains("גילה"))
    }

    @Test
    fun followUpDoesNotCatchOtherRequests() {
        say("מתי האוטובוס הבא בתחנה 2186")
        val before = env.moovidosQueries.size
        val r = say("ומה השעה?")
        assertEquals(r.toString(), "8:00", r.hero)
        val r2 = say("ומה עם הקניות")
        assertEquals(r2.toString(), before, env.moovidosQueries.size)
    }

    @Test
    fun followUpExpires() {
        say("מתי האוטובוס הבא בתחנה 2186")
        env.advance(11)
        val before = env.moovidosQueries.size
        say("ומחר?")
        assertEquals(before, env.moovidosQueries.size)
    }

    @Test
    fun realtimeExplainsPlannedTimesAndOffersDial() {
        val r = say("איפה האוטובוס של 71 בזמן אמת בתחנה 2186")
        assertTrue(r.text, r.text.contains("אין זמן אמת"))
        assertTrue(r.actions.any { it.kind == Action.SAY && it.arg.contains("חייג") })
    }

    @Test
    fun screenOpensMoovidos() {
        val r = say("תפתח במובידוס את תחנה 2186")
        val v = r.find(Action.VIEW)
        assertNotNull(r.toString(), v)
        assertEquals("moovidos://stop/2186", v.arg)
        assertTrue(v.auto())
    }

    // ------------------------------------------------------------ מסלול

    @Test
    fun routeByBusFromHere() {
        val r = say("איך מגיעים באוטובוס לגבעת התחמושת")
        assertFalse(r.toString(), r.error)
        assertTrue(queried("route"))
        assertTrue(r.text, r.text.contains("קו 71"))
        assertNotNull(r.hero)
        assertTrue(r.actions.any { it.kind == Action.VIEW && it.arg.startsWith("moovidos://route?") })
    }

    @Test
    fun routeWithoutTransitWordsStaysNavigation() {
        env.navApps.add(Env.App("Waze", "com.waze"))
        val r = say("איך מגיעים לחיפה")
        assertFalse(queried("route"))
        assertNotNull(r.find(Action.NAVIGATE))
    }

    @Test
    fun navigateByBusOpensTheRouteInMoovidos() {
        val r = say("נווט באוטובוס לגבעת התחמושת")
        val v = r.find(Action.VIEW)
        assertNotNull(r.toString(), v)
        assertTrue(v.arg, v.arg.startsWith("moovidos://route?to=") && v.auto())
        assertFalse(queried("route"))
    }

    @Test
    fun navigationAppByName() {
        env.navApps.add(Env.App("מובידוס", "ari.moovidos.com"))
        env.navApps.add(Env.App("Waze", "com.waze"))
        val r = say("נווט לחיפה במובידוס")
        val nav = r.find(Action.NAVIGATE)
        val view = r.find(Action.VIEW)
        assertTrue(r.toString(), nav?.arg?.contains("ari.moovidos.com") == true || view?.arg?.startsWith("moovidos://route") == true)
        val r2 = say("איך מגיעים בתחבורה ציבורית לחיפה")
        assertTrue(r2.toString(), queried("route"))
    }

    @Test
    fun routeUnknownDestination() {
        val r = say("איך מגיעים באוטובוס לכפר שלא קיים בכלל")
        assertTrue(r.toString(), r.error)
        assertTrue(r.actions.any { it.kind == Action.VIEW && it.arg.startsWith("moovidos://search") })
    }

    // ------------------------------------------------------------ תחנות, קווים, לוחות זמנים

    @Test
    fun nearbyStops() {
        val r = say("אילו תחנות אוטובוס יש לידי")
        assertFalse(r.toString(), r.error)
        assertTrue(queried("nearby"))
        assertTrue(r.text, r.text.contains("סילבר"))
    }

    /** הכרטיסים מקבלים שורות מסודרות (קו, כיוון, תחנות, שעות) - והטקסט המלא נשאר להעתקה ולמאקרו. */
    @Test
    fun cardsShowOrganizedRows() {
        val dep = say("מתי האוטובוס הבא בתחנה 2186")
        assertTrue(dep.rows.toString(), dep.rows.isNotEmpty() && dep.rows.all { it.kind == Row.DEPARTURE && it.time != null })
        assertEquals("71", dep.rows[0].badge)
        assertEquals("לכיוון גילה", dep.rows[0].title)
        assertEquals("בעוד 10 דק׳", dep.rows[0].time2)
        assertTrue(dep.text, dep.text.contains("71 לכיוון גילה"))

        val route = say("נסיעה באוטובוס בין נחום מרגולין 12 לספריית מוריה")
        assertFalse(route.toString(), route.error)
        val ride = route.rows.first()
        assertEquals(Row.RIDE, ride.kind)
        assertEquals("71", ride.badge)
        assertTrue(ride.sub, ride.sub.contains("עלייה: ") && ride.sub.contains("ירידה: "))
        val end = route.rows.last()
        assertEquals(Row.END, end.kind)
        assertEquals("ספריית מוריה", end.title)
        assertEquals(route.hero.substringAfter("– "), end.time)
        assertTrue(route.foot, route.foot.contains("בלי החלפות") && route.foot.contains("עוד יציאות"))
        assertTrue(route.rows.all { it.timeline() })

        val near = say("מה התחנה הקרובה")
        assertTrue(near.rows.toString(), near.rows.size >= 2 && near.rows.all { it.kind == Row.STOP && it.time != null })
        assertTrue(near.rows[0].tags.toString(), near.rows[0].tags.contains("71"))

        val line = say("לאן נוסע קו 74")
        assertEquals(1, line.rows.size)
        assertEquals("74", line.rows[0].badge)
        assertTrue(line.rows[0].title, line.rows[0].title.contains("↔"))
    }

    @Test
    fun nearbyNeedsLocationPermission() {
        env.denied.add(Env.LOCATION)
        val r = say("אילו תחנות אוטובוס יש לידי")
        assertNotNull(r.find(Action.PERMIT))
    }

    @Test
    fun nearbyWaitsForAFreshLocation() {
        env.location = null
        val r = say("מה התחנה הקרובה")
        assertNotNull(r.toString(), r.find(Action.LOCATE))
        val r2 = brain.located(NEAR_SILVER)
        println("located -> $r2")
        assertFalse(r2.toString(), r2.error)
        assertTrue(r2.text.contains("סילבר"))
    }

    @Test
    fun searchStopByName() {
        val r = say("תחפש את התחנה גבעת התחמושת")
        assertFalse(r.toString(), r.error)
        assertTrue(r.text, r.text.contains("3523"))
    }

    @Test
    fun lineInfo() {
        val r = say("לאן נוסע קו 74")
        assertFalse(r.toString(), r.error)
        assertTrue(r.speakText(), r.speakText().contains("הר חומה"))
    }

    @Test
    fun lineVia() {
        val r = say("האם קו 18 עובר בקניון מלחה")
        assertEquals(r.toString(), "כן", r.hero)
    }

    @Test
    fun lastBusAsksDirectionThenAnswers() {
        val r = say("מתי האוטובוס האחרון של קו 71")
        assertTrue(r.toString(), r.ask)
        assertEquals(2, r.choices.size)
        val r2 = say("לגילה")
        assertFalse(r2.toString(), r2.error)
        assertEquals("23:40", r2.hero)
        // הכפתור עצמו - בקשה מלאה
        val r3 = say(r.choices[1].arg)
        assertTrue(r3.toString(), r3.title.contains("רמות"))
    }

    @Test
    fun firstBusWithDirection() {
        val r = say("מתי האוטובוס הראשון של 18 לכיוון קניון מלחה")
        assertFalse(r.toString(), r.error)
        assertEquals("5:40", r.hero)
    }

    @Test
    fun dialAsksThenCalls() {
        val r = say("תחייג למוקד הקווים של תחנה 2186")
        assertTrue(r.toString(), r.ask)
        val r2 = say("כן")
        val call = r2.find(Action.CALL)
        assertNotNull(r2.toString(), call)
        assertTrue(call.arg, call.arg.contains("12186#"))
    }

    @Test
    fun dialChipFromRealtimeAnswer() {
        val r = say("איפה האוטובוס של 71 בזמן אמת בתחנה 2186")
        val chip = r.actions.first { it.kind == Action.SAY && it.arg.contains("חייג") }
        val r2 = say(chip.arg)
        assertTrue(r2.toString(), r2.ask && r2.title.contains("מוקד"))
        assertTrue(env.moovidosQueries.last(), env.moovidosQueries.last().contains("\"line\":\"71\""))
    }

    @Test
    fun callsToPeopleAndTaxisStayCalls() {
        val before = env.moovidosQueries.size
        say("תתקשר לתחנת המוניות")
        say("חייג למשה")
        assertEquals(before, env.moovidosQueries.size)
    }

    @Test
    fun twinStopsGetDistinctChips() {
        val r = say("אילו תחנות אוטובוס יש לידי")
        val labels = r.actions.filter { it.kind == Action.SAY }.map { it.label }
        assertEquals(labels.toString(), labels.size, labels.toSet().size)
        assertTrue(r.text, r.text.contains("(2186)"))
    }

    // ------------------------------------------------------------ בלי מובידוס, שגיאות

    @Test
    fun withoutMoovidos() {
        env.moovidos = null
        val r = say("מתי מגיע 71 לסילבר")
        assertTrue(r.toString(), r.error && r.text.contains("מובידוס"))
    }

    @Test
    fun deniedExplainsHowToAllow() {
        env.moovidos!!.failWith = "denied"
        val r = say("מתי האוטובוס הבא בתחנה 2186")
        assertTrue(r.toString(), r.error && r.text.contains("אפליקציות מחוברות"))
    }

    // ------------------------------------------------------------ עזרה

    /** כל דוגמה בשורת התחבורה שב"מה אפשר לבקש" מגיעה למובידוס ונענית - שהעזרה לא תבטיח מה שלא עובד. */
    @Test
    fun helpTransitExamplesWork() {
        val line = brain.help().text.lines().first { it.startsWith("• תחבורה ציבורית") }
        val examples = Regex("\"([^\"]+)\"").findAll(line).map { it.groupValues[1] }.toList()
        assertTrue(line, examples.size >= 4)
        for (e in examples) {
            setUp()
            val r = say(e)
            assertTrue("\"$e\" לא נשלח למובידוס: $r", env.moovidosQueries.isNotEmpty())
            assertFalse("\"$e\": $r", r.error)
        }
    }

    // ------------------------------------------------------------ לא גונבים בקשות

    @Test
    fun doesNotStealOtherRules() {
        env.navApps.add(Env.App("Waze", "com.waze"))
        val cases = listOf(
            "תזכיר לי מחר בשמונה לקחת את האוטובוס",
            "תעיר אותי בשש",
            "נווט לירושלים",
            "איפה תחנת הדלק הקרובה",
            "מה השעה",
            "תתקשר למשה",
            "טיימר לעשר דקות",
            "כמה סוללה",
        )
        for (c in cases) {
            val before = env.moovidosQueries.size
            val r = say(c)
            assertEquals("\"$c\" נשלח למובידוס: $r", before, env.moovidosQueries.size)
            assertFalse("\"$c\": $r", r.title?.contains("קו ") == true)
        }
    }

    // ------------------------------------------------------------ בקשות מהסוג שנכשל ביומן של 15.12.2026 (השמות והמספרים בדויים)

    private fun stopCodeAsked(code: String) = env.moovidosQueries.any { it.contains("\"type\":\"stop\"") && it.contains("\"code\":\"$code\"") }

    @Test
    fun lineAtStopByNameGivesDepartures() {
        // היה: רשימת הקווים בשם 71 (LINE_INFO), או "לא מצאתי את 'רגולין'"
        for (q in listOf("קו 71 בתחנה מרגולין", "קו 71 בתחנה נחום מרגולין", "מתי קו 71 עובר במרגולין", "מתי קו 71 עובר מרגולין",
            "מתי מגיע קו 71 לתחנה נחום מרגולין")) {
            setUp()
            val r = say(q)
            assertFalse("$q: $r", r.error)
            assertTrue("$q: $r", r.title.orEmpty().contains("מרגולין"))
            assertTrue(q, stopCodeAsked("8102"))
        }
    }

    @Test
    fun lineAtStopCode() {
        for (q in listOf("קו 71 בתחנה 8102", "קו 71 8102")) {
            setUp()
            val r = say(q)
            assertFalse("$q: $r", r.error)
            assertTrue(q, stopCodeAsked("8102"))
            assertFalse(q, queried("search"))
        }
    }

    @Test
    fun misheardStopNameMatchesBySound() {
        // "דניה נשיא קפלר" - כך ההכתבה עלולה לשמוע "דניאל הנשיא קפלן"
        for (q in listOf("קו 71 בתחנה דניה נשיא קפלר", "תבדוק את קו 71 בתחנה דניאל הנשיא קפלן", "תבדוק על קו 71 בתחנה דניאל הנשיא קפלן")) {
            setUp()
            val r = say(q)
            assertFalse("$q: $r", r.error)
            assertTrue(q, stopCodeAsked("8110"))
        }
    }

    @Test
    fun unknownStopSaysSo() {
        for ((q, name) in listOf("קו 71 בתחנה ורדרדה" to "ורדרדה", "אוטובוס לתחנה שלא קיימת בכלל" to "שלא קיימת בכלל")) {
            setUp()
            val r = say(q)
            assertTrue("$q: $r", r.error)
            assertTrue("$q: $r", r.text.contains("לא מצאתי תחנה בשם \"$name\""))
        }
    }

    @Test
    fun routeFromTo() {
        for (q in listOf("אוטובוס מנחום מרגולין 12 לספריית מוריה", "נסיעה באוטובוס בין נחום מרגולין 12 לספריית מוריה")) {
            setUp()
            val r = say(q)
            assertFalse("$q: $r", r.error)
            assertTrue("$q: $r", r.title.orEmpty().contains("ספריית מוריה"))
            val route = env.moovidosQueries.first { it.contains("\"type\":\"route\"") }
            assertTrue(route, route.contains("נחום מרגולין 12") && route.contains("ספריית מוריה"))
        }
    }

    @Test
    fun routeDestinationKeepsItsLetters() {
        // היה: מוצא "וריה" (מ"מוריה") ויעד "ספריית"
        val r = say("מסלול באוטובוס לספריית מוריה")
        assertFalse(r.toString(), r.error)
        val route = env.moovidosQueries.first { it.contains("\"type\":\"route\"") }
        assertTrue(route, route.contains("ספריית מוריה") && !route.contains("\"וריה\""))
    }

    @Test
    fun routeFromHereInContext() {
        say("קו 71 8102")
        val r = say("מהמיקום שלי לספריית מוריה")
        assertFalse(r.toString(), r.error)
        assertTrue(r.toString(), r.title.orEmpty().contains("ספריית מוריה"))
    }

    @Test
    fun destinationWithStuckPrefix() {
        // "לבשקד": ה-ב' נדבקה לשם
        say("איך מגיעים באוטובוס לבשקד")
        assertTrue(env.moovidosQueries.toString(), env.moovidosQueries.any { it.contains("\"to\":\"שקד\"") })
    }

    @Test
    fun answerToWhereTo() {
        val q = say("איך מגיעים באוטובוס לב")
        assertTrue(q.toString(), q.text.startsWith("לאן?"))
        say("לתחנה שקד")
        assertTrue(env.moovidosQueries.toString(), env.moovidosQueries.any { it.contains("\"to\":\"שקד\"") })
    }

    @Test
    fun dialLineAtNamedStop() {
        // היה: חיפוש איש קשר בשם "קו 71 בתחנה מרגולין סילבר"
        val r = say("חייג לקו 71 בתחנה מרגולין סילבר")
        assertTrue(r.toString(), r.title.orEmpty().contains("מוקד"))
        assertTrue(queried("dial"))
    }

    @Test
    fun directionMisheard() {
        // "לרמוט" - "לרמות"; "קו, שבעים ואחד"
        val r = say("קו, שבעים ואחד לרמוט")
        assertFalse(r.toString(), r.error)
        assertTrue(r.text, r.text.contains("רמות") && !r.text.contains("תל אביב"))
    }

    @Test
    fun bareTransitWordAsksWhat() {
        for (q in listOf("אוטובוס", "תחבורה ציבורית")) {
            val r = say(q)
            assertFalse("$q: $r", r.error)
            assertTrue("$q: $r", r.text.startsWith("מה לבדוק"))
        }
    }

    @Test
    fun bareDirectionAfterDepartures() {
        // היה: "לגילה" אחרי "מתי האוטובוס הבא" - לא הבנתי
        say("מתי האוטובוס הבא")
        val r = say("לגילה")
        assertFalse(r.toString(), r.error)
        assertTrue(r.text, r.text.contains("לכיוון גילה") && !r.text.contains("הר חומה"))
        say("מתי האוטובוס הבא")
        val other = say("להדליק פנס")
        assertFalse(other.toString(), other.text.contains("לכיוון"))
    }

    // ------------------------------------------------------------ מספר של קו ושם של תחנה, בלי המילה "קו"

    @Test
    fun bareLineNumberAtStop() {
        // היה: "לא הבנתי" - אין במשפט מילה של תחבורה
        val r = say("305 בכיכר התמר")
        assertFalse(r.toString(), r.error)
        assertTrue(r.title, r.title.contains("קו 305"))
        assertTrue(queried("stop"))
    }

    @Test
    fun numberWithTimeOrDateIsNotALine() {
        for (q in listOf("5 בצהריים", "3 בלילה", "305 בבוקר")) {
            val before = env.moovidosQueries.size
            brain.handle(q)
            assertEquals(q, before, env.moovidosQueries.size)
        }
        // שם שאין תחנה כזאת, בלי שאלת תחבורה לפני כן - לא תחבורה
        val r = say("305 בפלורנטין")
        assertFalse(r.toString(), r.title.contains("קו 305"))
    }

    @Test
    fun dialTheLineOfABusLine() {
        // היה: חיפוש איש קשר בשם "קו 305"
        val r = say("תחייג לקו 305")
        assertFalse(r.toString(), r.error)
        assertTrue(r.toString(), r.ask && has(r, Action.CONFIRM))
        assertTrue(r.title, r.title.contains("מוקד הקווים"))
        // איש קשר רגיל - כרגיל
        val c = say("תחייג למשה")
        assertFalse(c.title, c.title.contains("מוקד"))
    }

    @Test
    fun cityThenStreetInARoute() {
        // היה: היעד "ירושלים לרחוב ..." - העיר והרחוב התהפכו
        say("איך מגיעים באוטובוס לירושלים לרחוב הגפן")
        assertTrue(env.moovidosQueries.toString(), env.moovidosQueries.any { it.contains("רחוב הגפן ירושלים") })
    }
}
