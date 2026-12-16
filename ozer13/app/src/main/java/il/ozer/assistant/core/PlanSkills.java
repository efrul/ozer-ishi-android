package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** שעון מעורר, טיימר, סטופר, תזכורות (רגילות, לפי זמני היום, חוזרות), יומן, פתקים, רשימת קניות, מצב רשימה והכתבה. */
final class PlanSkills {
    private final Brain b;
    private final Env env;

    PlanSkills(Brain b) {
        this.b = b;
        env = b.env;
    }

    static final String[] DAY_NAMES = {"ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת"};
    private static final Pattern DAY = Pattern.compile("(^|\\s)(ב?יום (ראשון|שני|שלישי|רביעי|חמישי|שישי|שבת)|בשבת|מחרתיים)(?=\\s|$)");

    static Calendar midnight(Calendar c) {
        Calendar m = (Calendar) c.clone();
        m.set(Calendar.HOUR_OF_DAY, 0);
        m.set(Calendar.MINUTE, 0);
        m.set(Calendar.SECOND, 0);
        m.set(Calendar.MILLISECOND, 0);
        return m;
    }

    /** כמו HebNum.parseWhen, ובנוסף יום בשבוע ("ביום שלישי בשמונה") ו"מחרתיים". */
    static HebNum.When when(String text, Calendar now, boolean glued) {
        Matcher m = DAY.matcher(text);
        if (m.find() && !text.matches("(^|.*\\s)(מחר|בעוד|עוד)(\\s.*|$)")) {
            String rest = (text.substring(0, m.start()) + " " + text.substring(m.end())).replaceAll("\\s+", " ").trim();
            String g = m.group(2);
            int add;
            if (g.equals("מחרתיים")) {
                add = 2;
            } else {
                String dn = g.equals("בשבת") ? "שבת" : m.group(3);
                int dow = Arrays.asList(DAY_NAMES).indexOf(dn) + 1;
                add = (dow - now.get(Calendar.DAY_OF_WEEK) + 7) % 7;
            }
            Calendar day = midnight(now);
            day.add(Calendar.DAY_OF_MONTH, add);
            HebNum.When w = rest.isEmpty() ? null : HebNum.parseWhen(rest, day, true);
            if (w == null) {
                Calendar c = (Calendar) day.clone();
                c.set(Calendar.HOUR_OF_DAY, 9);
                w = new HebNum.When(c, rest);
            }
            if (w.at.before(now)) w.at.add(Calendar.DAY_OF_MONTH, 7);
            return w;
        }
        return HebNum.parseWhen(text, now, glued);
    }

    // ---------- שעון מעורר, טיימר, סטופר ----------

    Reply alarm(String rest) {
        Calendar now = env.now();
        HebNum.When w = when(rest, now, true);
        if (w == null) w = when("ב " + rest, now, true);
        if (w == null) {
            b.expect("תעיר אותי %s", "time");
            return new Reply("לאיזו שעה? למשל: \"תעיר אותי בשש וחצי\" או \"שעון מעורר לשבע בבוקר\".").asking().icon("alarm");
        }
        String label = w.rest.trim().replaceFirst("^(כדי |ש|ל)\\s+", "").trim();
        String hm = Txt.hm(w.at);
        long days = HebDate.rdOf(w.at) - HebDate.rdOf(now);
        String day = days == 0 ? "" : days == 1 ? "מחר" : Txt.dayName(w.at);
        if (days > 1) {
            // אפליקציית השעון מקבלת רק שעה (וימים קבועים בשבוע = שעון שחוזר כל שבוע). ליום רחוק - תזכורת עם צלצול משלנו.
            Reminders.add(env, w.at.getTimeInMillis(), label.isEmpty() ? "שעון מעורר" : label, null);
            Reply r = new Reply("צלצול · " + day, "alarm", (label.isEmpty() ? "" : label + "\n")
                    + "שעון מעורר רגיל נקבע רק ליממה הקרובה, אז קבעתי תזכורת עם צלצול.");
            r.hero = hm;
            r.speech = "קבעתי צלצול ל" + day + " ב" + hm;
            r.act(Action.SAY, "התזכורות שלי", "מה התזכורות שלי", "alarm");
            return r;
        }
        Reply r = new Reply("שעון מעורר" + (day.isEmpty() ? "" : " · " + day), "alarm", label.isEmpty() ? Txt.inMinutes(minutesUntil(now, w.at)) : label);
        r.hero = hm;
        r.speech = "קובע שעון מעורר ל" + (day.isEmpty() ? "" : day + " ב") + hm;
        r.act(Action.ALARM, null, w.at.get(Calendar.HOUR_OF_DAY) + "|" + w.at.get(Calendar.MINUTE) + "|" + label);
        r.act(Action.SHOW_ALARMS, "כל השעונים", null, "alarm");
        return r;
    }

    static int minutesUntil(Calendar now, Calendar at) {
        return (int) Math.max(0, (at.getTimeInMillis() - now.getTimeInMillis() + 59999) / 60000);
    }

