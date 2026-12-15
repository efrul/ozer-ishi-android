package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import il.ozer.assistant.zim.ZimFile;

/**
 * כל מה שהבינה צריכה מהמכשיר. במכשיר - sys.AndroidEnv; בבדיקות - מימוש מזויף בזיכרון.
 * ברירות המחדל = "לא זמין", כך שמימוש חלקי עדיין עובד.
 */
public interface Env {
    // מפתחות הרשאה (הממשק ממיר להרשאות אנדרואיד)
    String CONTACTS = "contacts", PHONE = "phone", CALLLOG = "calllog", SMS = "sms", CALENDAR = "calendar",
            LOCATION = "location", MIC = "mic", CAMERA = "camera", NOTIFY = "notify";

    // ---------- נתונים ----------
    final class Contact {
        public final String name;
        public final List<String> numbers = new ArrayList<>();

        public Contact(String name, String... numbers) {
            this.name = name;
            for (String n : numbers) this.numbers.add(n);
        }
    }

    final class Call {
        public static final int IN = 1, OUT = 2, MISSED = 3, REJECTED = 5;
        public final String name, number;
        public final int type;
        public final long time;

        public Call(String name, String number, int type, long time) {
            this.name = name;
            this.number = number;
            this.type = type;
            this.time = time;
        }

        public String who() {
            if (name != null && !name.isEmpty()) return name;
            return number == null || number.isEmpty() ? "מספר חסוי" : number;
        }
    }

    final class Sms {
        public final String name, number, body;
        public final long time;
        public final boolean read;

        public Sms(String name, String number, String body, long time, boolean read) {
            this.name = name;
            this.number = number;
            this.body = body;
            this.time = time;
            this.read = read;
        }

        public String who() {
            return name != null && !name.isEmpty() ? name : number;
        }
    }

    final class CalEvent {
        public final String title;
        public final long begin, end;
        public final boolean allDay;

        public CalEvent(String title, long begin, long end, boolean allDay) {
            this.title = title;
            this.begin = begin;
            this.end = end;
            this.allDay = allDay;
        }
    }

    final class App {
        public final String label, pkg;

        public App(String label, String pkg) {
            this.label = label;
            this.pkg = pkg;
        }
    }

    final class Notif {
        public final String key, app, title, text;
        public final long time;
        public final boolean canReply;

        public Notif(String key, String app, String title, String text, long time, boolean canReply) {
            this.key = key;
            this.app = app;
            this.title = title;
            this.text = text;
            this.time = time;
            this.canReply = canReply;
        }
    }

    final class Minyan {
        public final String prayer, time, day, shul, nusach, profile;
        public final int minutes;

        public Minyan(String prayer, String time, String day, String shul, String nusach, int minutes, String profile) {
            this.prayer = prayer;
            this.time = time;
            this.day = day;
            this.shul = shul;
            this.nusach = nusach;
            this.minutes = minutes;
            this.profile = profile;
        }
    }

    final class Place {
        public final int slot;
        public final String label;
        public final boolean active;

        public Place(int slot, String label, boolean active) {
            this.slot = slot;
            this.label = label;
            this.active = active;
        }
    }

    // ---------- זמן, אחסון, הגדרות ----------
    Calendar now();

    /** שעון מונוטוני (מילישניות). */
    default long elapsed() {
        return System.nanoTime() / 1000000;
    }

    /** קובץ טקסט פרטי של האפליקציה, או null. */
    String read(String name);

    void write(String name, String text);

    String pref(String key, String def);

    void setPref(String key, String value);

    default boolean granted(String perm) {
        return false;
    }

    /**
     * מודל ההבנה ({@link LlmFallback}): הפלט שלו לבקשה - קריאה בכל שורה ({@link LlmCalls}) - או null כשאין מודל,
     * הוא כבוי בהגדרות או שלא ענה בזמן.
     */
    default String llm(String text) {
        return null;
    }

    default void log(String msg) {
    }

    // ---------- אנשים ----------
    default List<Contact> contacts() {
        return new ArrayList<>();
    }

    default List<Call> calls(int max) {
        return new ArrayList<>();
    }

    default List<Sms> messages(boolean unreadOnly, int max) {
        return new ArrayList<>();
    }

    /** האם אפשר לשלוח SMS ישירות (יש טלפון והרשאה). */
    default boolean canSms() {
        return false;
    }

    /** null = נשלח; אחרת הודעת שגיאה. */
    default String sendSms(String number, String text) {
        return "אין אפשרות לשלוח הודעות במכשיר הזה";
    }

    // ---------- יומן ותזכורות ----------
    /** אירועים ביומן הטלפון, או null אם אין יומן/הרשאה. */
    default List<CalEvent> events(long from, long to) {
        return null;
    }

    default void schedule(int id, long at, String text) {
    }

    default void unschedule(int id) {
    }

    // ---------- מכשיר ----------
    /** {אחוזים, בטעינה 0/1}, או null. */
    default int[] battery() {
        return null;
    }

    /** null = הצליח; אחרת הודעה. */
    default String torch(boolean on) {
        return "אין פנס במכשיר";
    }

    /** mode: 0 שקט, 1 רטט, 2 רגיל. null = הצליח; "dnd" = צריך גישה ל"נא לא להפריע"; אחרת הודעה. */
    default String ringer(int mode) {
        return "לא זמין";
    }

