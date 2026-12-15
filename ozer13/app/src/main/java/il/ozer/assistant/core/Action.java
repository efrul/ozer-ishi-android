package il.ozer.assistant.core;

/**
 * פעולה שמצורפת לתשובה. label == null - מתבצעת מיד כשהתשובה מוצגת; אחרת - כפתור (שבב).
 * הבינה (Brain) לא נוגעת בממשק: היא רק מתארת, והממשק מבצע.
 */
public final class Action {
    /** arg = בקשה לשלוח לעוזר (כפתור הצעה / בחירה). */
    public static final String SAY = "say";
    /** אישור הפעולה שמחכה (חיוג, שליחה, מחיקה). arg = מספר לחיוג אם האישור כבר לא בתוקף. */
    public static final String CONFIRM = "confirm";
    public static final String CANCEL = "cancel";
    /** arg = מספר טלפון. */
    public static final String CALL = "call";
    /** arg = מספר - פתיחת החייגן בלבד. */
    public static final String DIAL = "dial";
    /** arg = "מספר|טקסט" - פתיחת אפליקציית ההודעות עם טקסט מוכן. */
    public static final String SMS_APP = "sms_app";
    /** arg = שם חבילה. */
    public static final String OPEN_APP = "app";
    /** arg = Intent.toUri (קיצורי דרך של המשתמש). */
    public static final String INTENT = "intent";
    /** arg = כתובת לפתיחה (geo:, https:, content:...). */
    public static final String VIEW = "view";
    /** arg = "שעה|דקה|תווית" - שעון מעורר חד-פעמי באפליקציית השעון (ביממה הקרובה). */
    public static final String ALARM = "alarm";
    /** arg = "שניות|תווית" - טיימר באפליקציית השעון. */
    public static final String TIMER = "timer";
    public static final String SHOW_ALARMS = "alarms";
    /** arg = טקסט. */
    public static final String COPY = "copy";
    public static final String SHARE = "share";
    /** arg = מסך הגדרות מערכת: main, wifi, bluetooth, internet, volume, nfc, location, accessibility, notif_access,
     * dnd_access, write_settings, app, tts, assistant, battery, display, sound, data, default_apps, airplane, hotspot,
     * notifications, date, language, storage. */
    public static final String SETTINGS = "settings";
    /** arg = "הרשאה,הרשאה|בקשה לחזור עליה אחרי האישור" (מפתחות של {@link Env}). */
    public static final String PERMIT = "permit";
    /** arg = photo / selfie / video. */
    public static final String CAMERA = "camera";
    /** arg = start / stop. */
    public static final String RECORD = "record";
    /** arg = נתיב קובץ, או ריק לעצירה. */
    public static final String PLAY = "play";
    /** arg = "שם|מספר". */
    public static final String CONTACT_ADD = "contact_add";
    /** arg = "כותרת|התחלה|סוף" (מילישניות). */
    public static final String EVENT_ADD = "event_add";
    /** arg = "יעד|מוצא|אופן|חבילה|lat,lon של היעד|lat,lon של המוצא" - רק היעד חובה (מוצא ריק = המיקום הנוכחי;
     * אופן: d / w / b / transit; חבילה ריקה = Waze, מפות Google או כל אפליקציית מפות). */
    public static final String NAVIGATE = "navigate";
    /** arg = "מה לחפש|חבילה" - הצגת מקום או חיפוש בסביבה באפליקציית מפות (geo:). */
    public static final String MAP = "map";
    /** arg = מספר המיקום במניינים קרובים, או ריק. */
    public static final String MINYAN = "minyan";
    public static final String CLEAR_CHAT = "clear_chat";
    public static final String CLEAR_LAST = "clear_last";
    /** arg = אזור במסך ההגדרות שלנו (zim, emergency, commands, guard, city...). */
    public static final String OUR_SETTINGS = "our_settings";
    /** חיפוש מיקום עכשווי; התשובה נבנית ב-{@link Brain#located}. */
    public static final String LOCATE = "locate";
    /** arg = אינדקס עיר לזמני היום. */
    public static final String CITY = "city";
    /** arg = בקשה לחיפוש באינטרנט (בדפדפן - רק בלחיצה). */
    public static final String WEB = "web";
    /** arg = back, home, recents, notifications, quick, lock, screenshot, power - פעולת מערכת דרך שירות הנגישות
     * (הממשק מסתיר את עצמו לפני הביצוע). */
    public static final String SCREEN = "screen";
    /** פתיחת מסך הוספת וידג׳ט/אריח וכו'. arg = tile / widget. */
    public static final String PIN = "pin";
    /** arg = Intent.toUri עם חבילה (package= או component=) - שליחה כ-broadcast (כרטיסי כלים). */
    public static final String BROADCAST = "broadcast";
    /** arg = "תיקייה/שם קובץ|טקסט" - שמירה בתיקיית המסמכים (Documents/עוזר). */
    public static final String SAVE = "save";

    public final String kind;
    public final String label;
    public final String arg;
    /** סמל לכפתור (מפתח, ראו {@link Reply#icon}). */
    public String icon;

    public Action(String kind, String label, String arg) {
        this.kind = kind;
        this.label = label;
        this.arg = arg;
    }

    public Action icon(String i) {
        icon = i;
        return this;
    }

    public boolean auto() {
        return label == null;
    }

    @Override
    public String toString() {
        return kind + (label != null ? "[" + label + "]" : "") + (arg != null ? "(" + arg + ")" : "");
    }
}
