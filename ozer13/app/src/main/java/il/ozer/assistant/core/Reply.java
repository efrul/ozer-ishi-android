package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;

/** תשובה להצגה ולהקראה. */
public final class Reply {
    public String title;
    /** ערך קצר ובולט (שעה, אחוזים, תוצאה) - מוצג גדול מעל הטקסט. */
    public String hero;
    /**
     * סמל הכרטיס (מפתח): time, calendar, event, alarm, timer, note, list, cart, call, sms, person, contacts, battery,
     * flashlight, volume, dnd, wifi, bluetooth, brightness, location, storage, apps, book, calc, learn, sun, moon,
     * help, error, emergency, music, camera, screenshot, record, copy, commands, spark, info, shield, navigation,
     * notifications, history, phone, home.
     */
    public String icon;
    public String text;
    /** מה להקריא, אם שונה מהטקסט המוצג ("" = לא להקריא). */
    public String speech;
    /** ביקשו במפורש לשמוע ("הקרא...", "חזור על זה"): מוקרא גם כשהבקשה הוקלדה, בכל הגדרת הקראה. */
    public boolean aloud;
    public final List<Action> actions = new ArrayList<>();
    /** רשימת בחירה (למשל כמה אנשי קשר דומים) - כל בחירה שולחת בקשה. */
    public final List<Action> choices = new ArrayList<>();
    /** פרטים מסודרים (מסלול, יציאות, תחנות). כשיש שורות, הכרטיס מציג אותן ואת {@link #foot} במקום {@link #text}. */
    public final List<Row> rows = new ArrayList<>();
    /** הטקסט שמתחת לשורות (סיכום, הערה); null = בלי. */
    public String foot;
    public boolean error;
    /** העוזר שאל שאלה ומחכה לתשובה (כן/לא, מתי, למי) - המיקרופון יכול להיפתח לבד. */
    public boolean ask;
    /** המשך של הכרטיס הקודם (ערך באנציקלופדיה, רשימה, הכתבה). */
    public boolean append;
    /** בצירוף: המפריד לפני הטקסט החדש (null = שורה ריקה). */
    public String sep;
    /** סגנון הכרטיס: null רגיל, "accent" (אישור/שאלה), "error". */
    public String style;
    /** התשובה עצמה ביקשה לא להציג בועת בקשה (המשך/רשימה). */
    public boolean continuation;
    /** קוד חד-פעמי של בקשה למאקרו דרואיד: תשובה שתגיע איתו מצטרפת לכרטיס הזה. */
    public String waitId;
    /**
     * מאיפה בקוד נוצרה התשובה - עד ארבע קריאות, מהפנימית ("TimeSkills.time:40 &lt; Brain.handleInner:172").
     * ליומן האבחון ("ייצוא יומן" בהגדרות): איזה כלל ענה. נקבע לבד, בכל תשובה.
     */
    public final String origin = where();

    public Reply(String text) {
        this.text = text;
    }

    public Reply(String title, String icon, String text) {
        this.title = title;
        this.icon = icon;
        this.text = text;
    }

    public static Reply fail(String text) {
        Reply r = new Reply(text);
        r.error = true;
        r.icon = "error";
        return r;
    }

    public Reply title(String t) {
        title = t;
        return this;
    }

    public Reply icon(String i) {
        icon = i;
        return this;
    }

    public Reply speak(String s) {
        speech = s;
        return this;
    }

    public Reply hero(String h) {
        hero = h;
        return this;
    }

    public Reply asking() {
        ask = true;
        if (style == null) style = "accent";
        return this;
    }

    public Reply act(String kind, String label, String arg) {
        actions.add(new Action(kind, label, arg));
        return this;
    }

    public Reply act(String kind, String label, String arg, String icon) {
        actions.add(new Action(kind, label, arg).icon(icon));
        return this;
    }

    public Reply row(Row r) {
        rows.add(r);
        return this;
    }

    public Reply choice(String label, String request) {
        choices.add(new Action(Action.SAY, label, request));
        return this;
    }

    /** הטקסט להקראה. */
    public String speakText() {
        if (speech != null) return speech;
        StringBuilder sb = new StringBuilder();
        if (title != null && !append) sb.append(title).append(". ");
        if (hero != null) sb.append(hero).append(". ");
        if (text != null) sb.append(text);
        return sb.toString().trim();
    }

    public boolean hasAuto() {
        for (Action a : actions) if (a.auto()) return true;
        return false;
    }

    public Action find(String kind) {
        for (Action a : actions) if (a.kind.equals(kind)) return a;
        return null;
    }

    /** הקריאות שיצרו את התשובה, בלי Reply עצמה; נעצר ב-Brain.handle (הכניסה למוח). */
    private static String where() {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (StackTraceElement e : new Throwable().getStackTrace()) {
            String c = e.getClassName();
            if (!c.startsWith("il.ozer.assistant.") || c.equals(Reply.class.getName())) continue;
            String cls = c.substring(c.lastIndexOf('.') + 1), m = e.getMethodName();
            if (sb.length() > 0) sb.append(" < ");
            sb.append(cls).append('.').append(m).append(':').append(e.getLineNumber());
            if (++n == 4 || cls.equals("Brain") && m.equals("handle")) break;
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    @Override
    public String toString() {
        return (title != null ? "[" + title + "] " : "") + (hero != null ? "{" + hero + "} " : "") + text
                + (actions.isEmpty() ? "" : " " + actions)
                + (choices.isEmpty() ? "" : " choices=" + choices)
                + (rows.isEmpty() ? "" : " rows=" + rows);
    }
}