    Reply timer(String rest) {
        String s = rest.trim();
        String[] w = s.isEmpty() ? new String[0] : s.split("\\s+");
        if (w.length > 0 && w[0].length() > 1 && w[0].startsWith("ל") && !w[0].equals("למשך") && !w[0].equals("לחצי")) w[0] = w[0].substring(1);
        if (w.length > 0 && w[0].equals("לחצי")) w[0] = "חצי";
        if (w.length > 0 && w[0].equals("למשך")) w = Arrays.copyOfRange(w, 1, w.length);
        int seconds = 0, used = 0;
        if (w.length >= 2 && w[0].equals("חצי") && w[1].equals("דקה")) {
            seconds = 30;
            used = 2;
        } else {
            HebNum.Num n = HebNum.parse(w, 0);
            if (n != null && n.words < w.length && w[n.words].matches("שניות|שנייה|שניה")) {
                seconds = n.value;
                used = n.words + 1;
            }
        }
        if (seconds == 0) {
            int[] u = {0};
            int minutes = w.length > 0 ? HebNum.duration(w, 0, u) : 0;
            if (minutes > 0) {
                seconds = minutes * 60;
                used = u[0];
                if (used < w.length && w[used].equals("וחצי") && minutes < 60) {
                    seconds += 30;
                    used++;
                }
            }
        }
        if (seconds <= 0 || seconds > 24 * 3600) {
            b.expect("טיימר ל%s", "duration");
            return new Reply("לכמה זמן? למשל: \"טיימר לעשר דקות\" או \"טיימר לרבע שעה\".").asking().icon("timer");
        }
        String label = Txt.join(Arrays.asList(w).subList(Math.min(used, w.length), w.length), " ")
                .replaceFirst("^(ל|בשביל|עבור|של)\\s*(?=\\S)", "").trim();
        String len = Txt.secondsText(seconds);
        if (seconds >= 3600) len = Txt.minutesText(seconds / 60) + (seconds % 60 > 0 ? " ו-" + seconds % 60 + " שניות" : "");
        Reply r = new Reply("טיימר", "timer", label.isEmpty() ? "מתחיל עכשיו" : label);
        r.hero = len;
        r.speech = "מפעיל טיימר ל" + len;
        r.act(Action.TIMER, null, seconds + "|" + label);
        return r;
    }

    Reply stopwatch(String t) {
        boolean sw = t.matches(".*(סטופר|סטאפר|סטופער|שעון עצר|שעון העצר).*") && !t.matches("^(מה זה|מה זאת|מי ).*");
        boolean query = t.matches("^(כמה זמן עבר|כמה זמן עבר בסטופר|מה הזמן בסטופר)$")
                || (sw && t.matches(".*(עצור|תעצור|עצרי|הפסק|תפסיק|כמה|מה הזמן|עצירה).*"));
        if (sw && !query) {
            b.stopwatchStart = Math.max(1, env.elapsed());
            Reply r = new Reply("סטופר", "timer", "התחיל. אפשר לשאול \"כמה זמן עבר\" או לומר \"עצור סטופר\".");
            r.hero = "0:00";
            r.speech = "הסטופר התחיל";
            r.act(Action.SAY, "כמה זמן עבר", "כמה זמן עבר").act(Action.SAY, "עצור", "עצור סטופר", "stop");
            return r;
        }
        if (!query) return null;
        if (b.stopwatchStart == 0) return new Reply("הסטופר לא פועל. אפשר לומר \"הפעל סטופר\".").icon("timer");
        long sec = (env.elapsed() - b.stopwatchStart) / 1000;
        boolean stop = !t.matches(".*(כמה|מה הזמן).*");
        if (stop) b.stopwatchStart = 0;
        String len = sec >= 3600 ? Txt.minutesText((int) (sec / 60)) + " ו-" + Txt.secondsText(sec % 60) : Txt.secondsText(sec);
        Reply r = new Reply(stop ? "הסטופר נעצר" : "סטופר", "timer", stop ? len : "עברו " + len);
        r.hero = String.format(Locale.ROOT, sec >= 3600 ? "%d:%02d:%02d" : "%2$d:%3$02d", sec / 3600, sec >= 3600 ? (sec / 60) % 60 : sec / 60, sec % 60);
        r.speech = (stop ? "הסטופר נעצר: " : "עברו ") + len;
        if (!stop) r.act(Action.SAY, "עצור", "עצור סטופר", "stop");
        return r;
    }

    // ---------- תזכורות ----------

    /** זמן מזמני היום שזוהה במשפט. offset בדקות (שלילי = לפני), dow = יום מחייב (0 = כל יום). */
    static final class ZmanSpec {
        final int idx, offset, dow;
        final String rest;
        final boolean defaulted;

        ZmanSpec(int idx, int offset, int dow, String rest, boolean defaulted) {
            this.idx = idx;
            this.offset = offset;
            this.dow = dow;
            this.rest = rest;
            this.defaulted = defaulted;
        }

        String time() {
            return "z" + idx + (offset < 0 ? "-" : "+") + Math.abs(offset);
        }

        String describe() {
            return Reminders.offsetText(Math.abs(offset), offset < 0) + Reminders.zmanName(idx);
        }
    }

    /** {ביטוי, אינדקס ב-Zmanim (99 = הדלקת נרות), יום מחייב}. "חצות" לבד לא נכלל (אולי הכוונה לחצות הלילה). */
    static final String[][] ZMAN_REMIND = {
            {"הדלקת נרות", "99", "6"}, {"הדלקת הנרות", "99", "6"}, {"כניסת שבת", "99", "6"}, {"כניסת השבת", "99", "6"},
            {"סוף זמן קריאת שמע", "4", "0"}, {"סוף זמן ק\"ש", "4", "0"}, {"זמן קריאת שמע", "4", "0"}, {"קריאת שמע", "4", "0"},
            {"סוף זמן תפילה", "6", "0"}, {"סוף זמן תפלה", "6", "0"}, {"זמן תפילה", "6", "0"},
            {"עלות השחר", "0", "0"}, {"נץ החמה", "2", "0"}, {"הנץ", "2", "0"}, {"הזריחה", "2", "0"}, {"זריחה", "2", "0"},
            {"חצות היום", "7", "0"}, {"מנחה גדולה", "8", "0"}, {"מנחה קטנה", "9", "0"}, {"פלג המנחה", "10", "0"},
            {"שקיעת החמה", "11", "0"}, {"השקיעה", "11", "0"}, {"שקיעה", "11", "0"},
            {"צאת הכוכבים", "12", "0"}, {"צאת השבת", "12", "7"}, {"יציאת שבת", "12", "7"}, {"יציאת השבת", "12", "7"}};

