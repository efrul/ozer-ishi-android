package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * הדוגמאות של {@link Examples}: כל אחת מגיעה לכישור שלה, וגרסאות שלהן עם שגיאות הקלדה, ניסוח אחר
 * ומילים צמודות עדיין מובנות ({@link Fix}, {@link Sim}, {@link Learned}). הסף נועד לתפוס ירידה, לא לקבוע תקרה.
 */
public class ExamplesTest {
    @BeforeClass
    public static void israel() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"));
    }

    static FakeEnv env() {
        FakeEnv env = new FakeEnv(2026, Calendar.DECEMBER, 9, 5, 0);
        env.contacts.add(new Env.Contact("משה כהן", "050-1234567"));
        env.contacts.add(new Env.Contact("רחל לוי", "054-1112222"));
        env.contacts.add(new Env.Contact("אבא", "052-7654321"));
        env.apps.add(new Env.App("רדיו FM", "com.example.radio"));
        env.apps.add(new Env.App("WhatsApp", "com.whatsapp"));
        return env;
    }

    static Reply ask(String s) {
        return new Brain(env()).handle(s);
    }

    /** בלי תיקון שגיאות: הכלל עצמו מבין. */
    static Reply askRules(String s) {
        Brain b = new Brain(env());
        b.noRescue = true;
        return b.handle(s);
    }

    static boolean reaches(Reply r, Examples.Skill k) {
        return !"לא הבנתי".equals(r.title) && (k.icon == null || k.icon.equals(r.icon));
    }

    @Test
    public void everyExampleReachesItsSkill() {
        List<String> bad = new ArrayList<>();
        for (Examples.Skill k : Examples.ALL) {
            // דוגמה שמובנת רק דרך התיקון מסתירה כלל שבור
            for (String e : k.examples) {
                Reply r = askRules(e);
                if (!reaches(r, k)) bad.add(k.id + ": " + e + " -> " + r.icon + " / " + r.title);
            }
            if (k.tap != null) {
                Reply r = askRules(k.tap);
                if ("לא הבנתי".equals(r.title)) bad.add(k.id + " tap: " + k.tap);
            }
        }
        if (!bad.isEmpty()) fail("דוגמאות שלא הגיעו לכישור שלהן:\n" + String.join("\n", bad));
    }

    // ---------- גרסאות עם שגיאות ----------

    private static final String[] KEYS = {"  קראטוןםפ", "שדגכעיחלךף", "זסבהנמצתץ "};

    private static char neighbor(char c) {
        for (String row : KEYS) {
            int i = row.indexOf(c);
            if (i < 0 || c == ' ') continue;
            if (i + 1 < row.length() && row.charAt(i + 1) != ' ') return row.charAt(i + 1);
            if (i > 0 && row.charAt(i - 1) != ' ') return row.charAt(i - 1);
        }
        return 0;
    }

    /** המילה שבה השגיאה: הארוכה ביותר (4 אותיות ומעלה) שאינה שם של איש קשר. */
    private static int target(String[] w) {
        int best = -1;
        for (int i = 0; i < w.length; i++) {
            if (!w[i].matches("[א-ת]{4,}") || w[i].matches(".*(משה|רחל|אבא|כהן).*")) continue;
            if (best < 0 || w[i].length() > w[best].length()) best = i;
        }
        return best;
    }

    /** {סוג, גרסה}: השמטה, אות כפולה, היפוך, מקש סמוך, הוספת אות קריאה. */
    static List<String[]> typos(String s) {
        List<String[]> out = new ArrayList<>();
        String[] w = s.split(" ");
        int i = target(w);
        if (i < 0) return out;
        String x = w[i];
        int m = x.length() / 2;
        String[] v = {
                x.substring(0, m) + x.substring(m + 1),
                x.substring(0, m) + x.charAt(m) + x.substring(m),
                x.substring(0, m - 1) + x.charAt(m) + x.charAt(m - 1) + x.substring(m + 1),
                neighbor(x.charAt(m)) == 0 ? null : x.substring(0, m) + neighbor(x.charAt(m)) + x.substring(m + 1),
                x.substring(0, m) + "י" + x.substring(m),
        };
        String[] kinds = {"השמטה", "כפולה", "היפוך", "מקש סמוך", "אם קריאה"};
        for (int k = 0; k < v.length; k++) {
            if (v[k] == null || v[k].equals(x)) continue;
            String[] c = w.clone();
            c[i] = v[k];
            out.add(new String[]{kinds[k], String.join(" ", c)});
        }
        return out;
    }

    @Test
    public void typosStillUnderstood() {
        int total = 0, ok = 0;
        List<String> failed = new ArrayList<>();
        for (Examples.Skill k : Examples.ALL) {
            for (String e : k.examples) {
                for (String[] t : typos(e)) {
                    total++;
                    Reply r = ask(t[1]);
                    if (reaches(r, k)) ok++;
                    else failed.add(t[0] + ": " + t[1] + " (" + k.id + ") -> " + r.icon + " / " + r.title);
                }
            }
        }
        double rate = (double) ok / total;
        System.out.println(String.format(Locale.ROOT, "שגיאות הקלדה: %d/%d מובנות (%.0f%%)", ok, total, rate * 100));
        for (String f : failed) System.out.println("  " + f);
        assertTrue("ירידה בעמידות לשגיאות הקלדה: " + rate, rate >= 0.8);
    }

    // ---------- מקרים מוגדרים ----------

    private static void expect(String said, String icon) {
        Reply r = ask(said);
        System.out.println(said + " -> " + r.icon + " / " + r.title);
        assertNotEquals(said, "לא הבנתי", r.title);
        assertEquals(said, icon, r.icon);
    }

    @Test
    public void commonMistakes() {
        expect("מה השעע", "time");
        expect("מה התאריח העברי", "calendar");
        expect("תתקשק למשה", "call");
        expect("חיג לרחל", "call");
        expect("שלח הודעע למשה שאני מאחר", "sms");
        expect("תזכר לי בעוד רבע שעה לכבות את הגז", "alarm");
        expect("תזכירלי מחר בשמונה לקנות חלב", "alarm");
        expect("מה התזכרות שלי", "alarm");
        expect("טימר לרבע שעה", "timer");
        expect("כמה סולה", "battery");
        expect("הדלק פנז", "flashlight");
        expect("כבה את הפמס", "flashlight");
        expect("נא לא להפריא", "dnd");
        expect("נגן מוזיקע", "music");
        expect("נוט לירושלים", "navigation");
        expect("בוקר טובב", "sun");
        expect("מה ההתרעות שלי", "notifications");
    }

    @Test
    public void correctionKeepsContent() {
        Reply r = ask("תזכר לי בעוד רבע שעה לקנות חלב");
        assertEquals("alarm", r.icon);
        assertTrue(r.text, r.text.contains("לקנות חלב"));
    }

    @Test
    public void namesAreNotCorrected() {
        // "אבי" לא איש קשר ולא מילה מוכרת - אסור שיהפוך ל"אבא" ויחייג למישהו אחר
        FakeEnv e = env();
        e.contacts.add(new Env.Contact("אבי לוי", "053-3334444"));
        Reply r = new Brain(e).handle("תתקשק לאבי");
        assertEquals("call", r.icon);
        assertTrue(r.title, r.title.contains("אבי"));
    }

    /** מה שאין לעוזר מקור בשבילו - רק הצעה לחפש בדפדפן ({@link NluFallback}), בלי לבצע כלום. */
    private static boolean offersBrowserOnly(Reply r) {
        boolean web = false;
        for (Action a : r.actions) {
            if (!Action.WEB.equals(a.kind)) return false;
            web = true;
        }
        return web;
    }

    @Test
    public void unrelatedStaysNotUnderstood() {
        // מזג אוויר ו"איך מכינים..." - המסווג מזהה ומציע חיפוש בדפדפן; העיקר שלא יהפכו לפקודה
        assertTrue(offersBrowserOnly(ask("מה מזג האוויר בפריז")));
        // הזמנות ותשלומים: תשובה כנה שאין לעוזר יכולת כזו (NoSkill) - לא פקודה ולא "לא הבנתי"
        assertEquals(NoSkill.TITLE, ask("תזמין פיצה").title);
        // מילה אמיתית שאינה באוצר המילים לא "מתוקנת" לפקודה
        Reply pay = ask("תשלם את החשבון");                          // לא "תצלם"
        assertEquals(NoSkill.TITLE, pay.title);
        assertTrue(pay.actions.toString(), pay.actions.isEmpty());
        assertTrue(offersBrowserOnly(ask("איך מכינים חביתה")));    // לא "מנינים"
    }

    @Test
    public void unsureFixIsOnlySuggested() {
        // החלפת אות באות אחרת (לא מקש סמוך ולא צליל דומה): לא מבצעים, מציעים.
        // ("כמה סולגה" כבר לא מתאים כאן: המסווג בטוח שזו סוללה ומבצע - NluFallback)
        Reply r = ask("מתי השקיגה");
        assertEquals("לא הבנתי", r.title);
        assertEquals("מתי השקיעה", r.actions.get(0).arg);
    }

    @Test
    public void learnsFromChosenSuggestion() {
        FakeEnv e = env();
        Brain b = new Brain(e);
        // ניסוח שאף כלל לא מכיר וגם המסווג לא בטוח בו ("כמה אחוזים נשארו" - המסווג כבר מבין כסוללה)
        Reply r = b.handle("על מה מדברים בתורה השבוע");
        assertEquals("לא הבנתי", r.title);
        Action pick = null;
        for (Action a : r.actions) if (Action.SAY.equals(a.kind) && "מה פרשת השבוע".equals(a.arg)) pick = a;
        assertNotNull("הצעה לפרשה: " + r.actions, pick);
        assertEquals("book", b.handle(pick.arg).icon);
        // מעכשיו אותו ניסוח מובן בלי לשאול
        assertEquals("book", b.handle("על מה מדברים בתורה השבוע").icon);
        assertEquals("מה פרשת השבוע", Learned.get(e, "על מה מדברים בתורה השבוע"));
        // בקשה אחרת (לא אחת ההצעות) אחרי "לא הבנתי" לא נלמדת
        Reply r2 = b.handle("כמה זמן עד החושך");
        assertEquals("לא הבנתי", r2.title);
        for (Action a : r2.actions) assertNotEquals("תדליק פנס", a.arg);
        b.handle("תדליק פנס");
        assertNull(Learned.get(e, "כמה זמן עד החושך"));
        // "תרשום ללכת לקניות" נשאר פתק, לא פריט ברשימת הקניות
        assertEquals("note", b.handle("תרשום ללכת לקניות").icon);
    }

    @Test
    public void distanceWeights() {
        assertEquals(0.5, Fix.distance("תזכר", "תזכיר", 2), 1e-9);    // אם קריאה
        assertEquals(0.5, Fix.distance("סולה", "סוללה", 2), 1e-9);    // אות כפולה
        assertEquals(0.75, Fix.distance("פמס", "פנס", 2), 1e-9);      // מקש סמוך
        assertEquals(0.5, Fix.distance("להפריא", "להפריע", 2), 1e-9); // א/ע
        assertEquals(0.75, Fix.distance("תזכרות", "תזכורת", 2), 1e-9); // היפוך
        assertTrue(Fix.distance("פיצה", "פנס", 2) > 1);
    }
}
