package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

/** ניתוב בקשות: איזה כלל "זוכה" בכל ביטוי, אישורים, מצבים ופקודות של המשתמש. */
public class BrainTest {
    private FakeEnv env;
    private Brain brain;

    @BeforeClass
    public static void israel() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"));
    }

    @Before
    public void setUp() {
        env = new FakeEnv(2026, Calendar.DECEMBER, 9, 5, 0); // יום רביעי, 5:00 בבוקר
        env.contacts.add(new Env.Contact("משה כהן", "050-1234567"));
        env.contacts.add(new Env.Contact("רחל לוי", "054-1112222"));
        env.contacts.add(new Env.Contact("אבא", "052-7654321"));
        env.apps.add(new Env.App("רדיו FM", "com.example.radio"));
        env.apps.add(new Env.App("WhatsApp", "com.whatsapp"));
        env.apps.add(new Env.App("מחשבון", "com.example.calc"));
        brain = new Brain(env);
    }

    private Reply say(String s) {
        Reply r = brain.handle(s);
        System.out.println(s + " -> " + r);
        assertNotNull(r);
        return r;
    }

    private static String digits(String s) {
        return s.replaceAll("\\D", "");
    }

    @Test
    public void time() {
        Reply r = say("מה השעה");
        assertEquals("5:00", r.hero);
        assertEquals("time", r.icon);
        assertEquals("5:00", say("חזור על זה").hero);
    }

    @Test
    public void callAsksThenCalls() {
        Reply r = say("תתקשר למשה");
        assertTrue(r.ask);
        assertTrue(r.title.contains("משה כהן"));
        assertNotNull(r.find(Action.CONFIRM));
        assertTrue(brain.wantsListen());
        Reply yes = say("כן");
        Action call = yes.find(Action.CALL);
        assertNotNull(call);
        assertTrue(call.auto());
        assertEquals("0501234567", digits(call.arg));
        assertFalse(brain.wantsListen());
    }

    @Test
    public void callCancelledByNoOrNewRequest() {
        say("תתקשר למשה");
        Reply no = say("לא");
        assertNull(no.find(Action.CALL));
        assertFalse(brain.hasPending());
        say("תתקשר לרחל");
        assertEquals("5:00", say("מה השעה").hero);
        assertNull(brain.pendingCall);
    }

    @Test
    public void callNeedsContactsPermission() {
        env.denied.add(Env.CONTACTS);
        Reply r = say("תתקשר למשה");
        Action p = r.find(Action.PERMIT);
        assertNotNull(p);
        assertTrue(p.arg.startsWith(Env.CONTACTS + "|"));
    }

    @Test
    public void smsNameAndBody() {
        Reply r = say("שלח הודעה למשה שאני מאחר");
        assertTrue(r.title.contains("משה כהן"));
        assertEquals("אני מאחר", brain.pendingSmsText);
        say("כן");
        assertEquals(1, env.sent.size());
        assertEquals("0501234567|אני מאחר", env.sent.get(0));
    }

    @Test
    public void whatsappOpensChat() {
        Reply r = say("שלח בוואטסאפ לאבא שאני בדרך");
        Action v = r.find(Action.VIEW);
        assertNotNull(v);
        assertTrue(v.arg, v.arg.startsWith("whatsapp://send?phone=972527654321&text="));
    }

    @Test
    public void reminderInMinutes() {
        say("תזכיר לי בעוד עשר דקות לקנות חלב");
        List<Reminders.Item> all = Reminders.all(env);
        assertEquals(1, all.size());
        assertEquals(env.now().getTimeInMillis() + 10 * 60000L, all.get(0).at);
        assertTrue(all.get(0).text.contains("חלב"));
        assertEquals(Long.valueOf(all.get(0).at), env.scheduled.get(all.get(0).id));
    }

    @Test
    public void reminderOnWeekday() {
        say("תזכיר לי ביום שישי בשמונה בבוקר לקנות פרחים");
        List<Reminders.Item> all = Reminders.all(env);
        assertEquals(1, all.size());
        Calendar at = env.now();
        at.setTimeInMillis(all.get(0).at);
        assertEquals(Calendar.FRIDAY, at.get(Calendar.DAY_OF_WEEK));
        assertEquals(11, at.get(Calendar.DAY_OF_MONTH));
        assertEquals(8, at.get(Calendar.HOUR_OF_DAY));
        assertTrue(all.get(0).text.contains("פרחים"));
    }

    @Test
    public void notes() {
        say("רשום פתק לקנות לחם");
        List<Notes.Note> all = Notes.all(env);
        assertEquals(1, all.size());
        assertEquals("לקנות לחם", all.get(0).text);
        assertTrue(say("מה רשמתי").text.contains("לקנות לחם"));
    }

    @Test
    public void shoppingList() {
        say("תוסיף חלב לרשימת הקניות");
        assertEquals(Collections.singletonList("חלב"), Notes.shopping(env));
        say("קניתי חלב");
        assertTrue(Notes.shopping(env).isEmpty());
    }

    @Test
    public void listMode() {
        say("רשימה חדשה");
        assertNotNull(brain.listItems);
        assertTrue(brain.isContinue("עגבניות"));
        Reply line = say("עגבניות");
        assertTrue(line.append);
        say("מלפפונים");
        say("סיים");
        assertNull(brain.listItems);
        assertEquals("רשימה: עגבניות, מלפפונים", Notes.all(env).get(0).text);
    }

    @Test
    public void dictationSavesFile() {
        say("הכתבה");
        say("שלום לכולם");
        Reply r = say("עצור הכתבה");
        Action save = r.find(Action.SAVE);
        assertNotNull(save);
        assertTrue(save.arg, save.arg.startsWith("הכתבות/"));
        assertTrue(save.arg, save.arg.contains("שלום לכולם"));
        assertNull(brain.listItems);
    }

    @Test
    public void alarmAndTimer() {
        Reply a = say("תעיר אותי בשש וחצי");
        assertEquals("6:30", a.hero);
        assertTrue(a.find(Action.ALARM).arg.startsWith("6|30|"));
        Reply t = say("טיימר לרבע שעה");
        assertTrue(t.find(Action.TIMER).arg.startsWith("900|"));
    }

    @Test
    public void alarmOnFarDayRingsOnce() {
        // אפליקציית השעון יודעת רק שעה או ימים קבועים בשבוע - ליום רחוק נקבעת תזכורת חד-פעמית עם צלצול
        Reply a = say("תעיר אותי ביום שישי בשבע בבוקר");
        assertNull(a.find(Action.ALARM));
        List<Reminders.Item> all = Reminders.all(env);
        assertEquals(1, all.size());
        Calendar at = env.now();
        at.setTimeInMillis(all.get(0).at);
        assertEquals(Calendar.FRIDAY, at.get(Calendar.DAY_OF_WEEK));
        assertEquals(7, at.get(Calendar.HOUR_OF_DAY));
        assertFalse(all.get(0).repeats());
    }

    @Test
    public void calculator() {
        assertEquals("56", say("כמה זה 7 כפול 8").hero);
    }

    @Test
    public void torch() {
        say("הדלק פנס");
        assertEquals(Boolean.TRUE, env.torchOn);
        say("כבה את הפנס");
        assertEquals(Boolean.FALSE, env.torchOn);
    }

    @Test
    public void emergencyFirst() {
        Reply r = say("חירום");
        assertEquals("error", r.style);
        boolean mda = false;
        for (Action a : r.actions) if (Action.CALL.equals(a.kind) && "101".equals(a.arg)) mda = true;
        assertTrue(mda);
    }

    @Test
    public void emergencyContactFromSettings() {
        // איש קשר שנבחר בהגדרות נשמר כ"שם|מספר" - עובד גם בלי הרשאת אנשי קשר
        env.denied.add(Env.CONTACTS);
        env.prefs.put("emergency", "אמא|052-111 2233");
        Reply r = say("חירום");
        assertTrue(r.text.contains("אמא"));
        boolean callMom = false;
        for (Action a : r.actions) if (Action.CALL.equals(a.kind) && "0521112233".equals(a.arg)) callMom = true;
        assertTrue(callMom);
        assertNotNull(r.find(Action.CONFIRM));
    }

    @Test
    public void notUnderstood() {
        Reply r = say("קשקוש בלבוש מטורף לגמרי");
        assertTrue(r.error);
        assertEquals("לא הבנתי", r.title);
    }

    @Test
    public void userCommandForApp() {
        Reply r = say("כשאני אומר רדיו תפתח את אפליקציית הרדיו");
        assertEquals("פקודה חדשה", r.title);
        List<Commands.Cmd> all = Commands.load(env);
        assertEquals(1, all.size());
        assertEquals(Commands.APP, all.get(0).type);
        assertEquals("com.example.radio", all.get(0).target);
        assertEquals("com.example.radio", say("רדיו").find(Action.OPEN_APP).arg);
        assertEquals("com.example.radio", say("תפתח את רדיו").find(Action.OPEN_APP).arg);
    }

    @Test
    public void userCommandRequest() {
        say("כשאני אומר שיעור תעשה מה הדף היומי");
        Commands.Cmd c = Commands.load(env).get(0);
        assertEquals(Commands.REQUEST, c.type);
        assertEquals("מה הדף היומי", c.target);
        Reply r = say("שיעור");
        assertFalse(r.toString(), r.error);
        assertTrue(r.toString(), r.toString().contains("דף"));
    }

    @Test
    public void namingAndUndo() {
        say("כשאני אומר רדיו תפתח את אפליקציית הרדיו");
        Reply ask = say("הוסף שם לפקודה רדיו");
        assertTrue(ask.ask);
        assertTrue(brain.wantsListen());
        Reply saved = say("מוזיקה שקטה");
        assertEquals("השם נשמר", saved.title);
        assertEquals(2, Commands.load(env).get(0).names.size());
        assertEquals("com.example.radio", say("מוזיקה שקטה").find(Action.OPEN_APP).arg);
        // ביטול מיד אחרי שמירת שם מוחק אותו
        say("הוסף שם לפקודה רדיו");
        say("שירים");
        say("ביטול");
        assertEquals(2, Commands.load(env).get(0).names.size());
    }

    @Test
    public void namingIgnoresReservedAndQuestions() {
        say("כשאני אומר רדיו תפתח את אפליקציית הרדיו");
        say("הוסף שם לפקודה רדיו");
        assertEquals("5:00", say("מה השעה").hero); // שאלה - לא שם
        assertEquals(1, Commands.load(env).get(0).names.size());
        say("הוסף שם לפקודה רדיו");
        assertEquals("error", say("חירום").style); // חירום - לעולם לא שם
        assertEquals(1, Commands.load(env).get(0).names.size());
    }

    @Test
    public void macroByName() {
        env.macroApp = true;
        Reply r = say("הפעל מאקרו לילה");
        assertFalse(r.error);
        assertEquals("לילה||null", env.macros.get(0));
    }
}
