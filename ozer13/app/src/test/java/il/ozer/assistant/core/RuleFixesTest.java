package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * תיקוני הכללים והניתוב מהמחקרים (דצמבר 2026): לא מבצעים על סמך ניחוש, "אל..." לא מבצע, שאלה שהעוזר שאל
 * נזכרת, המשך ותיקון של הבקשה הקודמת, בקשות של מילה אחת, ביטול שעון מעורר. הניסוחים - ב-PhrasingTest,
 * "אין לי יכולת כזו" - ב-NoSkillTest, בקשות כפולות - ב-CompoundTest, חשבון - ב-CalcTest.
 */
public class RuleFixesTest {
    private FakeEnv env;
    private Brain brain;

    @BeforeClass
    public static void israel() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"));
    }

    @Before
    public void setUp() {
        env = new FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0);
        env.contacts.add(new Env.Contact("אמא", "050-1111111"));
        env.contacts.add(new Env.Contact("אבא", "052-7654321"));
        env.contacts.add(new Env.Contact("רחל לוי", "053-3333333"));
        env.apps.add(new Env.App("WhatsApp", "com.whatsapp"));
        env.apps.add(new Env.App("Waze", "com.waze"));
        brain = new Brain(env);
    }

    private Reply say(String s) {
        Reply r = brain.handle(s);
        System.out.println(s + " -> " + r);
        assertNotNull(r);
        return r;
    }

    // ------------------------------------------------------------ לא מבצעים על סמך ניחוש

    @Test
    public void aGuessIsOfferedNotExecuted() {
        Reply r = say("אפשר קצת אור פה");
        assertEquals(r.toString(), "התכוונת ל…?", r.title);
        assertNull("לא נדלק בלי לשאול", env.torchOn);
        assertEquals("הדלק פנס", r.find(Action.SAY).arg);
        say("כן");
        assertEquals(Boolean.TRUE, env.torchOn);
    }

    @Test
    public void dontMeansDont() {
        for (String s : new String[]{"אל תדליק פנס", "לא להדליק פנס", "אל תתקשר לאמא", "אל תעביר לשקט"}) {
            Reply r = say(s);
            assertTrue(s + ": " + r, r.actions.isEmpty() && !r.ask);
        }
        assertNull(env.torchOn);
        assertTrue(env.ringerCalls.isEmpty());
        // אלה כן בקשות: תזכורת, ונא-לא-להפריע
        assertTrue(say("אל תשכח להזכיר לי מחר בשמונה לקנות חלב").title.startsWith("אזכיר"));
        assertFalse(say("אל תפריע לי").text.contains("לא עושה"));
    }

    @Test
    public void realWordsAreNotCorrectedIntoCommands() {
        // "בעולם" אינה שגיאת הקלדה של "בעוצמה"
        Reply r = say("מה המצב בעולם");
        assertNotEquals(r.toString(), "עוצמת הקול", r.title);
        assertEquals(50, env.volume);
        // "תמחק את רשימת המשימות" אינה "נקה את השיחה"
        Reply d = say("תמחק את רשימת המשימות");
        assertNull(d.toString(), d.find(Action.CLEAR_CHAT));
        // שגיאת הקלדה אמיתית עדיין מתוקנת
        say("הדלק פנסס");
        assertEquals(Boolean.TRUE, env.torchOn);
    }

    @Test
    public void unknownWordsBlockASureFix() {
        assertEquals(0, Fix.unknownWords("הדלק פנס", null, null));
        assertTrue(Fix.unknownWords("מה ההר הגבוה בעוצמה", null, null) > 0);
    }

    // ------------------------------------------------------------ שאלה שהעוזר שאל נזכרת

    @Test
    public void answerToWhenToRemind() {
        Reply q = say("תזכיר לי לקנות חלב");
        assertTrue(q.toString(), q.ask);
        Reply r = say("מחר בשמונה בבוקר");
        assertTrue(r.toString(), r.title.startsWith("אזכיר מחר ב-8:00"));
        assertEquals(1, env.scheduled.size());
    }

    @Test
    public void answerToWhichAlarmHour() {
        Reply q = say("תעיר אותי");
        assertTrue(q.toString(), q.ask);
        Reply r = say("בשש וחצי");
        assertNotNull(r.toString(), r.find(Action.ALARM));
    }

    @Test
    public void anotherRequestInsteadOfAnAnswer() {
        say("תזכיר לי לקנות חלב");
        Reply r = say("מה השעה");
        assertTrue(r.toString(), r.speakText().contains("8:00"));
        assertTrue(env.scheduled.isEmpty());
    }

    // ------------------------------------------------------------ תיקון והמשך של הבקשה הקודמת

    @Test
    public void notHerHim() {
        say("תשלח לאמא שאני מאחר");
        Reply r = say("לא, לאבא");
        assertTrue(r.toString(), r.ask && r.title.contains("אבא") && !r.title.contains("אמא"));
        say("כן");
        assertEquals(1, env.sent.size());
        assertTrue(env.sent.get(0), env.sent.get(0).startsWith("0527654321|"));
    }

    @Test
    public void alsoToHim() {
        say("תשלח לאמא שאני מאחר");
        Reply r = say("וגם לאבא");
        assertTrue(r.toString(), r.title.contains("אמא") && r.title.contains("אבא"));
        say("כן");
        assertEquals(2, env.sent.size());
    }

    @Test
    public void followUpTurnsItOff() {
        say("הדלק פנס");
        say("תכבה אותו");
        assertEquals(Boolean.FALSE, env.torchOn);
    }

    // ------------------------------------------------------------ בקשות של מילה-שתיים

    @Test
    public void greetingAndThanks() {
        Reply hi = say("שלום");
        assertFalse(hi.toString(), hi.error);
        assertNotNull(hi.find(Action.SAY));
        assertFalse(say("תודה רבה").error);
    }

    @Test
    public void bareContactNameAsksWhatToDo() {
        Reply r = say("רחל לוי");
        assertTrue(r.toString(), r.ask && r.find(Action.CONFIRM) == null);
        assertEquals("תתקשר לרחל לוי", r.find(Action.SAY).arg);
        Reply call = say("תתקשר");
        assertTrue(call.toString(), call.ask && call.find(Action.CONFIRM) != null && call.title.contains("רחל"));
    }

    @Test
    public void bareAppNameOpensIt() {
        assertEquals("com.waze", say("וייז").find(Action.OPEN_APP).arg);
        assertEquals("com.whatsapp", say("וואטסאפ").find(Action.OPEN_APP).arg);
    }

    @Test
    public void bareServiceNameAsksBeforeDialing() {
        Reply r = say("משטרה");
        assertTrue(r.toString(), r.ask);
        assertEquals("100", r.find(Action.CONFIRM).arg);
        assertNull(r.find(Action.CALL));
    }

    @Test
    public void stopStopsWhatIsRunning() {
        Reply r = say("תעצור");   // בלי סטופר פועל - המוזיקה (בטלפון הבדיקה אין לעוזר גישה להתראות, אז הוא מבקש אותה)
        assertNotEquals(r.toString(), "לא הבנתי", r.title);
        say("הפעל סטופר");
        env.advance(2);
        Reply sw = say("עצור");
        assertTrue(sw.toString(), sw.title.contains("נעצר"));
    }

    // ------------------------------------------------------------ שעון מעורר

    @Test
    public void cancelAlarmOpensTheAlarmList() {
        for (String s : new String[]{"בטל את השעון המעורר", "תבטל את השעון המעורר של שבע", "מחק את ההתראה של שבע", "כבה את ההשכמה של מחר"}) {
            Reply r = say(s);
            assertNotNull(s + ": " + r, r.find(Action.SHOW_ALARMS));
            assertNull(s + ": " + r, r.find(Action.ALARM));
        }
    }

    // ------------------------------------------------------------ מצב שקט

    @Test
    public void toSilent() {
        say("תעביר לשקט");
        assertEquals(Integer.valueOf(0), env.ringerCalls.get(env.ringerCalls.size() - 1));
    }
}