    /** stream: music / ring / alarm. dir: -1, +1, 2 = מקסימום, 0 = רק לקרוא, -2 = השתקה. מחזיר אחוזים או -1. */
    default int volume(String stream, int dir) {
        return -1;
    }

    /** קביעת עוצמה באחוזים. מחזיר את העוצמה החדשה, או -1. */
    default int setVolume(String stream, int pct) {
        return -1;
    }

    /** האם יש לעוזר גישה ל"נא לא להפריע" (נדרש גם להשתקה). */
    default boolean dndAccess() {
        return false;
    }

    /** האם "נא לא להפריע" פועל עכשיו. */
    default boolean dndOn() {
        return false;
    }

    /** הפעלה/כיבוי של "נא לא להפריע". null = הצליח; "access" = צריך אישור. */
    default String dnd(boolean on) {
        return "access";
    }

    /** pct >= 0: קובע בהירות. מחזיר את הבהירות באחוזים, -1 לא זמין, -2 צריך אישור לשינוי הגדרות. */
    default int brightness(int pct) {
        return -1;
    }

    /** {פנוי, סה"כ} בבתים, או null. */
    default long[] storage() {
        return null;
    }

    /** "on"/"off"/"connected:שם" או null. */
    default String wifi() {
        return null;
    }

    default String bluetooth() {
        return null;
    }

    default List<App> apps() {
        return new ArrayList<>();
    }

    /** אפליקציות מותקנות שמקבלות יעד לניווט (כל מי שמטפל ב-geo:, ועוד אפליקציות ניווט מוכרות). */
    default List<App> navApps() {
        return new ArrayList<>();
    }

    /** {רוחב, אורך, דיוק במטרים, זמן}, או null. */
    default double[] lastLocation() {
        return null;
    }

    default String clipboard() {
        return null;
    }

    // ---------- מדיה, התראות, מסך ----------
    /** cmd: play, pause, toggle, next, prev, stop. null = הצליח; "access" = צריך גישה להתראות; אחרת הודעה. */
    default String media(String cmd) {
        return "access";
    }

    default String nowPlaying() {
        return null;
    }

    default boolean notifAccess() {
        return false;
    }

    default List<Notif> notifications() {
        return new ArrayList<>();
    }

    default String replyNotif(String key, String text) {
        return "לא זמין";
    }

    default boolean screenService() {
        return false;
    }

    /** back, home, recents, notifications, quick, lock, screenshot, power. null = בוצע. */
    default String global(String action) {
        return "service";
    }

    default String screenText() {
        return null;
    }

    // ---------- מובידוס: תחבורה ציבורית ----------

    /** האם מובידוס מותקנת במכשיר, בגרסה שיש בה ממשק לאפליקציות אחרות. */
    default boolean moovidosApp() {
        return false;
    }

    /**
     * שאילתה לממשק של מובידוס (גרסת-ממשק 1): מחרוזת JSON -> מחרוזת ה-JSON שחזרה ({"ok":true,"data":...} או
     * {"ok":false,"error":...}), או null כשלא הגיעה תשובה (לא מותקנת, לא ענתה בזמן). חוסם - רק מתהליכון המוח.
     */
    default String moovidos(String query) {
        return null;
    }

    // ---------- אנציקלופדיה, מניינים, מאקרו ----------
    /** ספר (קובץ ZIM פתוח): ויקיפדיה, ויקימילון, ויקיטקסט... */
    final class Book {
        public final String name;
        public final ZimFile zim;

        public Book(String name, ZimFile zim) {
            this.name = name;
            this.zim = zim;
        }
    }

    default List<Book> books() {
        return new ArrayList<>();
    }

    /** null = האפליקציה "מניינים קרובים" לא מותקנת או ישנה. */
    default List<Place> minyanPlaces() {
        return null;
    }

    default List<Minyan> nextMinyans(int slot, String prayer, int count) {
        return null;
    }

    default boolean minyanApp() {
        return false;
    }

    default boolean macroApp() {
        return false;
    }

    /**
     * כרטיסי כלים מאפליקציות מותקנות ({@link Tools}): {חבילה, שם האפליקציה, JSON}. אפליקציה מפרסמת אותם ב-receiver
     * עם הפעולה il.ozer.assistant.TOOLS ו-meta-data בשם il.ozer.assistant.tools שמצביע על קובץ ב-res/raw.
     */
    default List<String[]> appTools() {
        return new ArrayList<>();
    }

    /** null = נשלח; אחרת הודעה. */
    default String sendMacro(String name, String text, String replyId) {
        return "מאקרו דרואיד לא מותקן";
    }

    default boolean camera() {
        return false;
    }

    /** נתיב התמונה האחרונה שצולמה דרך העוזר, או null. */
    default String lastPhoto() {
        return null;
    }

    /** הפעלה מחדש של תזמון "מצב לילה" אחרי שינוי בהגדרות. */
    default void applyNight() {
    }

    default boolean telephony() {
        return true;
    }

    /** קבצי הקלטות (חדש קודם): {שם, נתיב, משך בשניות}. */
    default List<String[]> memos() {
        return new ArrayList<>();
    }
}
