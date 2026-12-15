package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/** בקשות שאין לעוזר כלי בשבילן ({@link NoSkill}): תשובה כנה, בלי לבצע פעולה אחרת שדומה במילים. */
public class NoSkillTest {
    private FakeEnv env;
    private Brain brain;

    @BeforeClass
    public static void israel() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"));
    }

    @Before
    public void setUp() {
        env = new FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0);
        env.contacts.add(new Env.Contact("דוד", "054-2222222"));
        brain = new Brain(env);
    }

    private Reply say(String s) {
        Reply r = brain.handle(s);
        System.out.println(s + " -> " + r);
        assertNotNull(r);
        return r;
    }

    private Reply none(String s) {
        Reply r = say(s);
        assertEquals(s + ": " + r, NoSkill.TITLE, r.title);
        return r;
    }

    @Test
    public void worldClockIsNotTheLocalTime() {
        Reply r = none("מה השעה בניו יורק?");
        assertFalse(r.toString(), r.speakText().contains("8:00"));
        assertNotNull(r.toString(), r.find(Action.WEB));
        // השעה כאן - כרגיל
        assertTrue(say("מה השעה").speakText().contains("8:00"));
    }

    @Test
    public void lightsAtHomeAreNotTheFlashlightOrTheVolume() {
        none("תדליק את האור בסלון");
        none("תכבה את האורות");
        none("תדליק את המזגן");
        none("תגביר את האורות");
        none("תנמיך לי קצת את התאורה");
        assertNull(env.torchOn);
        assertEquals(50, env.volume);
        // הפנס עצמו - כרגיל
        say("תדליק את האור");
        assertEquals(Boolean.TRUE, env.torchOn);
        // ועוצמת הקול - כרגיל
        say("תגביר את הקול");
        assertEquals(60, env.volume);
    }

    @Test
    public void emailIsNotSms() {
        Reply r = none("תשלח מייל לדוד שאני מאחר");
        assertNull(r.toString(), r.find(Action.CONFIRM));
        assertTrue(env.sent.isEmpty());
    }

    @Test
    public void rocketAlertsAreNotGuessed() {
        Reply r = none("יש עכשיו צבע אדום?");
        assertTrue(r.toString(), r.text.contains("פיקוד העורף"));
    }

    @Test
    public void calendarEditsAreNotSupported() {
        none("תזיז את הפגישה של מחר לשעה חמש");
    }

    @Test
    public void thingsThatNeedTheInternet() {
        for (String s : new String[]{"מה מזג האוויר מחר", "מה שער הדולר", "תרגם לי שלום לאנגלית", "מה החדשות היום"}) {
            assertNotNull(s, none(s).find(Action.WEB));
        }
        for (String s : new String[]{"ספר לי בדיחה", "תזמין פיצה", "תשלם את החשבון"}) {
            assertTrue(s, none(s).actions.isEmpty());
        }
    }

    @Test
    public void ordinaryRequestsAreNotCaught() {
        for (String s : new String[]{"מה השעה", "כמה סוללה", "הדלק פנס", "מה התאריך העברי", "תזכיר לי מחר בשמונה לשלם חשבון", "פתק לקנות פיצה"}) {
            Reply r = say(s);
            assertFalse(s + ": " + r, NoSkill.TITLE.equals(r.title));
        }
    }
}
