package il.ozer.assistant.core;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** עזרי טקסט: נרמול בקשה, אישור/סירוב, פיסוק מדובר, תאריכים ומספרים להצגה ולהקראה. */
public final class Txt {
    private Txt() {
    }

    static final String[] DAYS = {"ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת"};
    static final String[] MONTHS = {"בינואר", "בפברואר", "במרץ", "באפריל", "במאי", "ביוני",
            "ביולי", "באוגוסט", "בספטמבר", "באוקטובר", "בנובמבר", "בדצמבר"};

    /** נרמול: גרש וגרשיים אחידים, "SMS" -> סמס, בלי פיסוק בסוף מילים, רווחים בודדים. */
    public static String normalize(String s) {
        if (s == null) return "";
        String t = s.replace('׳', '\'').replace('״', '"').replace('`', '\'').replace('’', '\'').replace('”', '"').replace('“', '"');
        t = t.replaceAll("[\\u0591-\\u05C7]", "");   // ניקוד וטעמים
        t = t.replaceAll("(?i)(אס\\.? ?אם\\.? ?אס|אסאמאס|אס אמ אס|אסמס|s\\.?m\\.?s)", "סמס");
        t = t.replaceAll("[?!,.:;]+(\\s|$)", " ");
        t = t.replaceAll("^\\s*(עוזר|היי עוזר|הי עוזר|שלום עוזר)[,\\s]+(?=\\S)", "");
        t = t.replaceAll("\\s+(בבקשה|בבקשה ממך|אם אפשר)$", "");
        t = t.replaceAll("^בבקשה\\s+(?=\\S)", "");
        t = t.replaceAll("\\s+", " ").trim();
        return head(t);
    }

    /** תחילת הבקשה בצורה שהכללים מכירים: "תוכל להזכיר לי..." -> "תזכיר לי...", "הדליקי פנס" -> "הדלק פנס". */
    private static String head(String t) {
        // "אפשר לדעת מה השעה" -> "לדעת מה השעה"
        java.util.regex.Matcher m = MODAL.matcher(t);
        if (m.find()) {
            String imp = Lex.request(m.group(2));
            if (imp != null) t = imp + t.substring(m.end(2));
            else if (!m.group(1).startsWith("אני") && !m.group(1).startsWith("צריך")) t = t.substring(m.start(2));
        } else {
            // שם פועל לבד בתחילת הבקשה ("להדליק את הפנס", "בבקשה לכוון שעון לשבע") - רק פועל שהמילון מכיר
            int e = t.indexOf(' ');
            String imp = t.startsWith("ל") && e > 0 ? Lex.request(t.substring(0, e)) : null;
            if (imp != null) t = imp + t.substring(e);
        }
        // נקבה ורבים ("הדליקי", "תדליקו") -> זכר יחיד, לפי מילון ההטיות
        int sp = t.indexOf(' ');
        String masc = Lex.masculine(sp < 0 ? t : t.substring(0, sp));
        if (masc != null) t = masc + (sp < 0 ? "" : t.substring(sp));
        // מילת נימוס או דחיפות מיד אחרי הפועל: "תפעיל בבקשה את הפנס", "עצור רגע את המוזיקה"
        t = t.replaceFirst("^(\\S+) בבקשה (?=\\S)", "$1 ").replaceFirst("^(\\S+) (?:רגע|כבר) (?=את )", "$1 ");
        return t;
    }

    /** אותה המרה על הטקסט כמו שנאמר, בלי לגעת בהמשך שלו (פסיקים ונקודות נשארים - בשביל רשימות ופתקים). */
    static String requestForm(String raw) {
        if (raw == null) return "";
        String s = raw.trim().replaceFirst("^(עוזר|היי עוזר|הי עוזר|שלום עוזר)[,\\s]+(?=\\S)", "").replaceFirst("^בבקשה[,\\s]+(?=\\S)", "");
        return head(s);
    }

    /** "אפשר ל...", "תוכלי בבקשה ל...", "אני רוצה ל..." - בקשה מנומסת; שם הפועל אחריה הופך לבקשה רגילה. */
    private static final Pattern MODAL = Pattern.compile(
            "^(אני רוצה ש?תוכלי?|אפשר|ניתן|תוכל|תוכלי|תוכלו|אתה יכול|את יכולה|אתם יכולים|אני רוצה|אני צריך|אני צריכה"
                    + "|אני מבקש|אני מבקשת|הייתי רוצה|צריך)(?: בבקשה)?\\s+(\\S+)");