    /**
     * "עשר דקות לפני השקיעה", "רבע שעה אחרי צאת הכוכבים", "בצאת הכוכבים", "לפני הדלקת נרות" (בלי כמה - 10 דקות).
     * בלי לפני/אחרי - רק עם ב' צמודה או "בזמן"/"עם", כדי ש"לקרוא קריאת שמע" לא ייתפס כזמן.
     */
    static ZmanSpec zmanIn(String s) {
        String[] w = s.trim().split("\\s+");
        String[] best = null;
        int bi = -1, bn = 0;
        boolean glued = false;
        for (String[] z : ZMAN_REMIND) {
            if (best != null && z[0].length() <= best[0].length()) continue;
            String[] a = z[0].split(" ");
            for (int i = 0; i + a.length <= w.length; i++) {
                boolean ok = true, g = false;
                for (int k = 0; k < a.length && ok; k++) {
                    String x = w[i + k];
                    if (k == 0 && !x.equals(a[0])) {
                        String pre = x.length() > a[0].length() && x.endsWith(a[0]) ? x.substring(0, x.length() - a[0].length()) : null;
                        ok = pre != null && pre.matches("^(ב|ב-|ל|ל-)$");
                        g = ok && pre.startsWith("ב");
                    } else if (k > 0) {
                        ok = x.equals(a[k]);
                    }
                }
                if (ok) {
                    best = z;
                    bi = i;
                    bn = a.length;
                    glued = g;
                    break;
                }
            }
        }
        if (best == null) return null;
        int start = bi, end = bi + bn, sign = 0, off = 0;
        boolean defaulted = false;
        int j = bi - 1;
        if (j >= 0 && (w[j].equals("לפני") || w[j].equals("אחרי") || w[j].equals("קודם"))) {
            sign = w[j].equals("אחרי") ? 1 : -1;
            start = j;
            j--;
            for (int k = Math.min(3, j + 1); k >= 1; k--) {
                String[] sub = Arrays.copyOfRange(w, j - k + 1, j + 1);
                int[] used = {0};
                int mins = HebNum.duration(sub, 0, used);
                if (mins > 0 && used[0] == k) {
                    off = Math.min(mins, 24 * 60);
                    start = j - k + 1;
                    break;
                }
            }
            if (off == 0) {
                off = 10;
                defaulted = true;
            }
        } else if (j >= 0 && (w[j].equals("בזמן") || w[j].equals("עם") || w[j].equals("ב"))) {
            start = j;
        } else if (!glued) {
            return null;
        }
        StringBuilder rest = new StringBuilder();
        for (int k = 0; k < w.length; k++) {
            if (k >= start && k < end) continue;
            if (rest.length() > 0) rest.append(' ');
            rest.append(w[k]);
        }
        return new ZmanSpec(Integer.parseInt(best[1]), sign * off, Integer.parseInt(best[2]), rest.toString(), defaulted);
    }

    static String reminderText(String s) {
        String what = s.trim().replaceFirst("^(ל|ש|על|את)\\s+", "").trim();
        return what.isEmpty() ? "תזכורת" : what;
    }

    static final String[] WEEKDAYS = {"ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי"};

    static final Pattern REPEAT = Pattern.compile(
            "(^|\\s)כל (יום (ראשון|שני|שלישי|רביעי|חמישי|שישי)|שבוע ביום (ראשון|שני|שלישי|רביעי|חמישי|שישי)|ערב שבת|מוצאי שבת|מוצ\"ש|יום שבת|שבת|יום|בוקר|ערב|לילה)(?=\\s|$)");

    /** "כל יום" בתחילת הבקשה, או ממש לפני שעה/זמן - ולא "...לבדוק את כל יום ההולדת" בתוך הטקסט. */
    static boolean repeatIntended(String rest, Matcher rp, Calendar now) {
        if (rest.matches("(^|.*\\s)(מחר|בעוד|עוד)(\\s.*|$)")) return false;
        if (rp.start() == 0) return true;
        String after = rest.substring(rp.end()).trim();
        if (after.isEmpty()) return false;
        return zmanIn(after) != null || HebNum.parseWhen(after, midnight(now), true) != null;
    }

    Reply remind(String rest) {
        Calendar now = env.now();
        Matcher rp = REPEAT.matcher(rest);
        if (rp.find() && repeatIntended(rest, rp, now)) return remindRepeat(rest, rp, now);
        ZmanSpec z = zmanIn(rest);
        if (z != null) return remindZman(z, now);
        HebNum.When w = when(rest, now, false);
        // "תזכיר לי בשבע לקנות...": שעה בתחילת התזכורת היא שעה גם בלי "בבוקר"/"בערב"
        if (w == null && HOUR_FIRST.matcher(rest.trim()).find()) w = when(rest.trim(), now, true);
        boolean soon = false;
        Matcher sn = SOON.matcher(rest);
        if (w == null && sn.find()) {
            // "עוד מעט": לא נאמר בדיוק מתי - עשר דקות, ואומרים את זה
            Calendar c = (Calendar) now.clone();
            c.add(Calendar.MINUTE, 10);
            w = new HebNum.When(c, (rest.substring(0, sn.start()) + " " + rest.substring(sn.end())).replaceAll("\\s+", " ").trim());
            soon = true;
        }
        if (w == null) {
            b.expect(("תזכיר לי %s " + rest.trim()).trim(), "time");
            return new Reply("מתי להזכיר? למשל: \"תזכיר לי בעוד עשר דקות לכבות את הגז\" או \"תזכיר לי מחר בשמונה בבוקר להתקשר לאבא\".")
                    .asking().icon("alarm");
        }
        String what = reminderText(w.rest);
        Reminders.Item it = Reminders.add(env, w.at.getTimeInMillis(), what, "");
        Reply r = new Reply("אזכיר " + it.when(now), "alarm", it.text + (soon ? "\nלא נאמר בדיוק מתי - קבעתי בעוד 10 דקות." : ""));
        r.speech = "בסדר, אזכיר לך " + it.when(now) + ": " + it.text;
        r.act(Action.SAY, "התזכורות שלי", "מה התזכורות");
        return r;
    }

