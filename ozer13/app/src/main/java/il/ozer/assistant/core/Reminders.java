// מקור: "עוזר אישי" של יאיר דניאל (github.com/YairDaniel11/ozer-ishi-android, Reminders.java), עם שינויים.
package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * תזכורות: קובץ פרטי (שורה = id\tזמן\tטקסט[\tחזרה]), התזמון עצמו דרך Env.schedule.
 * חזרה = ימים@שעה: D כל יום / W<1-7> יום בשבוע (Calendar.DAY_OF_WEEK); שעה HH:MM או z<אינדקס זמן><+/-דקות>
 * (99 = הדלקת נרות). אחרי הפעלה - חד פעמית נמחקת, חוזרת עוברת למועד הבא.
 */
public final class Reminders {
    private Reminders() {
    }

    static final String FILE = "reminders.txt";
    public static final int CANDLES = 99;

    public static final class Item {
        public final int id;
        public final long at;
        public final String text;
        public final String rule;

        Item(int id, long at, String text, String rule) {
            this.id = id;
            this.at = at;
            this.text = text;
            this.rule = rule == null ? "" : rule;
        }

        public boolean repeats() {
            return !rule.isEmpty();
        }

        public String when(Calendar now) {
            String next = Txt.when(at, now);
            return repeats() ? ruleText(rule) + " (הבאה: " + next + ")" : next;
        }
    }

    public static synchronized List<Item> all(Env env) {
        List<Item> out = new ArrayList<>();
        String s = env.read(FILE);
        if (s == null) return out;
        for (String line : s.split("\n")) {
            String[] p = line.split("\t", 4);
            if (p.length < 3) continue;
            try {
                out.add(new Item(Integer.parseInt(p[0]), Long.parseLong(p[1]), p[2].trim(), p.length > 3 ? p[3].trim() : ""));
            } catch (NumberFormatException ignored) {
            }
        }
        out.sort((a, b) -> Long.compare(a.at, b.at));
        return out;
    }

    private static void save(Env env, List<Item> items) {
        StringBuilder sb = new StringBuilder();
        for (Item i : items) {
            sb.append(i.id).append('\t').append(i.at).append('\t').append(i.text);
            if (i.repeats()) sb.append('\t').append(i.rule);
            sb.append('\n');
        }
        env.write(FILE, sb.toString());
    }

    public static synchronized Item add(Env env, long at, String text, String rule) {
        List<Item> items = all(env);
        int id = 1;
        for (Item i : items) id = Math.max(id, i.id + 1);
        Item it = new Item(id, at, text.replace('\n', ' ').replace('\t', ' ').trim(), rule);
        items.add(it);
        save(env, items);
        env.schedule(it.id, it.at, it.text);
        return it;
    }

    public static synchronized void remove(Env env, int id) {
        List<Item> keep = new ArrayList<>();
        for (Item i : all(env)) {
            if (i.id == id) env.unschedule(i.id);
            else keep.add(i);
        }
        save(env, keep);
    }

    public static synchronized void clear(Env env) {
        for (Item i : all(env)) env.unschedule(i.id);
        env.write(FILE, "");
    }

    public static synchronized Item find(Env env, int id) {
        for (Item i : all(env)) if (i.id == id) return i;
        return null;
    }

    /** אחרי שהתזכורת צלצלה: חד פעמית נמחקת, חוזרת עוברת למועד הבא. מחזיר את הטקסט. */
    public static synchronized String fired(Env env, int id) {
        Item it = find(env, id);
        if (it == null) return null;
        if (it.repeats()) {
            long n = next(env, it.rule, Math.max(env.now().getTimeInMillis(), it.at) + 60000);
            if (n > 0) {
                move(env, it, n);
                return it.text;
            }
        }
        remove(env, id);
        return it.text;
    }

    /** אחרי הפעלה מחדש של המכשיר/שינוי שעון: תזמון מחדש (חוזרת שהוחמצה - למועד הבא שלה). */
    public static synchronized void rescheduleAll(Env env) {
        long now = env.now().getTimeInMillis();
        for (Item i : all(env)) {
            if (i.repeats() && i.at < now - 60000) {
                long n = next(env, i.rule, now);
                if (n > 0) {
                    move(env, i, n);
                    continue;
                }
            }
            env.schedule(i.id, i.at, i.text);
        }
    }

    /** דחייה (נודניק): התזכורת נקבעת שוב בעוד minutes דקות. */
    public static synchronized Item snooze(Env env, String text, int minutes) {
        return add(env, env.now().getTimeInMillis() + minutes * 60000L, text, "");
    }

    private static void move(Env env, Item it, long at) {
        List<Item> items = all(env);
        Item moved = new Item(it.id, at, it.text, it.rule);
        for (int k = 0; k < items.size(); k++) if (items.get(k).id == it.id) items.set(k, moved);
        save(env, items);
        env.schedule(moved.id, moved.at, moved.text);
    }

    // ---------- זמני היום וחזרה ----------

    public static Zmanim.City city(Env env) {
        return Zmanim.city(intPref(env, "city", 0));
    }