    public static final Pattern YES = Pattern.compile(
            "^((כן|אישור|בטח|נכון|אוקיי|אוקי|יאללה|בסדר|מאשר|מאשרת|סבבה)( .*)?|(תתקשר|חייג|תחייג|שלח|תשלח|תמחק|מחק)( את זה| אותה| אותו| לו| לה)?)$");
    public static final Pattern NO = Pattern.compile(
            "^((לא|עזוב|תעזוב|אל תתקשר|אל תשלח|אל תמחק|ממש לא)( .*)?|ביטול|בטל|תבטל|עזוב את זה|בעצם לא|התחרטתי|תשכח מזה|שכח מזה|רגע לא|אל תעשה את זה)$");

    /** פיסוק מדובר: "פסיק" -> ",", "נקודה" -> ".", "רד שורה" -> שורה חדשה. */
    public static String spoken(String raw) {
        String s = " " + raw.replace('\n', ' ') + " ";
        String nb = "(?<![א-ת])", na = "(?![א-ת])";
        s = s.replaceAll(nb + "(פסקה חדשה|פיסקה חדשה)" + na, "\n\n");
        s = s.replaceAll(nb + "(רד שורה|תרד שורה|ירד שורה|רדי שורה|לרדת שורה|שורה חדשה|ירידת שורה)" + na, "\n");
        s = s.replaceAll(nb + "(סימן שאלה)" + na, "?");
        s = s.replaceAll(nb + "(סימן קריאה)" + na, "!");
        s = s.replaceAll(nb + "(נקודתיים)" + na, ":");
        s = s.replaceAll(nb + "(נקודה|נקודה סופית)" + na, ".");
        s = s.replaceAll(nb + "(פסיק)" + na, ",");
        s = s.replaceAll("[ \t]+([,.?!:])", "$1");
        s = s.replaceAll("([,.?!:])(?=[^\\s,.?!:])", "$1 ");
        s = s.replaceAll("[ \t]*\n[ \t]*", "\n");
        s = s.replaceAll("[ \t]+", " ");
        return s.replaceAll("^ +| +$", "");
    }

