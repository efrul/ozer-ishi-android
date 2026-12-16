package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * בקשות מהסוג שנכשל ביומן של 16.12.2026 - בנוסח כללי ועם שמות בדויים, לא כמו שנאמרו: חיוג לשם שרק דומה, ניווט עם
 * "מחר", זמני היום ביום אחר, תור, מחיקת תזכורת, "אתה יכול...?", הצעות לא קשורות, טקסט שהודבק ומניין בעיר אחרת.
 * התחבורה - ב-TransitTest.
 */
public class LogFixes2Test {
    private FakeEnv env;
    private Brain brain;

    @BeforeClass
    public static void israel() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"));
    }

    @Before
    public void setUp() {
        env = new FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0); // יום רביעי, 8:00
        env.contacts.add(new Env.Contact("גלית", "050-1111111"));
        env.contacts.add(new Env.Contact("אבא", "052-7654321"));
        env.apps.add(new Env.App("WhatsApp", "com.whatsapp"));
        brain = new Brain(env);
    }

    private Reply say(String s) {
        Reply r = brain.handle(s);
        System.out.println(s + " -> " + r);
        assertNotNull(r);
        return r;
    }

    private static boolean understood(Reply r) {
        return !(r.error && "לא הבנתי".equals(r.title));
    }

    // ------------------------------------------------------------ חיוג

    @Test
    public void similarNameAsksBeforeCalling() {
        env.setPref("auto_call", "1");
        // השם כמו שנאמר - חיוג מיד, לפי ההגדרה
        assertNotNull(say("תתקשר לגלית").find(Action.CALL));
        // שם שרק דומה לאיש קשר (אות אחת אחרת) - שואלים קודם
        Reply r = say("תתקשר לגלים");
        assertNull(r.toString(), r.find(Action.CALL));
        if (!r.error) {
            assertTrue(r.toString(), r.ask);
            assertNotNull(r.toString(), r.find(Action.CONFIRM));
        }
    }

    // ------------------------------------------------------------ ניווט

    @Test
    public void dayWordIsNotPartOfTheDestination() {
        for (String s : new String[]{"אני צריך להגיע מחר לטבריה", "איך מגיעים מחר לטבריה", "איך מגיעים לטבריה מחר בתשע"}) {
            Action a = say(s).find(Action.NAVIGATE);
            assertNotNull(s, a);
            assertTrue(s + " " + a.arg, a.arg.startsWith("טבריה|"));
        }
    }

    @Test
    public void cityThenStreet() {
        Action a = say("נווט לנתניה לרחוב הגפן").find(Action.NAVIGATE);
        assertNotNull(a);
        assertTrue(a.arg, a.arg.startsWith("רחוב הגפן נתניה|"));
    }

    @Test
    public void walkingAndStartNavigation() {
        Action a = say("הליכה לטבריה").find(Action.NAVIGATE);
        assertNotNull(a);
        assertTrue(a.arg, a.arg.startsWith("טבריה|"));
        a = say("תפעיל ניווט לנתניה").find(Action.NAVIGATE);
        assertNotNull(a);
        assertTrue(a.arg, a.arg.startsWith("נתניה|"));
    }

    // ------------------------------------------------------------ זמן וזמני היום

    @Test
    public void whatIsTheTime() {
        Reply r = say("מה הזמן");
        assertTrue(r.toString(), understood(r));
        assertTrue(r.toString(), (r.hero + " " + r.text + " " + r.title).contains("8:00"));
    }

    @Test
    public void zmanimOnAnotherDay() {
        Reply today = say("מתי השקיעה");
        Reply shabbat = say("מה זמן השקיעה בשבת");
        assertTrue(shabbat.toString(), understood(shabbat));
        assertTrue(shabbat.toString(), (shabbat.title + " " + shabbat.text).contains("שבת"));
        // המשך: אותו זמן ביום אחר
        Reply tue = say("וביום שלישי");
        assertTrue(tue.toString(), understood(tue));
        assertTrue(tue.toString(), (tue.title + " " + tue.text).contains("שלישי"));
        assertFalse(today.error);
    }

    // ------------------------------------------------------------ תור ותזכורות

    @Test
    public void appointmentOffersAReminder() {
        Reply r = say("יש לי תור במוסך מחר בעשר");
        assertTrue(r.toString(), understood(r));
        assertTrue("לא קובעים לבד", env.scheduled.isEmpty());
        assertNotNull(r.toString(), r.find(Action.SAY));
        Reply yes = say("כן");
        assertFalse(yes.toString(), yes.error);
        assertEquals(yes.toString(), 1, env.scheduled.size());
    }

    @Test
    public void hourBeforeTheTask() {
        Reply r = say("תזכיר לי בתשע להשקות את העציצים");
        assertFalse(r.toString(), r.error || r.ask);
        assertEquals(1, env.scheduled.size());
        assertTrue(r.toString(), r.title.contains("9:00"));
    }

    @Test
    public void vagueTimeGetsTenMinutes() {
        Reply r = say("תזכיר לי עוד מעט להשקות את העציצים");
        assertFalse(r.toString(), r.error || r.ask);
        assertEquals(1, env.scheduled.size());
        assertTrue(r.toString(), r.text.contains("10 דקות"));
    }

    @Test
    public void deleteTheReminderJustSet() {
        say("תזכיר לי בעוד שעה להשקות את העציצים");
        assertEquals(1, env.scheduled.size());
        Reply r = say("תמחק");
        assertTrue(r.toString(), understood(r));
        if (r.ask) say("כן");
        assertTrue(env.scheduled.isEmpty());
    }

    @Test
    public void deleteReminderWithoutSayingWhich() {
        say("תזכיר לי בעוד שעה להשקות את העציצים");
        Reply r = say("תמחק את התזכורת");
        assertTrue(r.toString(), understood(r));
        if (r.ask) say("כן");
        assertTrue(env.scheduled.isEmpty());
        // אין תזכורות - תשובה כנה, לא "לא הבנתי"
        Reply none = say("תמחק תזכורת");
        assertTrue(none.toString(), understood(none));
        assertTrue(none.toString(), none.text.contains("אין תזכורות"));
    }

    @Test
    public void deleteByNumberAfterTheList() {
        say("תזכיר לי בעוד שעה להשקות את העציצים");
        say("תזכיר לי בעוד שעתיים לסדר את המדף");
        say("מה התזכורות");
        Reply r = say("תמחק את 1");
        assertTrue(r.toString(), understood(r));
        if (r.ask) say("כן");
        assertEquals(1, env.scheduled.size());
    }

    @Test
    public void cancelTimerIsAnsweredHonestly() {
        say("טיימר לחמש דקות");
        Reply r = say("בטל טיימר");
        assertTrue(r.toString(), understood(r));
        assertTrue(r.toString(), r.text.contains("לעצור טיימר"));
        assertNotNull(r.find(Action.SHOW_ALARMS));
    }

    // ------------------------------------------------------------ בקשה כפולה

    @Test
    public void pronounInTheSecondPart() {
        say("תדליק פנס ואז תכבה אותו");
        assertEquals(Boolean.FALSE, env.torchOn);
    }

    // ------------------------------------------------------------ "אתה יכול...?"

    @Test
    public void capabilityQuestionIsAnsweredNotExecuted() {
        Reply r = say("אתה יכול לפתוח אפליקציות?");
        assertTrue(r.toString(), understood(r));
        assertTrue(r.toString(), r.text.startsWith("כן"));
        assertNull(r.find(Action.OPEN_APP));
        r = say("אתה יכול להתקשר?");
        assertTrue(r.toString(), r.text.startsWith("כן"));
        assertNull(r.find(Action.CALL));
        // בקשה מנומסת עם פרטים - מבצעים כרגיל
        assertNotNull(say("אתה יכול לפתוח את וואטסאפ?").find(Action.OPEN_APP));
    }

    // ------------------------------------------------------------ הצעות ב"לא הבנתי"

    @Test
    public void noUnrelatedSuggestionsForAShortWord() {
        for (String s : new String[]{"מדוע", "שולחן", "וילון"}) {
            List<String> sug = brain.suggestions(Txt.normalize(s));
            assertTrue(s + " -> " + sug, sug.isEmpty());
        }
        // ומה שבאמת דומה - עדיין מוצע
        assertTrue(Suggest.closest("מוזיקה", 3, new ArrayList<>()).contains("נגן מוזיקה"));
        assertTrue(Suggest.closest("פנסס", 3, new ArrayList<>()).contains("הדלק פנס"));
    }

    // ------------------------------------------------------------ טקסט שהודבק

    @Test
    public void pastedLinesAreNotARequest() {
        Reply r = say("תזכורת נקבעה\nמחר ב-9:00\nלסדר את המדף\nהתזכורות שלי");
        assertTrue("לא קובעים תזכורת מטקסט שהודבק", env.scheduled.isEmpty());
        assertEquals("טקסט שהודבק", r.title);
        assertNotNull(r.find(Action.SAY));
        // בקשה מפורשת בכמה שורות - כרגיל
        Reply note = say("רשום פתק\nלסדר את המדף\nלנקות את החלון");
        assertFalse(note.toString(), "טקסט שהודבק".equals(note.title));
    }

    // ------------------------------------------------------------ מניין בעיר אחרת

    @Test
    public void minyanInACityThatIsNotSetUp() {
        FakeEnv e = new FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0) {
            @Override
            public List<Env.Place> minyanPlaces() {
                List<Env.Place> l = new ArrayList<>();
                l.add(new Env.Place(0, "בית", true));
                return l;
            }

            @Override
            public List<Env.Minyan> nextMinyans(int slot, String prayer, int count) {
                List<Env.Minyan> l = new ArrayList<>();
                l.add(new Env.Minyan("מנחה", "13:00", "today", "בית הכנסת הגדול", "", 13 * 60, "בית"));
                return l;
            }
        };
        Brain b = new Brain(e);
        Reply here = b.handle("מתי המניין הקרוב");
        assertFalse(here.toString(), here.error);
        assertTrue(here.toString(), here.text.contains("13:00"));
        Reply other = b.handle("מתי יש מניין בטבריה");
        assertTrue(other.toString(), other.error);
        assertTrue(other.toString(), other.text.contains("טבריה"));
        assertFalse("לא עונים על האזור הפעיל כאילו זו העיר שנאמרה", other.text.contains("13:00"));
    }

    // ------------------------------------------------------------ ייבוא קובץ שאינו קובץ כלים

    @Test
    public void importOfAnotherJsonExplainsWhy() {
        Reply r = brain.tools.offer("backup.json", "{\"contacts\": [1, 2, 3]}");
        assertTrue(r.toString(), r.error);
        assertTrue(r.toString(), r.text.contains("לא קובץ כלים"));
        StringBuilder big = new StringBuilder("[");
        while (big.length() <= Tools.MAX_CHARS) big.append("\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\",");
        big.append("1]");
        r = brain.tools.offer("big.json", big.toString());
        assertTrue(r.toString(), r.text.contains("גדול מדי"));
    }
}