    private static final Pattern HOUR_FIRST = Pattern.compile("^ב(אחת עשרה|שתים עשרה|אחת|שתיים|שלוש|ארבע|חמש|שש|שבע|שמונה|תשע|עשר)( |$)");
    private static final Pattern SOON = Pattern.compile("(^| )(בעוד מעט|עוד מעט|עוד קצת|בעוד קצת|עוד רגע|תכף|תיכף)(?= |$)");

    Reply remindZman(ZmanSpec z, Calendar now) {
        Calendar day = (Calendar) now.clone();
        String rest = " " + z.rest + " ";
        if (rest.contains(" מחר ")) {
            rest = rest.replace(" מחר ", " ");
            day.add(Calendar.DAY_OF_MONTH, 1);
        }
        if (z.dow != 0) while (day.get(Calendar.DAY_OF_WEEK) != z.dow) day.add(Calendar.DAY_OF_MONTH, 1);
        long at = Reminders.timeOn(env, day, z.time());
        if (at > 0 && at <= now.getTimeInMillis()) {
            day.add(Calendar.DAY_OF_MONTH, z.dow != 0 ? 7 : 1);
            at = Reminders.timeOn(env, day, z.time());
        }
        if (at <= 0) return Reply.fail("לא הצלחתי לחשב את זמני היום לעיר שבהגדרות.");
        Reminders.Item it = Reminders.add(env, at, reminderText(rest), "");
        Reply r = new Reply("אזכיר " + it.when(now), "alarm", it.text + "\n" + z.describe() + " (" + Reminders.city(env).name + ")"
                + (z.defaulted ? "\nלא נאמר כמה זמן לפני - קבעתי 10 דקות." : ""));
        r.speech = "בסדר, אזכיר לך " + it.when(now) + ", " + z.describe() + ": " + it.text;
        return r;
    }

    Reply remindRepeat(String rest, Matcher rp, Calendar now) {
        String phrase = rp.group(2);
        String dayWord = rp.group(3) != null ? rp.group(3) : rp.group(4);
        String days;
        int part = 0; // 1 = ערב, 2 = לילה, 3 = ערב שבת (שעה 1-7 = אחר הצהריים)
        boolean motzash = false;
        if (dayWord != null) {
            days = "W" + (Arrays.asList(WEEKDAYS).indexOf(dayWord) + 1);
        } else if (phrase.equals("ערב שבת")) {
            days = "W6";
            part = 3;
        } else if (phrase.equals("שבת") || phrase.equals("יום שבת")) {
            days = "W7";
        } else if (phrase.equals("מוצאי שבת") || phrase.equals("מוצ\"ש")) {
            days = "W7";
            motzash = true;
            part = 1;
        } else {
            days = "D";
            if (phrase.equals("ערב")) part = 1;
            if (phrase.equals("לילה")) part = 2;
        }
        String remaining = (rest.substring(0, rp.start()) + " " + rest.substring(rp.end())).replaceAll("\\s+", " ").trim();
        String time, what;
        ZmanSpec z = zmanIn(remaining);
        if (z != null) {
            if (z.dow != 0) days = "W" + z.dow;
            time = z.time();
            what = z.rest;
        } else {
            HebNum.When w = remaining.isEmpty() ? null : HebNum.parseWhen(remaining, midnight(now), true);
            if (w == null && motzash) {
                time = "z" + Zmanim.TZEIT + "+0"; // מוצאי שבת בלי שעה - בצאת השבת
                what = remaining;
            } else if (w == null) {
                return new Reply("באיזו שעה? למשל: \"תזכיר לי כל יום בשמונה בבוקר לקחת כדור\" או "
                        + "\"תזכיר לי כל ערב שבת לפני הדלקת נרות להפריש חלה\".").asking().icon("alarm");
            } else {
                int h = w.at.get(Calendar.HOUR_OF_DAY), mi = w.at.get(Calendar.MINUTE);
                if (part == 1 && h >= 1 && h < 12) h += 12;
                if (part == 2 && h >= 6 && h < 12) h += 12;
                if (part == 3 && h >= 1 && h <= 7) h += 12;
                time = String.format(Locale.ROOT, "%02d:%02d", h, mi);
                what = w.rest;
            }
        }
        String rule = days + "@" + time;
        long at = Reminders.next(env, rule, now.getTimeInMillis());
        if (at <= 0) return Reply.fail("לא הצלחתי לחשב את מועד התזכורת.");
        Reminders.Item it = Reminders.add(env, at, reminderText(what), rule);
        Reply r = new Reply("תזכורת חוזרת", "alarm", it.text + "\n" + it.when(now)
                + (z != null && z.defaulted ? "\nלא נאמר כמה זמן לפני - קבעתי 10 דקות." : ""));
        r.speech = "בסדר, אזכיר לך " + Reminders.ruleText(rule) + ": " + it.text;
        return r;
    }