    /** מחבר קטעי הכתבה לטקסט אחד. */
    public static String dictText(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n' && !p.matches("(?s)^[,.?!:\\n].*")) sb.append(' ');
            sb.append(p);
        }
        return sb.toString();
    }

    public static String join(List<String> l, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) {
            if (sb.length() > 0) sb.append(sep);
            sb.append(s);
        }
        return sb.toString();
    }

    /** "א, ב או ג". */
    /** "לאבא", "לאבא ולאמא", "לאבא, לאמא ולרחל". */
    public static String toList(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            sb.append(i == 0 ? "" : i == l.size() - 1 ? " ו" : ", ").append("ל").append(l.get(i));
        }
        return sb.toString();
    }

    public static String orList(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            sb.append(i == 0 ? "" : i == l.size() - 1 ? " או " : ", ").append(l.get(i));
        }
        return sb.toString();
    }

    public static String inMinutes(int m) {
        if (m <= 0) return "מתחיל עכשיו";
        if (m < 60) return m == 1 ? "בעוד דקה" : "בעוד " + m + " דקות";
        int h = m / 60, r = m % 60;
        String hs = h == 1 ? "שעה" : h == 2 ? "שעתיים" : h + " שעות";
        return "בעוד " + hs + (r > 0 ? " ו-" + r + " דקות" : "");
    }

    /** "דקה", "5 דקות", "שעה ו-10 דקות". */
    public static String minutesText(int minutes) {
        if (minutes == 1) return "דקה";
        if (minutes == 60) return "שעה";
        if (minutes == 120) return "שעתיים";
        if (minutes < 60) return minutes + " דקות";
        int h = minutes / 60, m = minutes % 60;
        String hs = h == 1 ? "שעה" : h == 2 ? "שעתיים" : h + " שעות";
        return m == 0 ? hs : hs + " ו-" + m + " דקות";
    }

    /** "3 דקות ו-12 שניות". */
    public static String secondsText(long sec) {
        if (sec < 60) return sec == 1 ? "שנייה" : sec + " שניות";
        long m = sec / 60, s = sec % 60;
        String ms = m == 1 ? "דקה" : m + " דקות";
        return s == 0 ? ms : ms + " ו-" + (s == 1 ? "שנייה" : s + " שניות");
    }

    public static String hm(Calendar c) {
        return String.format(Locale.ROOT, "%d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    public static String hm(long t, Calendar like) {
        Calendar c = (Calendar) like.clone();
        c.setTimeInMillis(t);
        return hm(c);
    }

    /** "יום רביעי, כ״ט בכסלו תשפ״ז" - שורת התאריך של מסך הפתיחה. */
    public static String today(Calendar c) {
        return dayName(c) + ", " + HebDate.of(c);
    }

    public static String dayName(Calendar c) {
        int dow = c.get(Calendar.DAY_OF_WEEK) - 1;
        return dow == 6 ? "שבת" : "יום " + DAYS[dow];
    }

    public static String gregText(Calendar c) {
        return c.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[c.get(Calendar.MONTH)] + " " + c.get(Calendar.YEAR);
    }

    public static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    /** "היום 14:05" / "אתמול 09:30" / "יום שני 18:00" / "3.12 18:00". */
    public static String ago(long t, Calendar now) {
        Calendar c = (Calendar) now.clone();
        c.setTimeInMillis(t);
        long days = HebDate.rdOf(now) - HebDate.rdOf(c);
        String hm = hm(c);
        if (days == 0) return "היום " + hm;
        if (days == 1) return "אתמול " + hm;
        if (days < 7 && days > 0) return dayName(c) + " " + hm;
        return c.get(Calendar.DAY_OF_MONTH) + "." + (c.get(Calendar.MONTH) + 1) + " " + hm;
    }

    /** "היום ב-8:00" / "מחר ב-8:00" / "יום שלישי ב-8:00" / "3/12 ב-8:00". */
    public static String when(long t, Calendar now) {
        Calendar c = (Calendar) now.clone();
        c.setTimeInMillis(t);
        String hm = hm(c);
        long days = HebDate.rdOf(c) - HebDate.rdOf(now);
        if (days == 0) return "היום ב-" + hm;
        if (days == 1) return "מחר ב-" + hm;
        if (days > 1 && days < 7) return dayName(c) + " ב-" + hm;
        return c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1) + " ב-" + hm;
    }

    public static String relDays(long left) {
        if (left == 0) return "היום";
        if (left == 1) return "מחר";
        if (left == -1) return "אתמול";
        return left > 0 ? "בעוד " + left + " ימים" : "לפני " + (-left) + " ימים";
    }

    /** מספר טלפון להקראה: ספרות מופרדות, בקבוצות. */
    public static String speakable(String num) {
        if (num.startsWith("*")) return "כוכבית " + speakable(num.substring(1));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < num.length(); i++) {
            if (i > 0) sb.append(i == 3 || i == 6 ? ", " : " ");
            sb.append(num.charAt(i));
        }
        return sb.toString();
    }

    public static int editDistance(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) return 2;
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }

    /** "שאני מאחר" -> "אני מאחר" (ש' הזיקה בתחילת גוף ההודעה). */
    public static String dropShin(String body) {
        String b = body.trim();
        if (b.length() >= 3 && b.charAt(0) == 'ש' && "אהיתנ".indexOf(b.charAt(1)) >= 0) return b.substring(1);
        return b;
    }

    /** גודל קובץ קריא. */
    public static String size(long bytes) {
        double g = bytes / 1e9;
        if (g >= 1) return String.format(Locale.ROOT, "%.1f GB", g);
        return String.format(Locale.ROOT, "%.0f MB", bytes / 1e6);
    }

    public static String sizeSpoken(long bytes) {
        return size(bytes).replace("GB", "ג׳יגה").replace("MB", "מגה");
    }

    /** ראש משפט (עד n תווים) לכותרות. */
    public static String clip(String s, int n) {
        s = s.trim();
        return s.length() <= n ? s : s.substring(0, n - 1).trim() + "…";
    }
}
