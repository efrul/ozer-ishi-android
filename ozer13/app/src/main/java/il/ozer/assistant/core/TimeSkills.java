package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** שעה ותאריך, לוח עברי (פרשה, חגים, עומר, ראש חודש), זמני היום, לימוד יומי, יומן, מניינים וסיכום יומי. */
final class TimeSkills {
    private final Brain b;
    private final Env env;

    TimeSkills(Brain b) {
        this.b = b;
        env = b.env;
    }

    Zmanim.City city() {
        return Reminders.city(env);
    }

    int candles() {
        return Reminders.intPref(env, "candles", 0);
    }

    private int minutesNow(Calendar c) {
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    // ---------- שעה ותאריך ----------

    Reply time() {
        Calendar c = env.now();
        Reply r = new Reply(null, "time", Txt.dayName(c) + ", " + HebDate.of(c));
        r.hero = Txt.hm(c);
        r.speech = "השעה " + Txt.hm(c);
        return r;
    }

    Reply date(boolean hebrewFirst) {
        Calendar c = env.now();
        String day = Txt.dayName(c), greg = Txt.gregText(c);
        HebDate heb = HebDate.of(c);
        StringBuilder sb = new StringBuilder(hebrewFirst ? greg : heb.toString());
        // אחרי השקיעה התאריך העברי כבר מתחלף
        int[] z = Zmanim.of(c, city());
        Calendar next = (Calendar) c.clone();
        next.add(Calendar.DAY_OF_MONTH, 1);
        if (z != null && minutesNow(c) >= z[Zmanim.SHKIA]) sb.append("\nמהשקיעה כבר ").append(HebDate.of(next));
        Reply r = new Reply("היום " + day, "calendar", sb.toString());
        r.hero = hebrewFirst ? heb.toString() : greg;
        r.speech = "היום " + day + ", " + (hebrewFirst ? heb + ". " + greg : greg + ". " + heb);
        return r;
    }

    /** פרשת השבוע (מנהג ארץ ישראל) לשבת הקרובה, או לזו שאחריה. */
    Reply parasha(boolean next) {
        Calendar c = Parasha.nextShabbat(env.now());
        if (next) c.add(Calendar.DAY_OF_MONTH, 7);
        String name = Parasha.of(c);
        if (name == null) return Reply.fail("לא הצלחתי לחשב את הפרשה.");
        String what = Parasha.isPortion(name) ? "פרשת " + name : name;
        Reply r = new Reply(next ? "בשבת הבאה" : "פרשת השבוע", "book", "שבת " + HebDate.of(c) + "\n" + Txt.gregText(c));
        r.hero = what;
        r.speech = (next ? "בשבת הבאה: " : "השבת: ") + what;
        if (!next) r.act(Action.SAY, "בשבת הבאה", "מה פרשת השבוע הבא");
        return r;
    }

    // ---------- יומן ----------

    long dayStart(int offset) {
        Calendar c = env.now();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_MONTH, offset);
        return c.getTimeInMillis();
    }

    private String eventTime(Env.CalEvent e, Calendar like) {
        return e.allDay ? "כל היום" : Txt.hm(e.begin, like);
    }

    /** days: 0 = היום, -1 = מחר, 7 = שבעת הימים הקרובים. */
    Reply agenda(int days, String raw) {
        long from, to;
        String label;
        Calendar now = env.now();
        if (days == -1) {
            from = dayStart(1);
            to = dayStart(2);
            label = "מחר";
        } else if (days == 7) {
            from = now.getTimeInMillis();
            to = dayStart(8);
            label = "בשבוע הקרוב";
        } else {
            from = dayStart(0);
            to = dayStart(1);
            label = "היום";
        }
        if (!env.granted(Env.CALENDAR)) return Brain.needPerm("כדי לקרוא את היומן צריך הרשאה ללוח השנה.", raw, Env.CALENDAR);
        List<Env.CalEvent> ev = env.events(from, to);
        if (ev == null) return Reply.fail("לא נמצא לוח שנה במכשיר.");
        List<Reminders.Item> rem = new ArrayList<>();
        for (Reminders.Item i : Reminders.all(env)) if (i.at >= from && i.at < to) rem.add(i);
        if (ev.isEmpty() && rem.isEmpty()) {
            return new Reply("אין אירועים " + label + ".").icon("event")
                    .act(Action.SAY, "הוסף אירוע", "תוסיף ליומן");
        }
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        for (Env.CalEvent e : ev) {
            Calendar c = (Calendar) now.clone();
            c.setTimeInMillis(e.begin);
            String when = (days == 7 ? Txt.dayName(c) + " " : "") + eventTime(e, now);
            sb.append("• ").append(when).append(" - ").append(e.title).append('\n');
            sp.append(e.allDay ? "" : "ב-" + Txt.hm(e.begin, now) + " ").append(e.title).append(". ");
        }
        for (Reminders.Item i : rem) {
            sb.append("• תזכורת ").append(Txt.when(i.at, now)).append(" - ").append(i.text).append('\n');
            sp.append("תזכורת: ").append(i.text).append(". ");
        }
        int n = ev.size() + rem.size();
        Reply r = new Reply(label + ": " + (n == 1 ? "פריט אחד" : n + " פריטים"), "event", sb.toString().trim());
        r.speech = r.title + ". " + sp;
        if (days == 0) r.act(Action.SAY, "מחר", "מה יש לי מחר");
        return r;
    }