    Reply listReminders() {
        List<Reminders.Item> all = Reminders.all(env);
        if (all.isEmpty()) {
            return new Reply("אין תזכורות פתוחות.").icon("alarm").act(Action.SAY, "תזכורת חדשה", "תזכיר לי");
        }
        Calendar now = env.now();
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        int k = 1;
        for (Reminders.Item i : all) {
            sb.append(k++).append(". ").append(i.text).append("\n    ").append(i.when(now)).append('\n');
            sp.append(i.text).append(", ").append(i.when(now)).append(". ");
        }
        sb.append("\nלמחיקה: \"מחק תזכורת 1\" (לפי המספר), או \"מחק את כל התזכורות\".");
        Reply r = new Reply(all.size() == 1 ? "תזכורת אחת" : all.size() + " תזכורות", "alarm", sb.toString().trim());
        r.speech = r.title + ". " + sp;
        return r;
    }

    /** "מחק תזכורת 2" / "בטל את התזכורת לכבות את הגז". */
    Reply deleteReminder(String q) {
        List<Reminders.Item> all = Reminders.all(env);
        if (all.isEmpty()) return new Reply("אין תזכורות פתוחות.").icon("alarm");
        Calendar now = env.now();
        String s = q.trim().replaceFirst("^(של|על|ל|ש)\\s+", "").trim();
        String[] w = s.split("\\s+");
        int idx = -1;
        if (s.matches("\\d{1,3}")) {
            idx = Integer.parseInt(s) - 1;
        } else {
            HebNum.Num n = HebNum.parse(w, 0);
            if (n != null && n.words == w.length) idx = n.value - 1;
        }
        List<Reminders.Item> hits = new ArrayList<>();
        if (idx >= 0 && idx < all.size()) hits.add(all.get(idx));
        else if (s.matches("^(של |ל)?(היום|מחר|מחרתיים)$")) {
            // "מחק את התזכורת של מחר" - לפי היום
            Calendar day = (Calendar) now.clone();
            day.add(Calendar.DAY_OF_YEAR, s.endsWith("מחרתיים") ? 2 : s.endsWith("מחר") ? 1 : 0);
            for (Reminders.Item i : all) {
                Calendar c = (Calendar) now.clone();
                c.setTimeInMillis(i.at);
                if (c.get(Calendar.YEAR) == day.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == day.get(Calendar.DAY_OF_YEAR)) hits.add(i);
            }
        }
        else if (s.equals("האחרונה")) hits.add(all.get(all.size() - 1));
        else if (s.equals("הראשונה")) hits.add(all.get(0));
        else if (idx < 0) for (Reminders.Item i : all) if (i.text.contains(s) || s.contains(i.text)) hits.add(i);
        if (hits.isEmpty()) return Reply.fail("לא מצאתי תזכורת כזו. אפשר לומר \"מה התזכורות\" ואז \"מחק תזכורת 2\".");
        if (hits.size() > 1) {
            Reply r = new Reply("איזו תזכורת למחוק?").asking().icon("alarm");
            for (Reminders.Item i : hits) r.choice(i.text + " - " + i.when(now), "מחק תזכורת " + (all.indexOf(i) + 1));
            return r;
        }
        Reminders.Item it = hits.get(0);
        Reminders.remove(env, it.id);
        Reply r = new Reply("התזכורת נמחקה", "alarm", it.text + (it.repeats() ? "\n(" + Reminders.ruleText(it.rule) + ")" : ""));
        r.speech = "מחקתי את התזכורת: " + it.text;
        return r;
    }

    // ---------- יומן ----------

    Reply calendarEvent(String rest) {
        Calendar now = env.now();
        HebNum.When w = rest.isEmpty() ? null : when(rest, now, false);
        if (w == null) {
            if (!rest.trim().isEmpty()) b.expect("תוסיף ליומן " + rest.trim() + " %s", "time");
            return new Reply("מתי? למשל: \"תוסיף ליומן חתונה ביום שלישי בשמונה בערב\" או \"תרשום ביומן מחר בעשר רופא שיניים\".")
                    .asking().icon("event");
        }
        String title = reminderText(w.rest);
        if (title.equals("תזכורת")) title = "אירוע";
        long begin = w.at.getTimeInMillis();
        Calendar c = w.at;
        Reply r = new Reply("אירוע חדש ביומן", "event", title + "\n" + Txt.dayName(c) + ", " + Txt.gregText(c) + " ב-" + Txt.hm(c)
                + "\n\nנפתח לוח השנה עם האירוע - נשאר רק לשמור.");
        r.speech = "פותח את לוח השנה: " + title + ", " + Txt.dayName(c) + " ב" + Txt.hm(c);
        r.act(Action.EVENT_ADD, null, title + "|" + begin + "|" + (begin + 3600000L));
        return r;
    }

    // ---------- פתקים ----------

    Reply addNote(String text) {
        Notes.add(env, text);
        Reply r = new Reply("נרשם", "note", text);
        r.speech = "רשמתי: " + text;
        r.act(Action.SAY, "הפתקים שלי", "מה רשמתי").act(Action.SAY, "בטל", "מחק את הפתק האחרון", "delete");
        return r;
    }

    Reply listNotes() {
        List<Notes.Note> all = Notes.all(env);
        if (all.isEmpty()) return new Reply("אין פתקים. אפשר לומר למשל \"רשום פתק לקנות חלב\".").icon("note");
        Calendar now = env.now();
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        int n = Math.min(all.size(), 12);
        for (int i = 0; i < n; i++) {
            Notes.Note note = all.get(i);
            sb.append("• ").append(note.text).append("  (").append(Notes.when(note, now)).append(")\n");
            if (i < 5) sp.append(note.text).append(". ");
        }
        if (all.size() > n) sb.append("ועוד ").append(all.size() - n).append("…");
        Reply r = new Reply(all.size() == 1 ? "פתק אחד" : all.size() + " פתקים", "note", sb.toString().trim());
        r.speech = r.title + ". " + sp;
        StringBuilder plain = new StringBuilder();
        for (Notes.Note note : all) plain.append("- ").append(note.text).append('\n');
        r.act(Action.SHARE, "שתף", plain.toString().trim(), "share");
        return r;
    }

