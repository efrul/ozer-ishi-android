package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;

/**
 * דוגמאות לכל כישור מובנה. שלושה שימושים:
 * 1. ExamplesTest מוודא שכל דוגמה מגיעה לכישור שלה (לפי הסמל של התשובה), ומודד כמה גרסאות שלה עם
 *    שגיאות הקלדה עדיין מובנות - כך כלל חדש שגונב בקשות, או ירידה בעמידות, נתפסים ב-CI.
 * 2. המילים שבדוגמאות נכנסות לאוצר המילים של התיקון ({@link Vocab}).
 * 3. {@link Sim}: בקשה שלא הובנה מושווית לדוגמאות; כשהיא קרובה מאוד לכישור "ישיר" (בלי פרטים למלא) -
 *    הבקשה הקבועה שלו ({@code tap}) רצה במקומה, ואחרת היא מוצעת ב"התכוונת ל...".
 * כישור חדש או ניסוח חדש שהמשתמש אומר - להוסיף כאן דוגמה.
 */
public final class Examples {
    private Examples() {
    }

    public static final class Skill {
        /** מזהה קצר. */
        public final String id;
        /** הסמל שהתשובה מקבלת בבדיקות (FakeEnv), או null = רק "הובן". */
        public final String icon;
        /** בקשה בטוחה ללחיצה (שאלה, או בקשה ששואלת המשך), או null. */
        public final String tap;
        /** בלי פרטים למלא: דמיון גבוה לדוגמה מספיק כדי להריץ את tap. */
        public final boolean direct;
        public final String[] examples;

        Skill(String id, String icon, String tap, boolean direct, String examples) {
            this.id = id;
            this.icon = icon;
            this.tap = tap;
            this.direct = direct;
            this.examples = examples.split("\\|");
        }
    }

    private static Skill s(String id, String icon, String tap, boolean direct, String examples) {
        return new Skill(id, icon, tap, direct, examples);
    }