    // ---------- זמני היום ----------

    /** מילות מפתח -> אינדקס ב-Zmanim.NAMES. הארוך קודם. */
    static final String[][] ZMAN_WORDS = {
            {"סוף זמן קריאת שמע", "4"}, {"סוף זמן ק\"ש", "4"}, {"זמן קריאת שמע", "4"}, {"קריאת שמע", "4"}, {"ק\"ש", "4"},
            {"סוף זמן תפילה", "6"}, {"זמן תפילה", "6"}, {"סוף זמן תפלה", "6"},
            {"עלות השחר", "0"}, {"הנץ", "2"}, {"נץ החמה", "2"}, {"זריחה", "2"}, {"הזריחה", "2"},
            {"חצות", "7"}, {"מנחה גדולה", "8"}, {"מנחה קטנה", "9"}, {"פלג המנחה", "10"}, {"פלג", "10"},
            {"השקיעה", "11"}, {"שקיעה", "11"}, {"שקיעת החמה", "11"}, {"שקיעת השמש", "11"}, {"השמש שוקעת", "11"}, {"צאת הכוכבים", "12"}, {"רבנו תם", "13"}, {"רבינו תם", "13"}};

    private static final Pattern ZMAN_DAY = Pattern.compile("(?:^| )(?:ב|ל|של )?(?:יום (ראשון|שני|שלישי|רביעי|חמישי|שישי)|(שבת))(?: הקרוב| הקרובה| הבא| הבאה)?(?= |$)");
    private static final String[] WEEKDAYS = {"ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת"};

    /** היום שעליו שואלים: {כמה ימים מהיום, איך קוראים לו}. "מחר", "מחרתיים", "ביום שלישי", "בשבת"; בלי יום - היום. */
    private Object[] zmanDay(String t) {
        if (t.matches(".*(^| )מחרתיים( |$).*")) return new Object[]{2, "מחרתיים"};
        if (t.contains("מחר")) return new Object[]{1, "מחר"};
        Matcher m = ZMAN_DAY.matcher(t);
        if (m.find()) {
            String name = m.group(1) != null ? m.group(1) : "שבת";
            int want = java.util.Arrays.asList(WEEKDAYS).indexOf(name) + 1;   // Calendar.SUNDAY = 1
            int off = (want - env.now().get(Calendar.DAY_OF_WEEK) + 7) % 7;
            if (off > 0) return new Object[]{off, name.equals("שבת") ? "בשבת" : "ביום " + name};
        }
        return new Object[]{0, "היום"};
    }

    Reply zmanim(String t) {
        if (t.matches(".*(הדלקת נרות|כניסת שבת|כניסת השבת|נכנסת שבת|נכנסת השבת|מתי שבת).*")) return shabbat(true);
        if (t.matches(".*(יציאת שבת|יציאת השבת|מוצאי שבת|צאת שבת|צאת השבת|יוצאת שבת|יוצאת השבת|מוצ\"ש).*")) return shabbat(false);
        Object[] zd = zmanDay(t);
        int off = (Integer) zd[0];
        String when = (String) zd[1];
        boolean today = off == 0;
        Calendar day = env.now();
        day.add(Calendar.DAY_OF_MONTH, off);
        if (t.matches(".*(זמני היום|זמני תפילה|זמני התפילה|זמנים להיום|זמני מחר|זמני מחרתיים|זמני ב?שבת|זמני ב?יום \\S+|כל הזמנים|לוח זמנים|זמני הלכה).*")) {
            return zmanimList(day, when);
        }
        int idx = -1, len = 0;
        for (String[] kw : ZMAN_WORDS) {
            if (kw[0].length() > len && t.contains(kw[0])) {
                idx = Integer.parseInt(kw[1]);
                len = kw[0].length();
            }
        }
        if (idx < 0) return null;
        // "מה זה שקיעה" - שאלה על המושג, לא על הזמן
        if (t.matches("^(מה זה|מה זאת|מי זה|מה פירוש|מה הפירוש).*")) return null;
        Zmanim.City c = city();
        int[] z = Zmanim.of(day, c);
        if (z == null) return Reply.fail("לא ניתן לחשב את הזמנים למיקום הזה.");
        StringBuilder sb = new StringBuilder(Zmanim.NAMES[idx]).append(" ").append(when).append(" · ").append(c.name);
        if (idx == Zmanim.SHMA) sb.append("\n").append(Zmanim.NAMES[Zmanim.SHMA_MGA]).append(": ").append(Zmanim.hm(z[Zmanim.SHMA_MGA]));
        if (idx == Zmanim.TFILA) sb.append("\n").append(Zmanim.NAMES[Zmanim.TFILA_MGA]).append(": ").append(Zmanim.hm(z[Zmanim.TFILA_MGA]));
        if (idx == Zmanim.TZEIT) sb.append("\n").append(Zmanim.NAMES[Zmanim.TZEIT_RT]).append(": ").append(Zmanim.hm(z[Zmanim.TZEIT_RT]));
        if (idx == Zmanim.ALOT) sb.append("\n").append(Zmanim.NAMES[Zmanim.ALOT72]).append(": ").append(Zmanim.hm(z[Zmanim.ALOT72]));
        if (today && z[idx] > minutesNow(day)) sb.append("\n").append(Txt.inMinutes(z[idx] - minutesNow(day)));
        Reply r = new Reply(Zmanim.NAMES[idx].replaceAll(" *\\(.*\\)", ""), "sun", sb.toString());
        r.hero = Zmanim.hm(z[idx]);
        r.speech = Zmanim.NAMES[idx].replaceAll("\\(.*\\)", "") + " " + when + " ב" + Zmanim.hm(z[idx]);
        if (off <= 1) r.act(Action.SAY, "כל זמני " + when, off == 1 ? "זמני מחר" : "זמני היום");
        return r;
    }

