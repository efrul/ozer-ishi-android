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

    /** ליומן האבחון: כל תשובה יודעת מאיזה כלל באה (Reply.origin), עד הכניסה למוח. */
    @Test
    public void replyKnowsWhichRuleAnswered() {
        Reply r = say("מה השעה");
        assertNotNull(r.origin);
        assertTrue(r.origin, r.origin.startsWith("TimeSkills."));
        assertTrue(r.origin, r.origin.contains("Brain.handleInner"));
        Reply c = say("תתקשר למשה");
        assertTrue(c.origin, c.origin.startsWith("CommSkills."));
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

    // ---------- ניווט ומפות ----------

    private void navApps() {
        env.navApps.add(new Env.App("Waze", NavApps.WAZE));
        env.navApps.add(new Env.App("מפות", NavApps.GOOGLE));
        env.navApps.add(new Env.App("Moovit", NavApps.MOOVIT));
        env.navApps.add(new Env.App("OsmAnd", "net.osmand.plus"));
    }

    /** {יעד, מוצא, אופן, חבילה, קואורדינטות יעד, קואורדינטות מוצא} של פעולת הניווט שמתבצעת מיד. */
    private String[] nav(String s) {
        Reply r = say(s);
        Action a = null;
        for (Action x : r.actions) if (Action.NAVIGATE.equals(x.kind) && x.label == null) a = x;
        assertNotNull("אין ניווט: " + s, a);
        String[] p = (a.arg + "|||||").split("\\|", -1);
        return new String[]{p[0], p[1], p[2], p[3], p[4], p[5]};
    }

    @Test
    public void navigateFromMyLocation() {
        navApps();
        String[] p = nav("ניווט מהמיקום שלי לירושלים");
        assertEquals("ירושלים", p[0]);
        assertEquals("", p[1]);                 // מהמיקום שלי = המיקום הנוכחי
        assertEquals(NavApps.WAZE, p[3]);       // ברכב, בלי מוצא אחר - Waze
        assertEquals("ירושלים", nav("נווט לירושלים")[0]);
        assertEquals("ירושלים", nav("תנווט אותי לירושלים מהמיקום שלי")[0]);
        assertEquals("", nav("איך מגיעים מכאן לחיפה")[1]);
    }

    @Test
    public void navigateFromPlaceToPlace() {
        navApps();
        String[] p = nav("נווט מתל אביב לירושלים");
        assertEquals("ירושלים", p[0]);
        assertEquals("תל אביב", p[1]);
        assertEquals(NavApps.GOOGLE, p[3]);     // רק מפות Google מקבלות מוצא בטקסט
        assertEquals("ראשון לציון", nav("איך מגיעים מלוד לראשון לציון")[0]);
        assertEquals("לוד", nav("איך מגיעים מלוד לראשון לציון")[1]);
    }

    @Test
    public void navigateModesAndApps() {
        navApps();
        String[] p = nav("נווט לחיפה בתחבורה ציבורית");
        assertEquals("transit", p[2]);
        assertEquals(NavApps.MOOVIT, p[3]);     // תחבורה ציבורית + עיר מוכרת (יש קואורדינטות)
        assertFalse(p[4].isEmpty());
        p = nav("נווט לכותל ברגל");
        assertEquals("w", p[2]);
        assertEquals(NavApps.GOOGLE, p[3]);
        assertEquals("כותל", p[0]);
        // שם אפליקציה - בכל מקום במשפט
        assertEquals(NavApps.MOOVIT, nav("נווט לירושלים עם מוביט")[3]);
        assertEquals("net.osmand.plus", nav("נווט באוסמנד לצפת")[3]);
        assertEquals("צפת", nav("נווט באוסמנד לצפת")[0]);
        // "בחולון" אינו שם של אפליקציה - נשאר חלק מהיעד
        assertEquals("קניון בחולון", nav("נווט לקניון בחולון")[0]);
        // שאר האפליקציות - כפתורים
        Reply r = say("נווט לנתניה");
        int chips = 0;
        for (Action a : r.actions) if (Action.NAVIGATE.equals(a.kind) && a.label != null) chips++;
        assertEquals(3, chips);
    }

    @Test
    public void navigationDefaultApp() {
        navApps();
        Reply set = say("מעכשיו תנווט עם מוביט");
        assertFalse(set.error);
        assertEquals(NavApps.MOOVIT, env.prefs.get(NavApps.PREF));
        assertEquals(NavApps.MOOVIT, nav("נווט לבני ברק")[3]);
        // הקבועה לא יודעת מסלול ממקום אחר בלי קואורדינטות - נבחרת אחרת, והתשובה אומרת
        assertEquals(NavApps.GOOGLE, nav("נווט מהקניון לרחוב הרצל")[3]);
        say("תנווט לפי הבקשה");
        assertNull(env.prefs.get(NavApps.PREF));
        assertTrue(say("מעכשיו תנווט עם סייגיק").error); // לא מותקנת
    }

    @Test
    public void navigateHome() {
        navApps();
        Reply r = say("נווט הביתה");
        assertTrue(r.error);                    // אין כתובת בית
        assertNotNull(r.find(Action.OUR_SETTINGS));
        env.prefs.put("home_address", "הרצל 5 חולון");
        assertEquals("הרצל 5 חולון", nav("נווט הביתה")[0]);
        assertEquals("הרצל 5 חולון", nav("קח אותי לבית")[0]);
        assertEquals("בית שמש", nav("נווט לבית שמש")[0]);
    }

    @Test
    public void mapSearchAndShow() {
        navApps();
        Action a = say("איפה תחנת הדלק הקרובה").find(Action.MAP);
        assertNotNull(a);
        assertEquals("תחנת הדלק|" + NavApps.GOOGLE, a.arg);
        assertEquals("סופר|" + NavApps.GOOGLE, say("איפה הסופר הכי קרוב").find(Action.MAP).arg);
        assertEquals("בית מרקחת|" + NavApps.GOOGLE, say("חפש לי בית מרקחת קרוב").find(Action.MAP).arg);
        assertEquals("חיפה|" + NavApps.GOOGLE, say("הראה את חיפה במפה").find(Action.MAP).arg);
        assertEquals("צפת|" + NavApps.GOOGLE, say("מפה של צפת").find(Action.MAP).arg);
        // לא מקום
        assertNull(say("איפה המניין הקרוב").find(Action.MAP));
        assertNull(say("מתי החג הקרוב").find(Action.MAP));
    }

    @Test
    public void navigateAppAsVerbAndBareDestination() {
        navApps();
        String[] p = nav("וייז לחיפה");
        assertEquals("חיפה", p[0]);
        assertEquals(NavApps.WAZE, p[3]);
        p = nav("תפתח את מוביט לתל אביב");
        assertEquals("תל אביב", p[0]);
        assertEquals(NavApps.MOOVIT, p[3]);
        assertEquals(NavApps.GOOGLE, nav("גוגל מפות מתל אביב לחיפה")[3]);
        assertEquals("ירושלים", nav("ניווט ירושלים")[0]);
        assertEquals("לוד", nav("ניווט לוד")[0]);           // ה-ל' חלק מהשם
        assertEquals("לוד", nav("נווט ללוד")[0]);
        assertEquals("חיפה", nav("תנווט בבקשה לחיפה")[0]);
        // בלי יעד - פותחים את האפליקציה; "תפתח וייז" לבד - לא ניווט
        Action open = say("נווט עם וייז").find(Action.OPEN_APP);
        assertNotNull(open);
        assertEquals(NavApps.WAZE, open.arg);
        assertNull(say("תפתח וייז").find(Action.NAVIGATE));
        assertNull(say("גוגל מה השעה").find(Action.NAVIGATE));
        assertNull(say("דרך לחסוך בסוללה").find(Action.NAVIGATE));
        // "מן הבית", "אל הכותל"
        env.prefs.put("home_address", "הרצל 5 חולון");
        assertEquals("הרצל 5 חולון", nav("נווט מן הבית לחיפה")[1]);
        assertTrue(say("נווט אל הכותל").speech.startsWith("פותח ניווט אל הכותל"));
        // "בתור אפליקציית ניווט" - לא כינוי לאיש קשר
        say("תקבע את וייז בתור אפליקציית ניווט");
        assertEquals(NavApps.WAZE, env.prefs.get(NavApps.PREF));
        // מילה של כלל אחר בתוך היעד לא חוטפת את הבקשה
        assertEquals("רחוב הפנס", nav("נווט לרחוב הפנס")[0]);
    }

    @Test
    public void navigateOsmAndAndOrganicMaps() {
        env.navApps.add(new Env.App("OsmAnd+", "net.osmand.plus"));
        env.navApps.add(new Env.App("Organic Maps", NavApps.ORGANIC));
        // מוצא ויעד בערים מוכרות - עוברים ל-OsmAnd עם הקואורדינטות של שניהם
        String[] p = nav("נווט מתל אביב לירושלים");
        assertEquals("net.osmand.plus", p[3]);
        assertEquals("תל אביב", p[1]);
        assertFalse(p[4].isEmpty());
        assertFalse(p[5].isEmpty());
        // מוצא לא מוכר: התשובה אומרת מה העוזר לא מעביר - לא שהאפליקציה לא יודעת
        Reply r = say("נווט מהקניון לחיפה");
        assertTrue(r.text, r.text.contains("רק כשהיא עיר מוכרת"));
        assertFalse(r.text.contains("מקבלת רק יעד"));
        // בשם, עם אופן נסיעה
        p = nav("נווט לחיפה ברגל עם אורגניק מאפס");
        assertEquals(NavApps.ORGANIC, p[3]);
        assertEquals("w", p[2]);
        // הקבועה OsmAnd, אבל בתחבורה ציבורית - Moovit
        env.navApps.add(new Env.App("Moovit", NavApps.MOOVIT));
        env.prefs.put(NavApps.PREF, "net.osmand.plus");
        assertEquals(NavApps.MOOVIT, nav("נווט לחיפה בתחבורה ציבורית")[3]);
        assertEquals("net.osmand.plus", nav("נווט לצפת")[3]);
    }

    @Test
    public void explicitReadAloudIsSpokenEvenWhenTyped() {
        assertTrue(say("הקרא את ההודעות").aloud);
        assertTrue(say("תקרא לי את הפתקים").aloud);
        assertTrue(say("תקריא לאט יותר").aloud);
        // "תקרא ל..." = לקרוא למישהו, לא להקריא
        assertFalse(say("תקרא לאבא").aloud);
        assertFalse(say("מה השעה").aloud);
        assertTrue(say("חזור על זה").aloud);
        // בהכתבה "הקרא..." הוא טקסט שנכתב
        say("הכתבה");
        assertFalse(say("הקרא את זה בקול רם").aloud);
    }

    @Test
    public void screenHintsCallNumbersShownOnScreen() {
        List<ScreenHints.Hint> h = ScreenHints.of("מרפאת הכרמל\nטלפון: 04-8123456\nנייד ‎+972-52-765-4321\n"
                + "לבירורים *2421\nפקס 04-8123456");
        assertEquals("הקרא את המסך", h.get(0).request);
        assertEquals(1 + ScreenHints.MAX_PHONES, h.size());
        assertEquals("חיוג ל-04-8123456", h.get(1).label);
        assertEquals("תתקשר למספר 048123456", h.get(1).request);
        assertEquals("תתקשר למספר 0527654321", h.get(2).request);
        // לחיצה על הצעה = בקשה רגילה, עם שאלת אישור לפני החיוג
        Reply r = say(h.get(2).request);
        assertTrue(r.ask);
        assertEquals("0527654321", digits(r.find(Action.CONFIRM).arg));
        assertEquals(List.of("*2421", "1800500600"), ScreenHints.phones("שירות לקוחות *2421 או 1-800-500-600"));
        assertEquals("*2421", say("תתקשר למספר *2421").find(Action.CONFIRM).arg);
        // ספרות שהן חלק ממספר אחר (כרטיס, תאריך, שעה) - לא מספר טלפון
        assertTrue(ScreenHints.phones("כרטיס 4580012345678901, תאריך 02-12-2026, שעה 08:30").isEmpty());
        // בלי טקסט מהמסך (קיצורי הנגישות כבויים) - רק הקראה
        assertEquals(1, ScreenHints.of(null).size());
    }
}