    static int intPref(Env env, String key, int def) {
        try {
            return Integer.parseInt(env.pref(key, String.valueOf(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static String zmanName(int idx) {
        if (idx == CANDLES) return "הדלקת נרות";
        String[] n = {"עלות השחר", "עלות השחר (72 דקות)", "הנץ", "סוף זמן קריאת שמע (מג\"א)", "סוף זמן קריאת שמע",
                "סוף זמן תפילה (מג\"א)", "סוף זמן תפילה", "חצות היום", "מנחה גדולה", "מנחה קטנה", "פלג המנחה",
                "השקיעה", "צאת הכוכבים", "צאת הכוכבים לר\"ת"};
        return idx >= 0 && idx < n.length ? n[idx] : "?";
    }

    static Integer zmanMinutes(Env env, Calendar day, int idx) {
        Zmanim.City city = city(env);
        int[] z = Zmanim.of(day, city);
        if (z == null) return null;
        if (idx == CANDLES) return z[Zmanim.SHKIA] - Zmanim.candleMinutes(city, intPref(env, "candles", 0));
        if (idx < 0 || idx >= z.length) return null;
        return z[idx];
    }

    /** מועד ביום day לפי "HH:MM" או "z<אינדקס><+/-דקות>"; -1 אם אי אפשר. */
    public static long timeOn(Env env, Calendar day, String time) {
        int minutes;
        try {
            if (time.startsWith("z")) {
                int sign = Math.max(time.indexOf('+'), time.indexOf('-'));
                if (sign < 0) return -1;
                int idx = Integer.parseInt(time.substring(1, sign));
                int off = Integer.parseInt(time.substring(sign + 1));
                if (time.charAt(sign) == '-') off = -off;
                Integer z = zmanMinutes(env, day, idx);
                if (z == null) return -1;
                minutes = z + off;
            } else {
                String[] p = time.split(":");
                minutes = Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
            }
        } catch (RuntimeException e) {
            return -1;
        }
        Calendar x = (Calendar) day.clone();
        x.set(Calendar.HOUR_OF_DAY, 0);
        x.set(Calendar.MINUTE, 0);
        x.set(Calendar.SECOND, 0);
        x.set(Calendar.MILLISECOND, 0);
        int dayShift = minutes >= 0 ? minutes / 1440 : -((-minutes + 1439) / 1440);
        minutes -= dayShift * 1440;
        x.add(Calendar.DAY_OF_MONTH, dayShift);
        x.set(Calendar.HOUR_OF_DAY, minutes / 60);
        x.set(Calendar.MINUTE, minutes % 60);
        return x.getTimeInMillis();
    }

    /** המועד הבא אחרי after לפי כלל ("D@08:00", "W6@z99-10", "W7@z12+0"); -1 אם אין. */
    public static long next(Env env, String rule, long after) {
        int at = rule.indexOf('@');
        if (at < 0) return -1;
        String days = rule.substring(0, at), time = rule.substring(at + 1);
        Calendar d = env.now();
        d.setTimeInMillis(after);
        d.set(Calendar.HOUR_OF_DAY, 0);
        d.set(Calendar.MINUTE, 0);
        d.set(Calendar.SECOND, 0);
        d.set(Calendar.MILLISECOND, 0);
        for (int k = 0; k < 9; k++) {
            int dow = d.get(Calendar.DAY_OF_WEEK);
            if (days.equals("D") || (days.startsWith("W") && days.indexOf((char) ('0' + dow), 1) > 0)) {
                long t = timeOn(env, d, time);
                if (t > after) return t;
            }
            d.add(Calendar.DAY_OF_MONTH, 1);
        }
        return -1;
    }

    private static final String[] DAY_NAMES = {"", "ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת"};

    public static String ruleText(String rule) {
        int at = rule.indexOf('@');
        if (at < 0) return rule;
        String days = rule.substring(0, at), time = rule.substring(at + 1);
        String d;
        if (days.equals("D")) d = "כל יום";
        else if (days.equals("W6") && time.startsWith("z" + CANDLES)) d = "כל ערב שבת";
        else if (days.equals("W7")) d = "כל שבת";
        else if (days.length() == 2 && days.charAt(1) >= '1' && days.charAt(1) <= '7') d = "כל יום " + DAY_NAMES[days.charAt(1) - '0'];
        else d = "כל שבוע";
        if (!time.startsWith("z")) return d + " ב-" + time;
        int sign = Math.max(time.indexOf('+'), time.indexOf('-'));
        if (sign < 0) return d;
        try {
            int idx = Integer.parseInt(time.substring(1, sign));
            int off = Integer.parseInt(time.substring(sign + 1));
            return d + ", " + offsetText(off, time.charAt(sign) == '-') + zmanName(idx);
        } catch (NumberFormatException e) {
            return d;
        }
    }

    public static String offsetText(int minutes, boolean before) {
        if (minutes == 0) return "בזמן ";
        String len = minutes == 1 ? "דקה" : minutes == 15 ? "רבע שעה" : minutes == 30 ? "חצי שעה" : minutes == 60 ? "שעה"
                : minutes % 60 == 0 ? (minutes / 60) + " שעות" : minutes + " דקות";
        return len + (before ? " לפני " : " אחרי ");
    }

    static String hhmm(int h, int m) {
        return String.format(Locale.ROOT, "%02d:%02d", h, m);
    }
}
