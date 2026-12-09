package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * הצעות בחלון המהיר לפי המסך שמאחוריו (צ'יפים מעל הכרטיס הצף):
 * הקראת המסך, ומספרי טלפון שמופיעים בו. לחיצה שולחת בקשה רגילה לעוזר - חיוג עדיין עובר דרך שאלת האישור.
 */
public final class ScreenHints {
    private ScreenHints() {
    }

    public static final class Hint {
        public final String label;
        public final String request;
        /** מפתח סמל, כמו ב-Reply.icon. */
        public final String icon;

        Hint(String label, String request, String icon) {
            this.label = label;
            this.request = request;
            this.icon = icon;
        }

        @Override
        public String toString() {
            return label + " -> " + request;
        }
    }

    public static final int MAX_PHONES = 2;

    /** נייד, קווי ו-07 ישראליים (גם ‎+972), מספרי כוכבית, 1-800/1-700. ספרה צמודה לפני או אחרי = חלק ממספר אחר. */
    private static final Pattern PHONE = Pattern.compile(
            "(?<![\\d+*])(?:\\+972[-\\s]?|0)(?:5\\d|7\\d|[23489])(?:[-\\s]?\\d){7}(?!\\d)"
                    + "|(?<![\\d*\\w])\\*\\d{3,5}(?!\\d)"
                    + "|(?<!\\d)1[-\\s]?[78]00(?:[-\\s]?\\d){6}(?!\\d)");

    /** ההצעות לטקסט שעל המסך (null = לא ידוע, למשל כשקיצורי הנגישות כבויים - אז רק "הקראת המסך"). */
    public static List<Hint> of(String screen) {
        List<Hint> out = new ArrayList<>();
        out.add(new Hint("הקראת המסך", "הקרא את המסך", "volume"));
        for (String n : phones(screen)) out.add(new Hint("חיוג ל-" + pretty(n), "תתקשר למספר " + n, "call"));
        return out;
    }

    /** מספרי הטלפון שעל המסך, בלי כפילויות, כספרות בלבד (‎+972 הופך ל-0). */
    public static List<String> phones(String screen) {
        List<String> out = new ArrayList<>();
        if (screen == null || screen.isEmpty()) return out;
        Matcher m = PHONE.matcher(screen);
        while (m.find() && out.size() < MAX_PHONES) {
            String g = m.group();
            String d = (g.startsWith("*") ? "*" : "") + g.replaceAll("\\D", "");
            if (g.startsWith("+972")) d = "0" + d.substring(3);
            if (!out.contains(d)) out.add(d);
        }
        return out;
    }

    /** 0501234567 -> 050-1234567, 021234567 -> 02-1234567, 1800123456 -> 1-800-123-456. */
    static String pretty(String d) {
        if (d.startsWith("*")) return d;
        if (d.length() == 10 && d.startsWith("1")) return d.charAt(0) + "-" + d.substring(1, 4) + "-" + d.substring(4, 7) + "-" + d.substring(7);
        if (d.length() == 10) return d.substring(0, 3) + "-" + d.substring(3);
        if (d.length() == 9) return d.substring(0, 2) + "-" + d.substring(2);
        return d;
    }
}