    Reply searchNotes(String q) {
        String query = q.trim();
        List<Notes.Note> hits = Notes.search(env, query);
        if (hits.isEmpty()) return new Reply("לא מצאתי פתק על \"" + query + "\".").icon("note");
        Calendar now = env.now();
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        for (int i = 0; i < hits.size() && i < 10; i++) {
            sb.append("• ").append(hits.get(i).text).append("  (").append(Notes.when(hits.get(i), now)).append(")\n");
            if (i < 3) sp.append(hits.get(i).text).append(". ");
        }
        Reply r = new Reply(hits.size() == 1 ? "פתק אחד" : hits.size() + " פתקים", "note", sb.toString().trim());
        r.speech = r.title + ". " + sp;
        return r;
    }

    Reply removeLastNote() {
        List<Notes.Note> all = Notes.all(env);
        if (all.isEmpty() || !Notes.removeLast(env)) return new Reply("אין פתקים.").icon("note");
        return new Reply("הפתק נמחק", "note", all.get(0).text);
    }

    // ---------- רשימת קניות ----------

    static final String LIST = "(רשימת הקניות|רשימת קניות|הרשימה|רשימה)";

    /** טקסט כמעט גולמי - עם פסיקים (הנרמול הרגיל מוחק אותם), לפירוק פריטים. */
    static String soft(String raw) {
        String t = raw.replace('׳', '\'').replace('״', '"');
        t = t.replace(":", " ").replace(",", " , ").replaceAll("[?!.;]+(\\s|$)", " ");
        t = t.replaceAll("^\\s*(עוזר|היי עוזר)[,\\s]+", "");
        return t.replaceAll("\\s+", " ").trim();
    }

    Reply shopping(String t, String raw) {
        if (!t.contains("רשימ") && !t.startsWith("קניתי") && !t.endsWith("קניות")) return null;
        String s = soft(raw);
        Matcher m;
        // רשימה חדשה עם פריטים: "תעשה לי רשימה: שני לחם, תבנית ביצים, גבינה"
        if ((m = Pattern.compile("^(תיצור|צור|תכין|הכן|תעשה|עשה|תפתח|פתח|תרשום|רשום|תכתוב|כתוב)( לי)? " + LIST
                + "( חדשה)?( של| עם| ב)?\\s+(.+)$").matcher(s)).find()) {
            Notes.replaceShopping(env, Notes.split(m.group(6)));
            return showList("רשימה חדשה");
        }
        if (t.matches("^(תיצור|צור|תכין|הכן|תעשה|עשה|תפתח|פתח|תתחיל|התחל)( לי)? " + LIST + "( חדשה)?$")) {
            List<String> old = Notes.shopping(env);
            if (!old.isEmpty() && !t.endsWith("חדשה")) {
                return new Reply("כבר יש רשימת קניות עם " + old.size() + " פריטים.").icon("cart")
                        .act(Action.SAY, "הצג", "הצג את רשימת הקניות").act(Action.SAY, "רשימה חדשה", "צור רשימת קניות חדשה");
            }
            Notes.replaceShopping(env, new ArrayList<>());
            Reply r = new Reply("נוצרה רשימת קניות", "cart", "אפשר להוסיף, למשל: \"תוסיף ביצים לרשימת הקניות\".");
            r.speech = "יצרתי רשימת קניות. מה להוסיף?";
            r.ask = true;
            return r;
        }
        String verbs = "^(תוסיף|הוסף|תוסיפי|הוסיפי|תכניס|הכנס|תרשום|רשום|תרשמי|תכתוב|כתוב|שים|תשים)( לי)?( את)?";
        String what = null;
        if ((m = Pattern.compile(verbs + "\\s+(.+?)\\s+(אל |ל-|ל|ב)" + LIST + "( שלי)?$").matcher(s)).find()) what = m.group(4);
        else if ((m = Pattern.compile(verbs + "\\s+(אל |ל-|ל|ב)" + LIST + "( שלי)?\\s+(.+)$").matcher(s)).find()) what = m.group(7);
        // "תוסיף לחם לקניות" - גם בלי המילה "רשימה", אבל רק עם פועל הוספה ("תרשום ללכת לקניות" הוא פתק)
        //  ו"תרשום ביצים לקניות" הוא הוספה כשאין שם פועל ("ללכת", "לצאת") אחרי הפועל
        else if ((m = Pattern.compile("^(תוסיף|הוסף|תוסיפי|הוסיפי|תכניס|הכנס|שים|תשים)( לי)?( את)?\\s+(.+?)\\s+(אל |ל-|ל|ב)(ה)?קניות$").matcher(s)).find()) what = m.group(4);
        else if ((m = Pattern.compile("^(תרשום|רשום|תכתוב|כתוב)( לי)?( את)?\\s+((?!ל[א-ת]{3,} )(?!ש)(?!פתק)\\S+( \\S+)?)\\s+(ל|ב)(ה)?קניות$").matcher(s)).find()) what = m.group(4);
        if (what != null) {
            List<String> added = Notes.addShopping(env, Notes.split(what));
            int n = Notes.shopping(env).size();
            Reply r = new Reply("רשימת קניות (" + n + ")", "cart", added.isEmpty() ? "כבר ברשימה." : "נוסף: " + Txt.join(added, ", "));
            r.speech = added.isEmpty() ? "זה כבר ברשימה" : "הוספתי " + Txt.join(added, ", ");
            r.act(Action.SAY, "הצג רשימה", "הצג את רשימת הקניות", "list");
            return r;
        }
        String rem = null;
        if ((m = Pattern.compile("^(תמחק|מחק|תסיר|הסר|תוריד|הורד)( את)?\\s+(.+?)\\s+מ(ה)?" + LIST + "$").matcher(t)).find()) rem = m.group(3);
        else if ((m = Pattern.compile("^קניתי( את)?\\s+(.+)$").matcher(t)).find()) rem = m.group(2);
        if (rem != null) {
            List<String> gone = new ArrayList<>();
            for (String p : Notes.split(rem)) {
                String x = Notes.removeShopping(env, p);
                if (x != null) gone.add(x);
            }
            if (gone.isEmpty()) return new Reply("לא מצאתי את זה ברשימת הקניות.").icon("cart");
            return new Reply("רשימת קניות (" + Notes.shopping(env).size() + ")", "cart", "הוסר: " + Txt.join(gone, ", "));
        }
        if (t.matches("^(נקה|תנקה|מחק|תמחק|רוקן|תרוקן|אפס|תאפס)( את)?( כל)? (רשימת הקניות|רשימת קניות|הרשימה)$")) {
            Notes.replaceShopping(env, new ArrayList<>());
            return new Reply("רשימת הקניות רוקנה (עותק אחרון נשמר לגיבוי).").icon("cart");
        }
        // "מה ברשימה" מציג; משפט ארוך שרק מזכיר "הרשימה" (רשימת השמעה, רשימת משימות) - לא
        if (t.matches(".*(רשימת הקניות|רשימת קניות).*") && !t.matches("^(שלח|תשלח|שתף|תשתף|תזכיר|הזכר) .*")) return showList(null);
        if (t.matches("^(מה|מה יש|מה נשאר|מה כתוב|מה יש לי|תראה|הראה|הצג|תציג|תקריא|הקרא|פתח|תפתח|תגיד)( לי)?( את| מה)?( יש| נשאר| כתוב)?( לי)? ?(ברשימה|הרשימה)( שלי)?$")
                || t.matches("^(ה)?רשימה( שלי)?$")) return showList(null);
        return null;
    }

