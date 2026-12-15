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
import java.util.List;
import java.util.TimeZone;

/** בקשות מהסוג שנכשל ביומן של 15.12.2026 (פקודות, פעולה בעוד זמן, "כן" להצעה) - בנוסח כללי, לא כמו שנאמרו. התחבורה - ב-TransitTest. */
public class LogFixesTest {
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
        env.contacts.add(new Env.Contact("דנה", "050-2222222"));
        env.contacts.add(new Env.Contact("יוסי", "052-3333333"));
        brain = new Brain(env);
    }

    private Reply say(String s) {
        Reply r = brain.handle(s);
        System.out.println(s + " -> " + r);
        assertNotNull(r);
        return r;
    }

    private Commands.Cmd only() {
        List<Commands.Cmd> all = Commands.load(env);
        assertEquals(all.toString(), 1, all.size());
        return all.get(0);
    }

    // ------------------------------------------------------------ "כשאני אומר X <בקשה>"

    @Test
    public void commandWithCallAndPronoun() {
        Reply r = say("כשאני אומר דנה תתקשר אליה");
        assertFalse(r.toString(), r.error);
        Commands.Cmd c = only();
        assertEquals("דנה", c.names.get(0));
        assertEquals("תתקשר לדנה", c.target);
        // ועכשיו השם לבד - מבקש אישור לחייג
        Reply call = say("דנה");
        assertTrue(call.toString(), call.title.contains("דנה") && call.find(Action.CONFIRM) != null);
    }

    @Test
    public void commandAfterCommaOrMisheard() {
        for (String s : new String[]{"כשאני אומר, יוסי תתקשר ליוסי", "מי שאני אומר, יוסי תתקשר ליוסי", "כשאני אומר דנה תתקשר לדנה"}) {
            setUp();
            Reply r = say(s);
            assertFalse(s + ": " + r, r.error);
            assertTrue(s + ": " + r, only().target.startsWith("תתקשר ל"));
        }
    }

    @Test
    public void commandWithFirstPersonVerb() {
        // "אפתח" - כך ההכתבה שמעה "תפתח"
        Reply r = say("כשאני אומר רמקול אפתח את הבלוטוס");
        assertFalse(r.toString(), r.error);
        Commands.Cmd c = only();
        assertEquals("רמקול", c.names.get(0));
        assertTrue(c.target, c.target.startsWith("תפתח"));
    }

    @Test
    public void callByAnyContactName() {
        // לפני ההגדרה: שם לבד רק שואל מה לעשות (להתקשר / לשלוח הודעה) - לא מחייג
        Reply before = say("יוסי");
        assertTrue(before.toString(), before.ask && before.find(Action.CONFIRM) == null);
        Reply r = say("כשאני אומר שם של מישהו תתקשר אליו");
        assertFalse(r.toString(), r.error);
        assertTrue(Commands.load(env).isEmpty()); // לא פקודה בשם "שם של מישהו"
        Reply call = say("יוסי");
        assertTrue(call.toString(), call.find(Action.CONFIRM) != null);
        say("לא");
        say("בטל התקשרות לפי שם");
        assertNull(say("יוסי").find(Action.CONFIRM));   // שוב רק שואל
    }

    @Test
    public void ordinaryCommandsStillWork() {
        say("כשאני אומר לילה טוב תפעיל מאקרו לילה");
        assertEquals(Commands.MACRO, only().type);
    }

    // ------------------------------------------------------------ "בעוד רבע שעה מצב שקט"

    @Test
    public void delayedActionRunsLaterOnce() {
        Reply r = say("בעוד רבע שעה מצב שקט");
        assertFalse(r.toString(), r.error);
        assertEquals("8:15", r.hero);
        assertTrue(env.log.toString(), env.ringerCalls.isEmpty()); // לא עכשיו
        List<Rules.Rule> rules = Rules.load(env);
        assertEquals(1, rules.size());
        assertEquals("מצב שקט", rules.get(0).action);
        int alarm = Rules.ALARM_BASE + rules.get(0).id;
        assertTrue(env.scheduled.containsKey(alarm));
        assertEquals(env.now().getTimeInMillis() + 15 * 60000L, (long) env.scheduled.get(alarm));
        // השעון צלצל: הכלל רץ ונמחק
        Rules.Rule due = Rules.due(env, alarm);
        assertNotNull(due);
        assertEquals("מצב שקט", due.action);
        assertTrue(Rules.load(env).isEmpty());
    }

    @Test
    public void delayedTimer() {
        Reply r = say("טיימר בעוד 10 דקות לחמש דקות");
        assertFalse(r.toString(), r.error);
        assertEquals("טיימר לחמש דקות", Rules.load(env).get(0).action);
    }

    @Test
    public void inSomeTimeStaysWithItsSkill() {
        // תזכורות, שעון מעורר, הודעות ושאלות - "בעוד" שלהן לא נדחה
        for (String s : new String[]{"תזכיר לי בעוד רבע שעה לכבות את הגז", "תזכר לי בעוד רבע שעה לכבות את הגז",
                "תעיר אותי בעוד שעה", "שלח לאמא שאגיע בעוד חצי שעה", "מה מזג האוויר בעוד שעה", "מתי האוטובוס בעוד חצי שעה"}) {
            setUp();
            say(s);
            assertTrue(s, Rules.load(env).isEmpty());
        }
    }

    // ------------------------------------------------------------ "כן" להצעה

    @Test
    public void yesTakesTheOnlySuggestion() {
        // המסווג חושב שזה פנס אבל לא מבצע לבד: מציע בכפתור, ו"כן" מריץ את ההצעה היחידה
        // (עד התיקון של "חילוק" במחשבון הבדיקה הזאת השתמשה ב"כמה זה 30 כפול 30 חילוק 7?")
        Reply r = say("אפשר קצת אור פה");
        assertEquals(r.toString(), "התכוונת ל…?", r.title);
        assertNotEquals(Boolean.TRUE, env.torchOn);
        Reply yes = say("כן");
        assertFalse(yes.toString(), yes.error);
        assertEquals(Boolean.TRUE, env.torchOn);
        // ונלמד: בפעם הבאה הבקשה עצמה מובנת
        env.torchOn = false;
        Reply again = say("אפשר קצת אור פה");
        assertFalse(again.toString(), again.error);
        assertEquals(Boolean.TRUE, env.torchOn);
    }

    @Test
    public void divisionWordInCalc() {
        // מהסוג שנכשל ביומן: המחשבון לא הכיר "חילוק"
        Reply r = say("כמה זה 30 כפול 30 חילוק 7?");
        assertFalse(r.toString(), r.error);
        assertTrue(r.toString(), r.toString().contains("128"));
    }
}