    Reply zmanimList(Calendar day, String when) {
        boolean today = when.equals("היום");
        Zmanim.City c = city();
        int[] z = Zmanim.of(day, c);
        if (z == null) return Reply.fail("לא ניתן לחשב את הזמנים למיקום הזה.");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < z.length; i++) sb.append(Zmanim.NAMES[i]).append(": ").append(Zmanim.hm(z[i])).append("\n");
        sb.append("\nחישוב אסטרונומי בגובה פני הים - לא תחליף ללוח מוסמך.");
        String head = when.startsWith("ב") ? "הזמנים " + when : "זמני " + when;
        Reply r = new Reply(head + " - " + c.name, "sun", sb.toString());
        r.speech = head + " ב" + c.name + ": הנץ " + Zmanim.hm(z[Zmanim.NETZ])
                + ", סוף זמן קריאת שמע לפי הגר\"א " + Zmanim.hm(z[Zmanim.SHMA])
                + ", שקיעה " + Zmanim.hm(z[Zmanim.SHKIA]) + ", צאת הכוכבים " + Zmanim.hm(z[Zmanim.TZEIT]);
        if (today) r.act(Action.SAY, "זמני מחר", "זמני מחר");
        r.act(Action.OUR_SETTINGS, "שינוי עיר", "city", "location");
        return r;
    }

    /** enter: הדלקת נרות ביום שישי הקרוב; אחרת: יציאת שבת. */
    Reply shabbat(boolean enter) {
        Zmanim.City c = city();
        Calendar now = env.now(), d = env.now();
        int target = enter ? Calendar.FRIDAY : Calendar.SATURDAY;
        while (d.get(Calendar.DAY_OF_WEEK) != target) d.add(Calendar.DAY_OF_MONTH, 1);
        int[] z = Zmanim.of(d, c);
        if (z == null) return Reply.fail("לא ניתן לחשב את הזמנים למיקום הזה.");
        int mins = Zmanim.candleMinutes(c, candles());
        int key = enter ? z[Zmanim.SHKIA] - mins : z[Zmanim.TZEIT_RT];
        if (Txt.sameDay(d, now) && minutesNow(now) > key) {
            d.add(Calendar.DAY_OF_MONTH, 7);   // השבת הזו כבר עברה
            z = Zmanim.of(d, c);
            if (z == null) return Reply.fail("לא ניתן לחשב את הזמנים למיקום הזה.");
        }
        String date = HebDate.of(d).toString();
        Reply r;
        if (enter) {
            String candle = Zmanim.hm(z[Zmanim.SHKIA] - mins);
            r = new Reply("הדלקת נרות", "moon", c.name + " · " + mins + " דקות לפני השקיעה\nשקיעה: " + Zmanim.hm(z[Zmanim.SHKIA])
                    + "\nערב שבת, " + date);
            r.hero = candle;
            r.speech = "הדלקת נרות ב" + c.name + " בשעה " + candle;
            r.act(Action.SAY, "צאת השבת", "מתי יוצאת שבת");
        } else {
            r = new Reply("צאת השבת", "moon", c.name + "\nלרבנו תם: " + Zmanim.hm(z[Zmanim.TZEIT_RT]) + "\nשבת, " + date);
            r.hero = Zmanim.hm(z[Zmanim.TZEIT]);
            r.speech = "צאת השבת ב" + c.name + " בשעה " + Zmanim.hm(z[Zmanim.TZEIT]) + ", ולרבנו תם " + Zmanim.hm(z[Zmanim.TZEIT_RT]);
        }
        return r;
    }

    // ---------- חגים, עומר, ראש חודש ----------

    Reply holiday(Holidays.Holiday h) {
        long today = HebDate.rdOf(env.now());
        long s = Holidays.next(h, today);
        Calendar c = HebDate.toCalendar(s);
        long left = s - today;
        StringBuilder sb = new StringBuilder();
        Reply r;
        if (left <= 0) {
            int dayNo = (int) (today - s) + 1;
            String txt = h.days > 1 ? "היום היום ה-" + dayNo + " של " + h.name : "היום " + h.name;
            r = new Reply(h.name, "calendar", txt);
            r.speech = txt;
        } else {
            sb.append(Txt.dayName(c)).append(", ").append(HebDate.of(c)).append("\n").append(Txt.gregText(c));
            if (h.evening) sb.append("\nמתחיל בערב שלפני");
            if (h.name.equals("חנוכה")) sb.append("\nהדלקת נר ראשון: ").append(Txt.dayName(HebDate.toCalendar(s - 1))).append(" בערב");
            if (h.days > 1) sb.append("\n").append(h.days).append(" ימים");
            r = new Reply(h.name, "calendar", sb.toString());
            r.hero = left == 1 ? "מחר" : "בעוד " + left + " ימים";
            r.speech = h.name + " יחול ב" + Txt.dayName(c) + ", " + HebDate.of(c) + ", " + r.hero;
        }
        return r;
    }

    Reply omer() {
        Calendar now = env.now();
        long today = HebDate.rdOf(now);
        boolean night = false;   // אחרי השקיעה סופרים כבר את היום הבא
        int[] z = Zmanim.of(now, city());
        if (z != null) night = minutesNow(now) >= z[Zmanim.SHKIA];
        int n = Holidays.omer(night ? today + 1 : today);
        if (n == 0) {
            int y = HebDate.yearOf(today);
            long first = HebDate.rdOf(y, HebDate.nisan(y), 16);
            if (first <= today) first = HebDate.rdOf(y + 1, HebDate.nisan(y + 1), 16);
            long days = first - today - 1;
            return new Reply("ספירת העומר", "calendar", "עכשיו לא בימי ספירת העומר. הספירה מתחילה במוצאי יום ראשון של פסח ("
                    + (days <= 0 ? "הערב" : days == 1 ? "מחר בערב" : "בעוד " + days + " ימים") + ").");
        }
        Reply r = new Reply("ספירת העומר", "calendar", (night ? "הלילה סופרים: " : "היום ") + Holidays.omerText(n));
        r.hero = n + " לעומר";
        r.speech = r.text;
        return r;
    }

    Reply roshChodesh() {
        long today = HebDate.rdOf(env.now());
        long[] rc = Holidays.nextRoshChodesh(today);
        if (rc == null) return Reply.fail("לא הצלחתי לחשב.");
        String month = HebDate.monthName((int) rc[2], (int) rc[3]);
        Calendar a = HebDate.toCalendar(rc[0]);
        StringBuilder sb = new StringBuilder();
        if (rc[1] == 2) {
            Calendar b2 = HebDate.toCalendar(rc[0] + 1);
            sb.append(Txt.dayName(a)).append(" ו").append(Txt.dayName(b2).replace("יום ", ""));
        } else {
            sb.append(Txt.dayName(a));
        }
        sb.append("\n").append(Txt.gregText(a));
        long left = rc[0] - today;
        String when = left == 0 ? "היום" : left < 0 ? "היום (היום השני)" : left == 1 ? "מחר" : "בעוד " + left + " ימים";
        Reply r = new Reply("ראש חודש " + month, "moon", sb.toString());
        r.hero = when;
        r.speech = "ראש חודש " + month + ": " + sb.toString().replace("\n", ", ") + ", " + when;
        return r;
    }

    // ---------- לימוד יומי ----------

    Reply dafYomi(int offset) {
        Calendar c = env.now();
        c.add(Calendar.DAY_OF_MONTH, offset);
        int[] d = DafYomi.of(c);
        if (d == null) return Reply.fail("לא הצלחתי לחשב את הדף היומי.");
        String when = offset == 0 ? "היום" : offset == 1 ? "מחר" : "אתמול";
        Reply r = new Reply("הדף היומי " + when, "learn", "מחזור " + d[2]);
        r.hero = "מסכת " + DafYomi.NAMES[d[0]] + ", דף " + HebDate.gematria(d[1]);
        r.speech = "הדף היומי " + when + ": מסכת " + DafYomi.NAMES[d[0]] + ", דף " + d[1];
        if (offset != 1) r.act(Action.SAY, "הדף של מחר", "מה הדף היומי מחר");
        r.act(Action.COPY, "העתק", DafYomi.text(d), "copy");
        return r;
    }

    Reply rambamYomi(int offset) {
        Calendar c = env.now();
        c.add(Calendar.DAY_OF_MONTH, offset);
        String[] one = RambamYomi.one(c);
        String[][] three = RambamYomi.three(c);
        if (one == null || three == null) return Reply.fail("לא הצלחתי לחשב את הרמב\"ם היומי.");
        String when = offset == 0 ? "היום" : offset == 1 ? "מחר" : "אתמול";
        String threeText = RambamYomi.joinThree(three);
        Reply r = new Reply("הרמב״ם היומי " + when, "learn", "שלושה פרקים: " + threeText + "\nפרק אחד: " + one[0] + " " + one[1]);
        r.speech = "הרמב\"ם היומי " + when + ". שלושה פרקים: " + threeText + ". פרק אחד: " + one[0] + " פרק " + one[1] + ".";
        if (offset != 1) r.act(Action.SAY, "של מחר", "מה הרמב\"ם היומי מחר");
        r.act(Action.COPY, "העתק", r.text, "copy");
        return r;
    }

    Reply tehillim(String t) {
        Matcher m = Pattern.compile("(תהילים|תהלים) (פרק |מזמור )?(\\S+)$").matcher(t);
        if (m.find()) {
            String tok = m.group(3);
            boolean explicitCh = m.group(2) != null || tok.matches("\\d+") || tok.length() <= 3 || tok.contains("\"");
            int ch = explicitCh ? Tehillim.parseChapter(tok) : 0;
            if (ch > 0) {
                Reply r = b.know.lookupIn("תהלים " + Tehillim.plain(ch), null);
                if (r != null) return r;
                return Reply.fail("לא מצאתי את תהילים פרק " + Tehillim.name(ch) + " בספרים שבמכשיר. "
                        + "צריך קובץ ZIM שמכיל את התנ\"ך (למשל ויקיטקסט).").act(Action.OUR_SETTINGS, "הוספת ספרים", "zim", "book");
            }
        }
        Calendar now = env.now();
        int dow = now.get(Calendar.DAY_OF_WEEK) - 1;
        boolean week = t.matches(".*(שבוע|שבועי).*");
        Reply r;
        int first;
        if (week) {
            r = new Reply("תהילים ל" + Txt.dayName(now), "book", "לפי ימי השבוע:\n" + Tehillim.byWeek(dow));
            first = Tehillim.firstOfWeekDay(dow);
            r.act(Action.SAY, "לפי ימי החודש", "תהילים לפי ימי החודש");
        } else {
            HebDate h = HebDate.of(now);
            int days = HebDate.daysInMonth(h.year, h.month);
            r = new Reply("תהילים ליום " + HebDate.gematria(h.day) + " בחודש", "book", Tehillim.byMonth(h.day, days));
            first = Tehillim.firstOfMonthDay(h.day);
            r.act(Action.SAY, "לפי ימי השבוע", "תהילים לפי ימי השבוע");
        }
        if (!env.books().isEmpty()) {
            r.actions.add(0, new Action(Action.SAY, "פתח פרק " + Tehillim.name(first), "תהילים פרק " + Tehillim.plain(first)).icon("book"));
        }
        return r;
    }

    // ---------- המרת תאריכים ----------

    Reply dates(String t) {
        Matcher m;
        Calendar now = env.now();
        long today = HebDate.rdOf(now);
        int gy = now.get(Calendar.YEAR);
        // לועזי -> עברי: "מה התאריך העברי של 5 במרץ", "...של 12.3.2027"
        if (t.matches(".*(תאריך העברי|תאריך עברי|בלוח העברי|העברי של|עברי של).*")) {
            int[] g = DateTalk.gregorian(t);
            if (g != null) {
                long rd = DateTalk.gregRd(g, today, gy);
                if (rd < 0) return Reply.fail("אין תאריך כזה.");
                return hebrewOf(rd, today);
            }
            if (t.matches(".*(^|\\s)מחר(\\s|$).*")) return hebrewOf(today + 1, today);
            if (t.matches(".*(^|\\s)אתמול(\\s|$).*")) return hebrewOf(today - 1, today);
            return null;
        }
        // עברי -> לועזי: "מתי כ"ג אדר השנה", "מתי י' שבט הבא" (חג מוכר - נענה בתשובת החגים)
        if ((m = Pattern.compile("^(מתי|באיזה תאריך|באיזה יום|איזה יום|מה התאריך הלועזי של|מה התאריך של|התאריך הלועזי של|איזה תאריך לועזי)( לועזי)?( זה| חל| יחול| יוצא| יהיה| היה| יוצאים)?\\s+(.+)$").matcher(t)).find()
                && Holidays.find(t) == null) {
            DateTalk.Heb h = DateTalk.hebrew(m.group(4));
            if (h != null) return gregorianOf(h, t, today);
        }
        // "כמה ימים עד 5 במרץ" / "כמה ימים לכ"ג אדר"
        if ((m = Pattern.compile("^(עוד )?(כמה ימים|כמה זמן)( נשארו| נשאר| יש| נותרו)?( עד| ל-| ל)\\s*(.+)$").matcher(t)).find()
                && Holidays.find(t) == null) {
            String what = m.group(5);
            int[] g = DateTalk.gregorian(what);
            if (g != null) {
                long rd = DateTalk.gregRd(g, today, gy);
                if (rd < 0) return Reply.fail("אין תאריך כזה.");
                Calendar c = HebDate.toCalendar(rd);
                Reply r = new Reply(Txt.dayName(c) + ", " + Txt.gregText(c), "calendar", HebDate.of(c).toString());
                r.hero = Txt.relDays(rd - today);
                r.speech = "עד " + Txt.gregText(c) + ": " + Txt.relDays(rd - today);
                return r;
            }
            DateTalk.Heb h = DateTalk.hebrew(what);
            if (h != null) return gregorianOf(h, t, today);
        }
        return null;
    }

    Reply hebrewOf(long rd, long today) {
        Calendar c = HebDate.toCalendar(rd);
        HebDate h = HebDate.of(c), next = HebDate.of(HebDate.toCalendar(rd + 1));
        Reply r = new Reply("תאריך עברי", "calendar", Txt.dayName(c) + ", " + Txt.gregText(c)
                + (rd != today ? " (" + Txt.relDays(rd - today) + ")" : "")
                + "\nביום עצמו. מהשקיעה בערב - כבר " + HebDate.gematria(next.day) + " ב" + next.monthName());
        r.hero = h.toString();
        r.speech = Txt.gregText(c) + " הוא " + h;
        return r;
    }

    /** תאריך עברי -> לועזי. "השנה" = בשנה העברית הנוכחית; "הבא" = המופע שאחרי היום; "בשנה הבאה" = בשנה העברית הבאה. */
    Reply gregorianOf(DateTalk.Heb h, String t, long today) {
        int mode = t.matches(".*(שנה הבאה|לשנה הבאה).*") ? DateTalk.NEXT_YEAR
                : t.matches(".*(^|\\s)(הבא|הבאה)(\\s|$).*") ? DateTalk.STRICT_NEXT
                : t.matches(".*(^|\\s)השנה(\\s|$).*") ? DateTalk.THIS_YEAR : DateTalk.UPCOMING;
        List<long[]> l = DateTalk.hebRds(h, today, mode);
        if (l.isEmpty()) return Reply.fail("בשנה הזו אין " + HebDate.gematria(h.day) + " בחודש הזה (החודש קצר יותר).");
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        for (long[] x : l) {
            Calendar c = HebDate.toCalendar(x[0]);
            String hd = HebDate.gematria(h.day) + " ב" + HebDate.monthName((int) x[1], (int) x[2]) + " " + HebDate.gematria((int) (x[1] % 1000));
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(hd).append(":\n").append(Txt.dayName(c)).append(", ").append(Txt.gregText(c)).append(" (").append(Txt.relDays(x[0] - today)).append(")");
            sp.append(hd).append(" יחול ב").append(Txt.dayName(c)).append(", ").append(Txt.gregText(c)).append(". ");
        }
        if (l.size() > 1) {
            sb.append("\n\nהשנה מעוברת: יש אדר א' ואדר ב', ולכן מוצגים שניהם. "
                    + "אפשר לשאול על \"אדר א'\" או \"אדר ב'\". ביארצייט ובר מצווה - כדאי לברר עם רב באיזה מהם.");
        }
        Reply r = new Reply("תאריך לועזי", "calendar", sb.toString());
        r.speech = sp.toString();
        return r;
    }

    // ---------- מניינים (דרך האפליקציה "מניינים קרובים") ----------

    /** עיר מהרשימה שנאמרה אחרי ב' ("מניין בחיפה", "מנחה בבני ברק") - או null. */
    private static String namedCity(String t) {
        String[] w = t.split(" ");
        for (int i = 0; i < w.length; i++) {
            if (w[i].length() < 3 || w[i].charAt(0) != 'ב') continue;
            String one = w[i].substring(1);
            for (int n = Math.min(3, w.length - i); n >= 1; n--) {
                StringBuilder sb = new StringBuilder(one);
                for (int k = 1; k < n; k++) sb.append(' ').append(w[i + k]);
                if (Places.coords(sb.toString()) != null) return sb.toString();
            }
        }
        return null;
    }

    Reply minyan(String t) {
        boolean word = t.matches(".*(?<![א-ת])(ה|ב|ל|מ)?(מניין|מנין|מניינים|מנינים|מנייני)(?![א-ת]).*");
        boolean prayerQ = t.matches("^(מתי|איפה|יש|מה|באיזה שעה|באיזו שעה).*(?<![א-ת])(ה)?(שחרית|מנחה|ערבית|מעריב)(?![א-ת]).*")
                && !t.matches(".*(מנחה גדולה|מנחה קטנה|פלג|זמן|זמני).*");
        if (!word && !prayerQ) return null;
        if (t.matches("^(תזכיר|הזכר|תזכירי|תרשום|רשום|תרשמי|רשמי|כתוב|תכתוב|פתק|שלח|תשלח|מה זה|מה פירוש|מי ).*")) return null;
        List<Env.Place> places = env.minyanPlaces();
        if (places == null) {
            return Reply.fail(env.minyanApp()
                    ? "הגרסה של \"מניינים קרובים\" במכשיר ישנה מדי לחיבור עם העוזר. צריך לעדכן אותה."
                    : "כדי לדעת מה המניין הקרוב צריך להתקין את האפליקציה \"מניינים קרובים\" ולהגדיר בה אזור.");
        }
        Env.Place chosen = null;
        for (Env.Place p : places) {
            String l = Txt.normalize(p.label == null ? "" : p.label);
            if (l.isEmpty()) continue;
            if (t.matches(".*(?<![א-ת])(ו)?(ה|ב|ל|מ|מה|בה|לה)?" + Pattern.quote(l) + "(?![א-ת]).*")) {
                if (chosen == null || l.length() > Txt.normalize(chosen.label).length()) chosen = p;
            }
        }
        // "מניין בחיפה" כשחיפה היא לא אחד מהאזורים שהוגדרו באפליקציה: לא עונים על האזור הפעיל כאילו זו חיפה
        String other = chosen == null ? namedCity(t) : null;
        if (other != null) {
            Reply no = Reply.fail("\"מניינים קרובים\" מראה רק את האזורים שהוגדרו בה, ו" + other
                    + " לא אחד מהם. אפשר להוסיף את האזור באפליקציה ואז לשאול שוב.").icon("home");
            no.act(Action.MINYAN, "פתח את מניינים קרובים", "", "open");
            for (Env.Place p : places) if (p.label != null && !p.label.isEmpty()) no.act(Action.SAY, p.label, "מה המניין הקרוב " + p.label);
            return no;
        }
        String prayer = null;
        if (t.contains("שחרית")) prayer = "shacharit";
        else if (t.contains("מנחה")) prayer = "mincha";
        else if (t.matches(".*(ערבית|מעריב).*")) prayer = "arvit";
        List<Env.Minyan> rows = env.nextMinyans(chosen == null ? -1 : chosen.slot, prayer, 3);
        if (rows == null) return Reply.fail("לא הצלחתי לקבל נתונים מ\"מניינים קרובים\".");
        String where = chosen != null ? chosen.label : "";
        if (rows.isEmpty()) {
            return Reply.fail("לא מצאתי מניינים" + (where.isEmpty() ? "" : " ב" + where)
                    + ". כדאי לבדוק את האזור והרדיוס ב\"מניינים קרובים\".").act(Action.MINYAN, "פתח את מניינים קרובים", "");
        }
        Env.Minyan first = rows.get(0);
        if (where.isEmpty() && first.profile != null) where = first.profile;
        int nowMin = minutesNow(env.now());
        StringBuilder sb = new StringBuilder();
        for (Env.Minyan r : rows) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(r.prayer).append(' ').append(r.time);
            if ("tomorrow".equals(r.day)) sb.append(" (מחר)");
            sb.append(" · ").append(r.shul);
            if (r.nusach != null && !r.nusach.isEmpty()) sb.append(" (").append(r.nusach).append(')');
            if ("today".equals(r.day)) sb.append(" · ").append(Txt.inMinutes(r.minutes - nowMin));
        }
        Reply rep = new Reply((prayer != null ? "המניין הקרוב ל" + first.prayer : "המניין הקרוב") + (where.isEmpty() ? "" : " - " + where),
                "home", sb.toString());
        rep.speech = "המניין הקרוב" + (where.isEmpty() ? "" : " ב" + where) + ": " + first.prayer
                + ("tomorrow".equals(first.day) ? " מחר" : "") + " בשעה " + first.time + ", ב" + first.shul
                + ("today".equals(first.day) ? ", " + Txt.inMinutes(first.minutes - nowMin) : "") + ".";
        rep.act(Action.MINYAN, "פתח במניינים קרובים", chosen != null ? String.valueOf(chosen.slot) : "", "open");
        for (Env.Place p : places) {
            if (chosen != null ? p.slot == chosen.slot : p.active) continue;
            if (p.label != null && !p.label.isEmpty()) rep.act(Action.SAY, p.label, "מה המניין הקרוב " + p.label);
        }
        return rep;
    }

    // ---------- סיכום יומי ----------

    Reply daily(boolean greet) {
        Calendar now = env.now();
        long today = HebDate.rdOf(now);
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        String day = Txt.dayName(now);
        HebDate heb = HebDate.of(now);
        sb.append(day).append(", ").append(Txt.gregText(now)).append("\n").append(heb);
        sp.append("היום ").append(day).append(", ").append(heb).append(". ");
        int dow = now.get(Calendar.DAY_OF_WEEK);
        if (dow == Calendar.THURSDAY || dow == Calendar.FRIDAY || dow == Calendar.SATURDAY) {
            String name = Parasha.of(Parasha.nextShabbat(now));
            if (name != null) {
                String what = Parasha.isPortion(name) ? "פרשת " + name : name;
                sb.append("\nשבת: ").append(what);
                sp.append("השבת: ").append(what).append(". ");
            }
        }
        List<String> soon = new ArrayList<>();
        for (Holidays.Holiday h : Holidays.ALL) {
            long left = Holidays.next(h, today) - today;
            if (left <= 0) soon.add("היום " + h.name);
            else if (left <= 7) soon.add(h.name + " " + (left == 1 ? "מחר" : "בעוד " + left + " ימים"));
        }
        long[] rc = Holidays.nextRoshChodesh(today);
        if (rc != null) {
            long left = rc[0] - today;
            String month = HebDate.monthName((int) rc[2], (int) rc[3]);
            if (left <= 0) soon.add("היום ראש חודש " + month);
            else if (left <= 7) soon.add("ראש חודש " + month + " " + (left == 1 ? "מחר" : "בעוד " + left + " ימים"));
        }
        int omer = Holidays.omer(today);
        if (omer > 0) soon.add("היום " + omer + " לעומר");
        for (String s : soon) {
            sb.append("\n").append(s);
            sp.append(s).append(". ");
        }
        int[] daf = DafYomi.of(today);
        if (daf != null) sb.append("\nהדף היומי: ").append(DafYomi.text(daf));
        String[][] ramb = RambamYomi.three(now);
        if (ramb != null) sb.append("\nרמב״ם (3 פרקים): ").append(RambamYomi.joinThree(ramb));
        Zmanim.City city = city();
        int[] z = Zmanim.of(now, city);
        if (z != null) {
            sb.append("\n\nזמני היום (").append(city.name).append("):\nהנץ ").append(Zmanim.hm(z[Zmanim.NETZ]))
                    .append(" · סוף זמן ק\"ש (גר\"א) ").append(Zmanim.hm(z[Zmanim.SHMA]))
                    .append(" · שקיעה ").append(Zmanim.hm(z[Zmanim.SHKIA]));
            sp.append("סוף זמן קריאת שמע ").append(Zmanim.hm(z[Zmanim.SHMA])).append(", שקיעה ").append(Zmanim.hm(z[Zmanim.SHKIA])).append(". ");
            if (dow == Calendar.FRIDAY) {
                String candle = Zmanim.hm(z[Zmanim.SHKIA] - Zmanim.candleMinutes(city, candles()));
                sb.append("\nהדלקת נרות: ").append(candle);
                sp.append("הדלקת נרות ").append(candle).append(". ");
            }
        }
        long from = dayStart(0), to = dayStart(1);
        List<String> items = new ArrayList<>();
        if (env.granted(Env.CALENDAR)) {
            List<Env.CalEvent> ev = env.events(from, to);
            if (ev != null) for (Env.CalEvent e : ev) items.add(eventTime(e, now) + " - " + e.title);
        }
        for (Reminders.Item i : Reminders.all(env)) {
            if (i.at >= from && i.at < to) items.add("תזכורת " + Txt.hm(i.at, now) + " - " + i.text);
        }
        if (!items.isEmpty()) {
            sb.append("\n\nהיום ביומן:");
            for (String s : items) sb.append("\n• ").append(s);
            sp.append("ביומן היום: ").append(Txt.join(items, ". ")).append(". ");
        } else {
            sb.append("\n\nאין אירועים ביומן להיום.");
        }
        int[] bat = env.battery();
        if (bat != null) {
            sb.append("\nסוללה: ").append(bat[0]).append("%").append(bat[1] == 1 ? " (בטעינה)" : "");
            if (bat[0] <= 30 && bat[1] != 1) sp.append("הסוללה ב-").append(bat[0]).append(" אחוז. ");
        }
        int hour = now.get(Calendar.HOUR_OF_DAY);
        boolean morning = hour >= 4 && hour < 12;
        String hello = greet && morning ? "בוקר טוב" : "סיכום יומי";
        Reply r = new Reply(hello, morning ? "sun" : "calendar", sb.toString());
        r.speech = (greet && morning ? "בוקר טוב. " : "") + sp;
        r.act(Action.SAY, "זמני היום", "זמני היום");
        return r;
    }
}