    Reply showList(String title) {
        List<String> items = Notes.shopping(env);
        if (items.isEmpty()) {
            Reply r = new Reply("רשימת הקניות ריקה. אפשר לומר \"תוסיף חלב לרשימת הקניות\".").icon("cart");
            r.title = title;
            return r;
        }
        StringBuilder sb = new StringBuilder(), plain = new StringBuilder("רשימת קניות:\n");
        for (int i = 0; i < items.size(); i++) {
            sb.append(i + 1).append(". ").append(items.get(i)).append('\n');
            plain.append("- ").append(items.get(i)).append('\n');
        }
        Reply r = new Reply((title != null ? title + " - " : "") + "רשימת קניות (" + items.size() + ")", "cart", sb.toString().trim());
        r.speech = "ברשימה: " + Txt.join(items, ", ");
        String txt = plain.toString().trim();
        r.act(Action.COPY, "העתק", txt, "copy").act(Action.SHARE, "שתף", txt, "share");
        return r;
    }

    // ---------- מצב רשימה והכתבה ----------

    Reply listStart(boolean shopping, String title, boolean dict) {
        b.listItems = new ArrayList<>();
        b.dictMode = dict;
        b.listShop = shopping;
        if (dict) {
            b.listTitle = null;
            Reply r = new Reply("הכתבה", "text", "דבר, ואני כותב. אפשר לומר \"פסיק\", \"נקודה\", \"סימן שאלה\", \"רד שורה\".\n"
                    + "\"מחק את האחרון\" - מוחק את הקטע האחרון. \"עצור הכתבה\" - שומר. \"בטל הכתבה\" - בלי לשמור.");
            r.speech = "מצב הכתבה. דבר.";
            r.act(Action.SAY, "עצור ושמור", "עצור הכתבה", "check").act(Action.SAY, "בטל", "בטל הכתבה", "close");
            return r;
        }
        b.listTitle = title == null || title.trim().isEmpty() ? null : title.trim();
        Reply r = new Reply(listCardTitle(), "list", "כל משפט שתגיד ייכנס כשורה נפרדת.\n"
                + "\"מחק את האחרון\" - מוחק שורה. \"סיים\" - שומר" + (shopping ? " ברשימת הקניות" : " כפתק") + ". \"בטל רשימה\" - בלי לשמור.");
        r.speech = "מצב רשימה. אמור את הפריט הראשון.";
        r.act(Action.SAY, "סיים ושמור", "סיים", "check").act(Action.SAY, "בטל", "בטל רשימה", "close");
        return r;
    }

    String listCardTitle() {
        if (b.dictMode) return "הכתבה";
        return b.listShop ? "רשימת קניות" : b.listTitle != null ? "רשימה: " + b.listTitle : "רשימה";
    }

    Reply listLine(String text, String speech) {
        Reply r = new Reply(listCardTitle(), b.dictMode ? "text" : "list", text);
        r.append = true;
        r.continuation = true;
        r.sep = "\n";
        r.speech = speech;
        return r;
    }

