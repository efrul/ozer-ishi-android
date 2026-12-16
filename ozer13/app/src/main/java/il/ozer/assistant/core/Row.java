package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;

/**
 * שורה מסודרת בכרטיס - במקום פסקה ארוכה של פרטים: קטע נסיעה או הליכה במסלול, יציאה מתחנה, תחנה, קו.
 * הממשק מציג שורות של מסלול (נסיעה, הליכה, יעד) כציר זמן, ואת השאר כרשימה.
 * הטקסט המלא נשאר ב-{@link Reply#text} (להעתקה, לשיתוף ולמאקרו); מה שמוצג מתחת לשורות - {@link Reply#foot}.
 */
public final class Row {
    /** קטע נסיעה במסלול: badge = הקו, time = שעת העלייה. */
    public static final String RIDE = "ride";
    /** קטע הליכה במסלול. */
    public static final String WALK = "walk";
    /** סוף המסלול: title = היעד, time = שעת ההגעה. */
    public static final String END = "end";
    /** יציאה מתחנה: badge = הקו, title = הכיוון, time = השעה, time2 = בעוד כמה זמן. */
    public static final String DEPARTURE = "dep";
    /** תחנה: title = השם, time = המרחק, tags = הקווים. */
    public static final String STOP = "stop";
    /** שורה כללית ברשימה (קו וכיוונים, שעות בלוח הזמנים). */
    public static final String ITEM = "item";

    public final String kind;
    /** מספר הקו (תג בולט בתחילת השורה). */
    public String badge;
    public String title;
    /** שורה משנית (אפשר כמה, מופרדות ב-\n). */
    public String sub;
    /** הערך בצד השורה: שעה, מרחק. */
    public String time;
    /** מתחת לערך שבצד ("בעוד 4 דקות"). */
    public String time2;
    /** תגים קטנים מתחת לשורה (הקווים שבתחנה, שעות). */
    public final List<String> tags = new ArrayList<>();

    public Row(String kind, String title) {
        this.kind = kind;
        this.title = title;
    }

    public Row badge(String b) {
        badge = b;
        return this;
    }

    public Row sub(String s) {
        sub = s;
        return this;
    }

    public Row time(String t) {
        time = t;
        return this;
    }

    public Row time2(String t) {
        time2 = t;
        return this;
    }

    public Row tags(List<String> t) {
        tags.addAll(t);
        return this;
    }

    /** שורה של ציר זמן (מסלול) ולא של רשימה. */
    public boolean timeline() {
        return RIDE.equals(kind) || WALK.equals(kind) || END.equals(kind);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        if (time != null) sb.append(time).append(' ');
        if (badge != null) sb.append('[').append(badge).append("] ");
        if (title != null) sb.append(title);
        if (sub != null) sb.append(" / ").append(sub.replace('\n', ' '));
        if (time2 != null) sb.append(" (").append(time2).append(')');
        if (!tags.isEmpty()) sb.append(' ').append(tags);
        return sb.toString().trim();
    }
}
