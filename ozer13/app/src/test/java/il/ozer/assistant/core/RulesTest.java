package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.TimeZone;
import org.junit.BeforeClass;
import org.junit.Test;

/** כללי אוטומציה: פענוח מהדיבור, אישור ושמירה, אירועים, המתנה, מחיקה, ומה שלא נחשב כלל. */
public class RulesTest {
    @BeforeClass
    public static void tz() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"));
    }

    static Rules.Rule parse(String s) {
        return Rules.parse(Txt.normalize(s));
    }

    static void rule(String said, String trigger, String arg, int delay, String action) {
        Rules.Rule r = parse(said);
        assertNotNull(said, r);
        assertEquals(said, trigger, r.trigger);
        assertEquals(said, arg, r.arg);
        assertEquals(said, delay, r.delay);
        assertEquals(said, action, r.action);
    }

    /** שמירה דרך השיחה, כמו שהמשתמש עושה: הבקשה, כרטיס אישור, "כן". */
    static Rules.Rule save(Brain b, FakeEnv env, String said) {
        Reply q = b.handle(said);
        assertTrue(said + " -> " + q.title + " / " + q.text, q.text.startsWith("לשמור את הכלל?"));
        Reply ok = b.handle("כן");
        assertTrue(ok.title, ok.title.endsWith("נשמר"));
        List<Rules.Rule> all = Rules.load(env);
        return all.get(all.size() - 1);
    }

    @Test
    public void parsesTriggersDelaysAndActions() {
        rule("חצי שעה אחרי שאני מחבר את המטען תזכיר לי לנתק אותו", Rules.CHARGE_ON, "", 30, "תזכיר לי לנתק אותו");
        rule("כשהטלפון מתחיל להיטען, אחרי 10 דקות תזכיר לי לנתק", Rules.CHARGE_ON, "", 10, "תזכיר לי לנתק");
        rule("כשאני מחבר את הטלפון לחשמל תכבה את הוויפי", Rules.CHARGE_ON, "", 0, "תכבה את הוויפי");
        rule("כשאני מנתק את הטלפון מהמטען תדליק את הפנס", Rules.CHARGE_OFF, "", 0, "תדליק את הפנס");
        rule("כשהטעינה נגמרת תחכה רבע שעה ותגיד לי מה השעה", Rules.CHARGE_OFF, "", 15, "תגיד לי מה השעה");
        rule("כשאבא מתקשר תדליק את הפנס", Rules.CALL, "אבא", 0, "תדליק את הפנס");
        rule("כשמישהו מתקשר תגיד מי מתקשר", Rules.CALL, "", 0, "תגיד מי מתקשר");
        rule("כשמגיעה הודעה מרחל תקריא אותה", Rules.NOTIF, "רחל", 0, "תקריא אותה");
        rule("כשמגיעה הודעה מוואטסאפ אז תקריא אותה", Rules.NOTIF, "וואטסאפ", 0, "תקריא אותה");
        rule("כשמגיעה הודעה מרחל תשלח לה תודה", Rules.NOTIF, "רחל", 0, "תשלח לה תודה");
        rule("שעתיים אחרי שאבא מתקשר תזכיר לי לחזור אליו", Rules.CALL, "אבא", 120, "תזכיר לי לחזור אליו");
    }

    @Test
    public void unsupportedTriggerAndNotARule() {
        Rules.Rule r = parse("כשאני מגיע הביתה תזכיר לי לכבות את הדוד");
        assertNotNull(r);
        assertNull(r.trigger);
        assertEquals("אני מגיע הביתה", r.arg);
        Reply reply = new Brain(ExamplesTest.env()).handle("כשאני מגיע הביתה תזכיר לי לכבות את הדוד");
        assertTrue(reply.text, reply.text.startsWith("עוד לא יודע להגיב ל\"אני מגיע הביתה\""));

        // "כש..." בלי פעולה - לא כלל, ולא מחזירים עליו "עוד לא יודע להגיב"
        assertNull(parse("כשאני עצוב מה לעשות"));
        assertNull(parse("מה השעה"));
        assertNull(parse("חצי שעה אחרי"));
        // פקודה של המשתמש ("כשאני אומר...") נשארת פקודה
        Reply cmd = new Brain(ExamplesTest.env()).handle("כשאני אומר רדיו תפתח את אפליקציית הרדיו");
        assertFalse(cmd.text, cmd.text.contains("כלל"));
        // תזכורת רגילה לא נפגעת
        Reply rem = new Brain(ExamplesTest.env()).handle("תזכיר לי בעוד חצי שעה לנתק את המטען");
        assertFalse(rem.text, rem.text.contains("כלל"));
    }

    @Test
    public void confirmSaveDelayDueListAndRemove() {
        FakeEnv env = ExamplesTest.env();
        Brain b = new Brain(env);
        // בלי "כן" - לא נשמר
        b.handle("כשהטלפון מתחיל להיטען, אחרי חצי שעה תזכיר לי לנתק");
        b.handle("לא");
        assertTrue(Rules.load(env).isEmpty());

        Rules.Rule r = save(b, env, "כשהטלפון מתחיל להיטען, אחרי חצי שעה תזכיר לי לנתק");
        assertEquals(1, r.id);
        assertEquals(Rules.CHARGE_ON, r.trigger);
        assertEquals(30, r.delay);

        // אירוע אחר - כלום; האירוע הנכון - שעון בעוד חצי שעה, לא הפעלה מיידית
        assertTrue(Rules.event(env, Rules.CHARGE_OFF, "").isEmpty());
        assertTrue(Rules.event(env, Rules.CHARGE_ON, "").isEmpty());
        long at = env.now().getTimeInMillis() + 30 * 60000L;
        assertEquals(Long.valueOf(at), env.scheduled.get(Rules.ALARM_BASE + 1));
        assertTrue(Rules.isAlarm(Rules.ALARM_BASE + 1));
        assertFalse(Rules.isAlarm(5));

        // השעון צלצל: מקבלים את הכלל, והממתין נמחק
        Rules.Rule due = Rules.due(env, Rules.ALARM_BASE + 1);
        assertNotNull(due);
        assertEquals("תזכיר לי לנתק", due.action);
        assertEquals("", env.pref("rules_due", ""));

        Reply list = b.handle("הכללים שלי");
        assertEquals("הכללים שלי (1)", list.title);
        assertTrue(list.text, list.text.contains("תזכיר לי לנתק"));

        Rules.event(env, Rules.CHARGE_ON, "");
        Reply del = b.handle("מחק את הכלל 1");
        assertTrue(del.text, del.text.startsWith("למחוק את כלל 1?"));
        assertEquals("הכלל נמחק.", b.handle("כן").text);
        assertTrue(Rules.load(env).isEmpty());
        assertNull(env.scheduled.get(Rules.ALARM_BASE + 1));
        assertEquals("", env.pref("rules_due", ""));
        assertTrue(b.handle("הכללים שלי").text.startsWith("עוד אין כללים"));
    }

    @Test
    public void callAndNotificationMatching() {
        FakeEnv env = ExamplesTest.env();
        Brain b = new Brain(env);
        Rules.Rule dad = save(b, env, "כשאבא מתקשר תדליק את הפנס");
        Rules.Rule anyone = save(b, env, "כשמישהו מתקשר תגיד מי מתקשר");
        Rules.Rule rachel = save(b, env, "כשמגיעה הודעה מרחל תקריא אותה");
        Rules.Rule whatsapp = save(b, env, "כשמגיעה הודעה מוואטסאפ תקריא אותה");
        assertEquals("", rachel.pkg);
        assertEquals("com.whatsapp", whatsapp.pkg);

        // שיחה: אותו מספר בכתיב אחר (+972), מספר אחר, מספר חסוי
        assertEquals(2, Rules.event(env, Rules.CALL, "+972527654321").size());
        List<Rules.Rule> other = Rules.event(env, Rules.CALL, "0509999999");
        assertEquals(1, other.size());
        assertEquals(anyone.id, other.get(0).id);
        assertEquals(1, Rules.event(env, Rules.CALL, "").size());
        assertEquals(dad.id, Rules.event(env, Rules.CALL, "052-7654321").get(0).id);

        // התראה: מהשולח (בכותרת), מהאפליקציה (לפי החבילה), ולא משם האפליקציה בטקסט
        List<Rules.Rule> fromRachel = Rules.event(env, Rules.NOTIF, "com.whatsapp\nWhatsApp\nרחל לוי\nמה נשמע");
        assertEquals(2, fromRachel.size());
        List<Rules.Rule> sms = Rules.event(env, Rules.NOTIF, "com.android.mms\nהודעות\nרחל לוי\nמה נשמע");
        assertEquals(1, sms.size());
        assertEquals(rachel.id, sms.get(0).id);
        assertTrue(Rules.event(env, Rules.NOTIF, "com.android.mms\nהודעות\nמשה כהן\nוואטסאפ לא עובד").isEmpty());

        // "תקריא אותה" = ההתראה שהפעילה את הכלל; "תגיד מי מתקשר" = השיחה
        Reply read = Rules.eventReply(rachel, "com.android.mms\nהודעות\nרחל לוי\nמה נשמע");
        assertNotNull(read);
        assertEquals("הודעה מרחל לוי", read.title);
        assertEquals("מה נשמע", read.text);
        assertTrue(read.aloud);
        assertEquals("שיחה נכנסת", Rules.eventReply(anyone, "0509999999").text);
        assertNull(Rules.eventReply(dad, "052-7654321"));
    }

    @Test
    public void reminderActionFiresNow() {
        Rules.Rule r = parse("חצי שעה אחרי שאני מחבר את המטען תזכיר לי לנתק אותו");
        assertEquals("לנתק אותו", Rules.reminderText(r));
        r.action = "תזכיר לי שצריך לכבות את הדוד";
        assertEquals("צריך לכבות את הדוד", Rules.reminderText(r));
        // תזכורת עם זמן משלה - בקשה רגילה לעוזר
        r.action = "תזכיר לי מחר בשמונה לקנות חלב";
        assertNull(Rules.reminderText(r));
        r.action = "תדליק את הפנס";
        assertNull(Rules.reminderText(r));
    }

    /** הפעולות שבדוגמאות (README, עזרה) - בקשות שהעוזר מבין. */
    @Test
    public void exampleActionsAreUnderstood() {
        String[] said = {"כשאני מנתק את הטלפון מהמטען תגיד לי כמה סוללה יש", "כשאבא מתקשר תדליק את הפנס",
                "כשהטעינה נגמרת תחכה רבע שעה ותגיד לי מה השעה", "כשהטלפון מתחיל להיטען תשלח לאבא שאני בדרך"};
        for (String s : said) {
            Rules.Rule r = parse(s);
            assertNotNull(s, r);
            assertNotNull(s, r.trigger);
            Reply reply = ExamplesTest.askRules(r.action);
            assertFalse(s + " -> " + r.action + " -> " + reply.title, "לא הבנתי".equals(reply.title) || reply.error);
        }
    }

    @Test
    public void typoInTrigger() {
        FakeEnv env = ExamplesTest.env();
        Rules.Rule r = save(new Brain(env), env, "כשהטלפון מתחיל להיתען תדליק את הפנס");
        assertEquals(Rules.CHARGE_ON, r.trigger);
        assertEquals("תדליק את הפנס", r.action);
    }

    @Test
    public void unknownContactIsNotSaved() {
        FakeEnv env = ExamplesTest.env();
        Brain b = new Brain(env);
        Reply r = b.handle("כשזלמן מתקשר תדליק את הפנס");
        assertFalse(r.text, r.text.startsWith("לשמור"));
        b.handle("כן");
        assertTrue(Rules.load(env).isEmpty());
    }

    @Test
    public void rescheduleAfterBoot() {
        FakeEnv env = ExamplesTest.env();
        Brain b = new Brain(env);
        save(b, env, "כשהטלפון מתחיל להיטען, אחרי חצי שעה תזכיר לי לנתק");
        save(b, env, "כשהטלפון מתנתק מהמטען, אחרי שעה תגיד לי מה השעה");
        Rules.event(env, Rules.CHARGE_ON, "");
        Rules.event(env, Rules.CHARGE_OFF, "");
        env.scheduled.clear();
        // אחרי 45 דקות כבוי: הראשון פוספס (לפני רבע שעה) - בעוד דקה; השני עוד לא הגיע - בזמנו
        long start = env.now().getTimeInMillis();
        env.advance(45);
        Rules.rescheduleAll(env);
        assertEquals(Long.valueOf(env.now().getTimeInMillis() + 60000L), env.scheduled.get(Rules.ALARM_BASE + 1));
        assertEquals(Long.valueOf(start + 60 * 60000L), env.scheduled.get(Rules.ALARM_BASE + 2));
        // פוספס לפני יותר משעה - לא מפעילים באיחור
        env.scheduled.clear();
        env.advance(180);
        Rules.rescheduleAll(env);
        assertTrue(env.scheduled.isEmpty());
        assertEquals("", env.pref("rules_due", ""));
    }
}