    Reply listStep(String raw, String t) {
        List<String> items = b.listItems;
        if (b.dictMode) return dictStep(raw, t);
        if (t.matches("^(סיים|סיימתי|תסיים|סיום|זהו|זה הכל|זה הכול|שמור|תשמור|שמור את הרשימה|סוף|סוף רשימה|סיים רשימה)$")) return listFinish();
        if (t.matches("^(בטל רשימה|בטל את הרשימה|תבטל את הרשימה|מחק את הרשימה|בטל הכל|בטל הכול|צא בלי לשמור)$")) {
            b.listItems = null;
            return new Reply(listCardTitle(), "list", "הרשימה בוטלה ולא נשמרה.");
        }
        if (t.matches("^(מחק|תמחק|בטל|תבטל|הסר|תסיר)( את)?( ה)?(אחרון|שורה האחרונה|פריט האחרון|האחרון|אחרונה)$|^(טעות|מחק)$")) {
            if (items.isEmpty()) return listLine("(הרשימה ריקה)", "הרשימה ריקה");
            String gone = items.remove(items.size() - 1);
            return listLine("✗ נמחק: " + gone, "נמחק");
        }
        if (t.matches("^(מה ברשימה|תקריא את הרשימה|הקרא את הרשימה|תקריא|כמה פריטים|כמה יש|מה יש ברשימה)$")) {
            if (items.isEmpty()) return listLine("(הרשימה ריקה)", "הרשימה ריקה");
            return listLine("עד עכשיו " + items.size() + " פריטים.", "עד עכשיו: " + Txt.join(items, ", "));
        }
        String item = Txt.spoken(raw).trim().replaceAll("[.!?,;:]+$", "").replace('\n', ' ').trim();
        if (item.isEmpty()) return listLine("(לא נשמע)", "");
        items.add(item);
        // בלי הקראה - כדי שאפשר יהיה להמשיך מיד לפריט הבא
        return listLine(items.size() + ". " + item, "");
    }

    Reply dictStep(String raw, String t) {
        List<String> parts = b.listItems;
        if (t.matches("^(בטל הכתבה|בטל את ההכתבה|תבטל את ההכתבה|מחק את ההכתבה|צא בלי לשמור)$")) {
            b.listItems = null;
            b.dictMode = false;
            return new Reply("הכתבה", "text", "ההכתבה בוטלה ולא נשמרה.");
        }
        if (t.matches("^(מחק|תמחק|בטל|תבטל|הסר|תסיר)( את)?( ה)?(אחרון|קטע האחרון|משפט האחרון|האחרון|אחרונה)$|^(טעות|מחק)$")) {
            if (parts.isEmpty()) return listLine("(עוד לא נכתב כלום)", "");
            String gone = parts.remove(parts.size() - 1);
            return listLine("✗ נמחק: " + gone, "נמחק");
        }
        // "עצור הכתבה" - גם בסוף קטע ("... וזהו עצור הכתבה")
        Matcher m = Pattern.compile("^(.*?)[\\s,.]*(עצור|תעצור|עצרי|סיים|תסיים|סיום|סוף|הפסק|תפסיק|שמור|תשמור)( את)? (ה)?הכתבה[.!?]*$",
                Pattern.DOTALL).matcher(raw.trim());
        boolean stop = m.find();
        String text = Txt.spoken(stop ? m.group(1) : raw);
        Reply r = null;
        if (!text.isEmpty()) {
            parts.add(text);
            r = listLine(text, "");
            // ממשיכים באותה שורה; אחרי ירידת שורה / סימן - בלי רווח נוסף
            r.sep = parts.size() == 1 ? "\n" : text.matches("(?s)^[,.?!:\\n].*") ? "" : " ";
            if (!r.sep.isEmpty() && Txt.dictText(parts.subList(0, parts.size() - 1)).endsWith("\n")) r.sep = "";
        }
        if (stop) return dictFinish();
        return r != null ? r : listLine("(לא נשמע)", "");
    }

    Reply dictFinish() {
        List<String> parts = b.listItems;
        b.listItems = null;
        b.dictMode = false;
        String text = parts == null ? "" : Txt.dictText(parts).trim();
        if (text.isEmpty()) return new Reply("הכתבה", "text", "לא הוכתב כלום - לא נשמר קובץ.");
        Calendar c = env.now();
        String name = String.format(Locale.ROOT, "הכתבה %04d-%02d-%02d %02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        int words = text.split("\\s+").length;
        Reply r = new Reply("ההכתבה נשמרה (" + words + " מילים)", "text", text + "\n\nנשמר בתיקייה: מסמכים/עוזר/הכתבות");
        r.speech = "ההכתבה נשמרה.";
        r.act(Action.SAVE, null, "הכתבות/" + name + ".txt|" + text);
        r.act(Action.SHARE, "שתף", text.length() > 20000 ? text.substring(0, 20000) : text, "share");
        r.act(Action.COPY, "העתק", text, "copy");
        return r;
    }

    Reply listFinish() {
        List<String> items = b.listItems;
        b.listItems = null;
        if (items == null || items.isEmpty()) return new Reply(listCardTitle(), "list", "הרשימה ריקה - לא נשמר כלום.");
        if (b.listShop) {
            List<String> all = new ArrayList<>();
            for (String s : items) all.addAll(Notes.split(s));
            Notes.addShopping(env, all);
        } else {
            Notes.add(env, (b.listTitle != null ? b.listTitle + ": " : "רשימה: ") + Txt.join(items, ", "));
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) sb.append(i + 1).append(". ").append(items.get(i)).append('\n');
        Reply r = new Reply((b.listShop ? "נוסף לרשימת הקניות" : "נשמר כפתק") + " (" + items.size() + " פריטים)", "list", sb.toString().trim());
        r.speech = "נשמרו " + items.size() + " פריטים" + (b.listShop ? " ברשימת הקניות." : " בפתק.");
        r.act(Action.SAY, b.listShop ? "רשימת הקניות" : "הפתקים שלי", b.listShop ? "הצג את רשימת הקניות" : "מה רשמתי");
        return r;
    }
}
