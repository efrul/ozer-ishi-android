package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/** ניסוחים נפוצים שהכללים לא הכירו ({@link Phrasing}): לשון נקבה, דרכים אחרות לשאול ולבקש - מגיעים לכלל הנכון. */
public class PhrasingTest {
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
        env.contacts.add(new Env.Contact("דוד", "054-2222222"));
        brain = new Brain(env);
    }

    private Reply say(String s) {
        Reply r = brain.handle(s);
        System.out.println(s + " -> " + r);
        assertNotNull(r);
        return r;
    }

    private String rw(String s) {
        return Phrasing.rewrite(Txt.normalize(s), brain);
    }

    @Test
    public void feminineImperatives() {
        assertEquals("תדליק פנס", rw("תדליקי פנס"));
        say("תדליקי פנס");
        assertEquals(Boolean.TRUE, env.torchOn);
        Reply call = say("תתקשרי לאמא");
        assertTrue(call.toString(), call.ask && call.find(Action.CONFIRM) != null);
        say("ביטול");
        say("תכבי את הפנס");
        assertEquals(Boolean.FALSE, env.torchOn);
    }

    @Test
    public void otherWaysToAskTheTime() {
        for (String s : new String[]{"איזה שעה עכשיו", "איזו שעה", "תקריא לי את השעה", "כמה שעה"}) {
            assertEquals(s, "מה השעה", rw(s));
        }
        Reply r = say("איזה שעה עכשיו?");
        assertFalse(r.toString(), r.error);
        assertTrue(r.toString(), r.speakText().contains("8:00"));
    }

    @Test
    public void callAndContactPhrasings() {
        assertEquals("מה המספר של דוד", rw("יש לך את הטלפון של דוד"));
        assertEquals("מה המספר של דוד", rw("איך משיגים את דוד"));
        assertEquals("מי התקשר", rw("מי זה שהתקשר עכשיו"));
        Reply r = say("יש לך את הטלפון של דוד?");
        assertTrue(r.toString(), r.toString().contains("0542222222"));
    }

    @Test
    public void remindersAndAlarms() {
        assertEquals("תזכיר לי לקנות חלב", rw("אל תיתן לי לשכוח לקנות חלב"));
        assertEquals("תזכיר לי לקנות חלב", rw("לא לשכוח לקנות חלב"));
        assertEquals("מה התזכורות שלי", rw("מה הזכרתי לעצמי"));
        Reply rem = say("בעוד חצי שעה תזכיר לי לכבות את התנור");
        assertTrue(rem.toString(), rem.title != null && rem.title.startsWith("אזכיר"));
        assertEquals(1, env.scheduled.size());
        Reply al = say("כוון את השעון לשש וחצי");
        assertNotNull(al.toString(), al.find(Action.ALARM));
        assertTrue(al.find(Action.ALARM).arg, al.find(Action.ALARM).arg.contains("|30|"));
    }

    @Test
    public void soundAndLight() {
        say("רטט");
        assertEquals(Integer.valueOf(1), env.ringerCalls.get(env.ringerCalls.size() - 1));
        say("תעביר לשקט");
        assertEquals(Integer.valueOf(0), env.ringerCalls.get(env.ringerCalls.size() - 1));
        say("שים ווליום על 30");
        assertEquals(30, env.volume);
        say("אני צריך אור");
        assertEquals(Boolean.TRUE, env.torchOn);
        say("תכבה את האור");
        assertEquals(Boolean.FALSE, env.torchOn);
    }

    @Test
    public void screenAndDictation() {
        assertEquals("הקרא את המסך", rw("מה כתוב על המסך"));
        assertEquals("הקרא את המסך", rw("תקריא לי מה כתוב פה"));
        assertEquals("הכתבה", rw("בוא נכתיב מכתב"));
        assertEquals("מתי מנחה", rw("מנחה"));
        assertEquals("נווט הביתה", rw("אני רוצה להגיע הביתה"));
        assertEquals("אוטובוס", rw("מסלול"));
    }

    @Test
    public void knownPhrasingsStayAsTheyAre() {
        for (String s : new String[]{"מה השעה", "תתקשר לאמא", "הדלק פנס", "תזכיר לי מחר בשמונה להתקשר לדוד", "כמה זה 5 ועוד 3"}) {
            assertEquals(s, s, rw(s));
        }
    }
}