    public static final Skill[] ALL = {
            s("time", "time", "מה השעה", true, "מה השעה|כמה השעה עכשיו|תגיד לי מה השעה|השעה עכשיו|מה השעה בבקשה"),
            s("hebdate", "calendar", "מה התאריך העברי", true, "מה התאריך העברי|איזה תאריך עברי היום|מה התאריך העברי היום"),
            s("date", "calendar", "מה התאריך", true, "מה התאריך|איזה יום היום|מה התאריך היום|תאריך היום"),
            s("parasha", "book", "מה פרשת השבוע", true, "מה פרשת השבוע|איזו פרשה השבוע|מה הפרשה השבוע|פרשת השבוע הבא"),
            s("sunset", "sun", "מתי השקיעה", true, "מתי השקיעה|מתי שקיעת החמה|מתי הזריחה|מתי הנץ"),
            s("candles", "moon", "מתי הדלקת נרות", true, "מתי הדלקת נרות|מתי נכנסת שבת|מתי כניסת שבת"),
            s("havdala", "moon", "מתי יוצאת שבת", true, "מתי יוצאת שבת|מתי צאת השבת|מתי מוצאי שבת"),
            s("holiday", "calendar", "כמה ימים לפסח", false, "כמה ימים לחנוכה|מתי פסח|עוד כמה ימים לפורים|מתי ראש השנה"),
            s("daf", "learn", "מה הדף היומי", true, "מה הדף היומי|איזה דף היום|הדף היומי של מחר"),
            s("daily", "sun", "בוקר טוב", true, "בוקר טוב|סיכום יומי|תדריך בוקר"),
            s("agenda", "event", "מה יש לי היום", true, "מה יש לי היום|מה יש לי מחר|מה יש לי ביומן|מה מתוכנן היום"),
            s("call", "call", null, false, "תתקשר למשה|חייג לרחל|התקשר לאבא|תחייג למשה כהן"),
            s("number", "person", null, false, "מה המספר של משה|מה הטלפון של רחל|המספר של אבא"),
            s("sms", "sms", null, false, "שלח הודעה למשה שאני מאחר|תשלח הודעה לרחל שאני בדרך|שלח סמס לאבא שאני מגיע"),
            s("whatsapp", "sms", null, false, "שלח בוואטסאפ לאבא שאני בדרך|תשלח בווטסאפ למשה שאני מאחר"),
            s("calls", "call", "מי התקשר", true, "מי התקשר|מי התקשר אליי|שיחות שלא נענו|מי התקשר אליי היום"),
            s("messages", "sms", "יש לי הודעות חדשות", true, "יש לי הודעות חדשות|יש הודעות חדשות|מה ההודעות שלי"),
            s("notifications", "notifications", "מה ההתראות שלי", true, "מה ההתראות שלי|תקריא את ההתראות|יש לי התראות"),
            s("remind", "alarm", "תזכיר לי", false, "תזכיר לי בעוד רבע שעה לכבות את הגז|תזכיר לי מחר בשמונה לקנות חלב"
                    + "|תזכורת בעוד שעה להתקשר לסבתא|תזכיר לי ביום חמישי בשש לקנות פרחים"),
            s("reminders", "alarm", "מה התזכורות", true, "מה התזכורות שלי|אילו תזכורות יש לי|תקריא את התזכורות"),
            s("alarm", "alarm", "תעיר אותי", false, "תעיר אותי בשש וחצי|שעון מעורר לשבע|תכוון שעון מעורר לשש|תעיר אותי מחר בחמש"),
            s("timer", "timer", "טיימר", false, "טיימר לרבע שעה|טיימר לחמש דקות|תפעיל טיימר לעשר דקות"),
            s("stopwatch", "timer", "הפעל סטופר", true, "הפעל סטופר|תפעיל סטופר"),
            s("note", "note", null, false, "רשום פתק לקנות מתנה|תרשום שהחניה בקומה שלוש|פתק לבדוק את הדואר"),
            s("notes", "note", "מה רשמתי", true, "מה רשמתי|תקריא את הפתקים|הפתקים שלי"),
            s("shopping", "cart", null, false, "תוסיף חלב לרשימת הקניות|תוסיף ביצים לרשימת הקניות|תוסיף לחם לקניות"),
            s("shoppinglist", "cart", "הצג את רשימת הקניות", true, "הצג את רשימת הקניות|מה ברשימת הקניות|תקריא את רשימת הקניות"),
            s("calc", "calc", null, false, "כמה זה 7 כפול 8|כמה זה 15 אחוז מ-240|כמה זה 100 חלקי 4"),
            s("units", "calc", "כמה זה 5 מייל בקילומטרים", false, "כמה זה 5 מייל בקילומטרים|כמה זה 30 מעלות פרנהייט בצלזיוס"),
            s("battery", "battery", "כמה סוללה", true, "כמה סוללה|כמה אחוז סוללה יש לי|כמה בטריה|מה מצב הסוללה"),
            s("torchon", "flashlight", "הדלק פנס", true, "הדלק פנס|תדליק את הפנס|תדליק פנס|פנס"),
            s("torchoff", "flashlight", "כבה את הפנס", true, "כבה את הפנס|תכבה פנס|תכבה את הפנס"),
            s("silent", "volume", "מצב שקט", true, "מצב שקט|תשתיק את הטלפון"),
            s("dnd", "dnd", "נא לא להפריע", true, "נא לא להפריע|תפעיל נא לא להפריע"),
            s("louder", "volume", "הגבר את הקול", true, "הגבר את הקול|תגביר את הקול"),
            s("quieter", "volume", "הנמך את הקול", true, "הנמך את הקול|תנמיך את הקול"),
            s("brightness", "brightness", null, false, "בהירות 50 אחוז|תעלה את הבהירות"),
            s("music", "music", "נגן מוזיקה", true, "נגן מוזיקה|השיר הבא|עצור את המוזיקה|תנגן מוזיקה"),
            s("camera", "camera", "צלם תמונה", true, "צלם תמונה|צלם סלפי|תצלם תמונה"),
            s("record", "record", "תקליט", true, "תקליט|תתחיל להקליט"),
            s("location", "location", "איפה אני", true, "איפה אני|מה המיקום שלי|באיזה רחוב אני"),
            s("navigate", "navigation", null, false, "נווט לירושלים|נווט מתל אביב לירושלים|וייז הביתה|נווט לחיפה עם מוביט"),
            s("commands", "commands", "הפקודות שלי", true, "הפקודות שלי|מה הפקודות שלי"),
            s("tools", "commands", "הכלים שלי", true, "הכלים שלי|אילו כלים יש"),
            s("rules", "commands", "הכללים שלי", true, "הכללים שלי|האוטומציות שלי"),
            s("help", "help", "עזרה", true, "עזרה|מה אתה יודע לעשות|במה אתה יכול לעזור"),
    };

    /** כל המשפטים מכל הכישורים (לאוצר המילים). */
    static List<String> allPhrases() {
        List<String> out = new ArrayList<>();
        for (Skill k : ALL) {
            if (k.tap != null) out.add(k.tap);
            for (String e : k.examples) out.add(e);
        }
        return out;
    }

    public static Skill byId(String id) {
        for (Skill k : ALL) if (k.id.equals(id)) return k;
        return null;
    }
}
