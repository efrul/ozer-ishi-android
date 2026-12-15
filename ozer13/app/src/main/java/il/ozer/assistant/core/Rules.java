package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * כללי אוטומציה: "כש-Y (אחרי X דקות) תעשה Z". הטריגר = אירוע בטלפון (טעינה התחילה/נגמרה, שיחה נכנסת מאיש קשר,
 * התראה מאפליקציה או מאדם); הפעולה = בקשה רגילה לעוזר, שרצה ברקע במוח נפרד (sys/RuleRunner). המתנה נקבעת כשעון
 * (env.schedule, מזהים מ-{@link #ALARM_BASE}) ונשמרת, כדי שתשרוד הפעלה מחדש. הפענוח מהדיבור - {@link #parse}.
 */
public final class Rules {
    private Rules() {
    }

    public static final String CHARGE_ON = "charge_on", CHARGE_OFF = "charge_off", CALL = "call", NOTIF = "notif";
    /** פעולה חד-פעמית בעוד זמן ("בעוד רבע שעה מצב שקט"): arg = השעה (HH:MM), delay = הדקות; נמחקת אחרי שרצה. */
    public static final String ONCE = "once";
    /** מזהי השעונים של כללים: ALARM_BASE + מספר הכלל (התזכורות - מספרים קטנים). */
    public static final int ALARM_BASE = 2000000;
    public static final int MAX_RULES = 50, MAX_DELAY = 24 * 60;

    public static final class Rule {
        public int id;
        public String trigger;
        /** שם איש קשר (call), אפליקציה/שולח (notif), או ריק. */
        public String arg = "";
        /** דקות המתנה אחרי האירוע. */
        public int delay;
        /** הבקשה לעוזר. */
        public String action;
        /** notif: החבילה של האפליקציה, כשהשם הוא של אפליקציה ("וואטסאפ" -> com.whatsapp); אחרת ריק. */
        public String pkg = "";

        /** "כשמתחילה טעינה, אחרי 30 דקות: תזכיר לי לנתק". */
        public String describe() {
            if (ONCE.equals(trigger)) return "פעם אחת, בשעה " + arg + ": \"" + action + "\"";
            return "כש" + when() + (delay > 0 ? ", אחרי " + Txt.minutesText(delay) : "") + ": \"" + action + "\"";
        }

        public String when() {
            switch (trigger) {
                case CHARGE_ON: return "הטלפון מתחיל להיטען";
                case CHARGE_OFF: return "הטלפון מתנתק מהמטען";
                case CALL: return (arg.isEmpty() ? "מישהו" : arg) + " מתקשר";
                case NOTIF: return "מגיעה התראה מ" + arg;
                case ONCE: return "השעה " + arg;
                default: return trigger;
            }
        }
    }

    // ---------- שמירה ----------

    /** בהגדרות (rules): id\tטריגר\tארגומנט\tהמתנה\tפעולה\tחבילה. ממתינים (rules_due): id\tזמן. */
    public static synchronized List<Rule> load(Env env) {
        List<Rule> out = new ArrayList<>();
        for (String line : env.pref("rules", "").split("\n")) {
            String[] p = line.split("\t", -1);
            if (p.length < 5) continue;
            try {
                Rule r = new Rule();
                r.id = Integer.parseInt(p[0]);
                r.trigger = p[1];
                r.arg = p[2];
                r.delay = Integer.parseInt(p[3]);
                r.action = p[4];
                if (p.length > 5) r.pkg = p[5];
                out.add(r);
            } catch (NumberFormatException ignored) {
                // שורה פגומה - מדלגים
            }
        }
        return out;
    }

    static synchronized void save(Env env, List<Rule> rules) {
        StringBuilder sb = new StringBuilder();
        for (Rule r : rules) {
            sb.append(r.id).append('\t').append(r.trigger).append('\t').append(clean(r.arg)).append('\t')
                    .append(r.delay).append('\t').append(clean(r.action)).append('\t').append(clean(r.pkg)).append('\n');
        }
        env.setPref("rules", sb.toString());
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ');
    }

    /** הוספה; null = יש כבר יותר מדי כללים. */
    public static synchronized Rule add(Env env, Rule r) {
        List<Rule> all = load(env);
        if (all.size() >= MAX_RULES) return null;
        int id = 1;
        for (Rule x : all) id = Math.max(id, x.id + 1);
        r.id = id;
        all.add(r);
        save(env, all);
        return r;
    }

    public static synchronized boolean remove(Env env, int id) {
        List<Rule> all = load(env);
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id != id) continue;
            all.remove(i);
            save(env, all);
            setDue(env, id, 0);
            env.unschedule(ALARM_BASE + id);
            return true;
        }
        return false;
    }

    // ---------- אירועים ----------

    /**
     * אירוע בטלפון: data = מספר הטלפון (call) או "חבילה\nשם האפליקציה\nכותרת\nטקסט" (notif). מחזיר את הכללים שצריך להפעיל עכשיו;
     * לכללים עם המתנה נקבע שעון (אירוע חוזר לפני הזמן - מתחיל את ההמתנה מחדש).
     */
    public static synchronized List<Rule> event(Env env, String kind, String data) {
        List<Rule> now = new ArrayList<>();
        for (Rule r : load(env)) {
            if (!r.trigger.equals(kind) || !matches(env, r, data)) continue;
            if (r.delay <= 0) {
                now.add(r);
                continue;
            }
            long at = env.now().getTimeInMillis() + r.delay * 60000L;
            setDue(env, r.id, at);
            env.schedule(ALARM_BASE + r.id, at, r.action);
            env.log("כלל " + r.id + " יופעל בעוד " + r.delay + " דקות");
        }
        return now;
    }

    static boolean matches(Env env, Rule r, String data) {
        if (data == null) data = "";
        switch (r.trigger) {
            case CALL: {
                if (r.arg.isEmpty()) return true; // "כשמישהו מתקשר"
                String num = digits(data);
                if (num.length() < 7 || !env.granted(Env.CONTACTS)) return false;
                String name = People.nickname(env, r.arg);
                for (People.Person p : People.find(env.contacts(), name != null ? name : r.arg, 3)) {
                    for (String n : p.numbers) if (sameNumber(digits(n), num)) return true;
                }
                return false;
            }
            case NOTIF: {
                String[] d = data.split("\n", 2);
                if (!r.pkg.isEmpty()) return r.pkg.equals(d[0]);
                // שולח: הכותרת/הטקסט מכילים את השם (או את השם המלא של הכינוי - "אמא" -> "רחל כהן")
                String body = fold(d.length > 1 ? d[1] : "");
                if (r.arg.isEmpty()) return false;
                if (body.contains(fold(r.arg))) return true;
                String name = People.nickname(env, r.arg);
                return name != null && body.contains(fold(name));
            }
            default:
                return true;
        }
    }

    private static String fold(String s) {
        return HebText.fold(s.toLowerCase(Locale.ROOT));
    }

    private static String digits(String s) {
        return s.replaceAll("[^0-9]", "");
    }

    /** 050-1234567 = +972501234567: משווים את 9 הספרות האחרונות. */
    static boolean sameNumber(String a, String b) {
        int n = Math.min(9, Math.min(a.length(), b.length()));
        return n >= 7 && a.endsWith(b.substring(b.length() - n)) && b.endsWith(a.substring(a.length() - n));
    }

    public static boolean isAlarm(int id) {
        return id > ALARM_BASE && id <= ALARM_BASE + 100000;
    }

    /** השעון של כלל צלצל: הכלל להפעלה, או null (נמחק בינתיים). */
    public static synchronized Rule due(Env env, int alarmId) {
        int id = alarmId - ALARM_BASE;
        setDue(env, id, 0);
        List<Rule> all = load(env);
        for (int i = 0; i < all.size(); i++) {
            Rule r = all.get(i);
            if (r.id != id) continue;
            if (ONCE.equals(r.trigger)) {
                all.remove(i);
                save(env, all);
            }
            return r;
        }
        return null;
    }

    /** אחרי הפעלה מחדש: ממתינים שזמנם עוד לא עבר - שוב לשעון; מה שפוספס בשעה האחרונה - בעוד דקה. */
    public static synchronized void rescheduleAll(Env env) {
        long now = env.now().getTimeInMillis();
        for (String line : env.pref("rules_due", "").split("\n")) {
            String[] p = line.split("\t");
            if (p.length < 2) continue;
            try {
                int id = Integer.parseInt(p[0]);
                long at = Long.parseLong(p[1]);
                Rule r = null;
                for (Rule x : load(env)) if (x.id == id) r = x;
                if (r == null || at < now - 3600000L) {
                    setDue(env, id, 0);
                    if (r != null && ONCE.equals(r.trigger)) remove(env, id);
                    continue;
                }
                env.schedule(ALARM_BASE + id, Math.max(at, now + 60000L), r.action);
            } catch (NumberFormatException ignored) {
                // שורה פגומה
            }
        }
    }

    /** פעולה חד-פעמית בעוד [minutes] דקות: נשמרת ככלל עם שעון. null = יש כבר יותר מדי כללים. */
    public static synchronized Rule once(Env env, String action, int minutes) {
        long at = env.now().getTimeInMillis() + minutes * 60000L;
        java.util.Calendar c = (java.util.Calendar) env.now().clone();
        c.setTimeInMillis(at);
        Rule r = new Rule();
        r.trigger = ONCE;
        r.arg = String.format(java.util.Locale.ROOT, "%d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE));
        r.delay = minutes;
        r.action = action;
        if (add(env, r) == null) return null;
        setDue(env, r.id, at);
        env.schedule(ALARM_BASE + r.id, at, r.action);
        return r;
    }

    static synchronized void setDue(Env env, int id, long at) {
        StringBuilder sb = new StringBuilder();
        for (String line : env.pref("rules_due", "").split("\n")) {
            if (line.isEmpty() || line.startsWith(id + "\t")) continue;
            sb.append(line).append('\n');
        }
        if (at > 0) sb.append(id).append('\t').append(at).append('\n');
        env.setPref("rules_due", sb.toString());
    }

    private static final Pattern READ_IT = Pattern.compile(
            "^(תקריא|הקרא|תקרא|קרא|תגיד|תאמר|תכריז|הכרז)( לי)?( אותה| אותו| את ההודעה| את ההתראה| את התוכן| מה כתוב( בה| בו)?| מי מתקשר| מי זה)?$");

    /**
     * פעולה שמדברת על האירוע עצמו ("תקריא אותה", "תגיד מי מתקשר"): התשובה נבנית מהאירוע. null = פעולה רגילה, בקשה לעוזר.
     */
    public static Reply eventReply(Rule r, String data) {
        if (!READ_IT.matcher(r.action).matches()) return null;
        Reply out;
        if (NOTIF.equals(r.trigger)) {
            String[] d = (data == null ? "" : data).split("\n", 4);
            String app = d.length > 1 ? d[1] : "", title = d.length > 2 ? d[2] : "", text = d.length > 3 ? d[3] : "";
            String from = title.isEmpty() ? app : title;
            out = new Reply(from.isEmpty() ? "התראה" : "הודעה מ" + from, "sms", text.isEmpty() ? title : text);
            out.speech = (from.isEmpty() ? "" : "הודעה מ" + from + ". ") + text;
        } else if (CALL.equals(r.trigger)) {
            String who = r.arg.isEmpty() ? "שיחה נכנסת" : r.arg + " מתקשר";
            out = new Reply(who).icon("call");
            out.speech = who;
        } else {
            return null;
        }
        out.aloud = true;
        return out;
    }

    private static final Pattern REMIND_NOW = Pattern.compile("^(תזכיר|הזכר|תזכירי|הזכירי)( לי)? (ש|על |את )?(.+)$");
    private static final Pattern HAS_TIME = Pattern.compile(
            "(^| )(בעוד|מחר|מחרתיים|בשעה|היום|הערב|בערב|בבוקר|בצהריים|בלילה|ב-?\\d\\S*|ביום|בשבת)( |$)");

    /**
     * "תזכיר לי לנתק": בכלל, ההמתנה היא הזמן - התזכורת עכשיו, עם "לנתק". null = לא תזכורת, או תזכורת עם זמן משלה
     * ("תזכיר לי מחר בשמונה...", שעוברת למוח כרגיל).
     */
    public static String reminderText(Rule r) {
        Matcher m = REMIND_NOW.matcher(r.action);
        if (!m.find() || HAS_TIME.matcher(m.group(4)).find()) return null;
        return m.group(4).trim();
    }

    // ---------- פענוח מהדיבור ----------

    private static final String[] CHARGE_ON_P = {
            "(אני )?(מחבר|מחברת|מחברים|מכניס|מכניסה|שם|שמה|שמים)( את)? (ה)?(טלפון|מטען|מכשיר)( (ל|אל ה|ב|על ה)?(מטען|טעינה|חשמל))?",
            "(ה)?(טלפון|מכשיר) (מתחיל להיטען|מתחיל לטעון|מתחבר (ל|אל ה)?(מטען|חשמל|טעינה)|נכנס לטעינה|בטעינה|נטען)",
            "(ה)?טעינה מתחילה|מתחילה (ה)?טעינה|מתחילים לטעון"};
    private static final String[] CHARGE_OFF_P = {
            "(אני )?(מנתק|מנתקת|מנתקים|מוציא|מוציאה|מוציאים)( את)? (ה)?(טלפון|מטען|מכשיר)( (מה|מ)(מטען|טעינה|חשמל))?",
            "(ה)?(טלפון|מכשיר) (מתנתק|מפסיק להיטען|מפסיק לטעון|יוצא מטעינה)( (מה|מ)(מטען|חשמל|טעינה))?",
            "(ה)?טעינה (נגמרת|מסתיימת|מפסיקה)"};
    private static final Pattern CALL_P = Pattern.compile("^(.{2,30}?) (מתקשר|מתקשרת|מצלצל|מצלצלת)( אליי| אלי| לי)?$");
    private static final Pattern NOTIF_P = Pattern.compile(
            "^(מגיעה|מגיע|יש|תגיע|יגיע|נכנסת|נכנס|אני מקבל|אני מקבלת|מקבלים|קיבלתי)( לי)? (הודעה|התראה|הודעת וואטסאפ|מייל|הודעות|התראות)( חדשה| חדשות)? (מ-|מאת |מ)(.{2,30})$");
    /** פעולה מתחילה בפועל ציווי/עתיד ("תדליק", "שלח", "הקרא") - כך יודעים איפה נגמר שם אחרי "מ..." או לפני "מתקשר". */
    private static final Pattern VERB = Pattern.compile("^(אז |ואז )?(ת\\S{2,}|ו?(הדלק|כבה|הפעל|שלח|הקרא|נגן|פתח|התקשר|חייג|רשום|כתוב|הגבר|הנמך|השתק|עצור|צלם|נווט|תזכיר|הזכר)( |$))");

    /** פענוח (טקסט אחרי Txt.normalize): null = זה לא כלל; Rule עם trigger==null = כלל עם טריגר שלא נתמך (arg = הטריגר שנאמר). */
    public static Rule parse(String t) {
        int delay = 0;
        String rest;
        Matcher m = Pattern.compile("^(.+?) אחרי ש(.+)$").matcher(t);
        String[] w = t.split(" ");
        int[] used = {0};
        int pre = HebNum.duration(w, 0, used);
        if (pre > 0 && m.find() && m.group(1).split(" ").length == used[0]) {
            delay = pre;
            rest = m.group(2);
        } else if (t.startsWith("כש") && t.length() > 4) {
            rest = t.substring(2);
        } else {
            return null;
        }
        // הטריגר הקצר ביותר שאחריו באה פעולה ("מגיעה הודעה מרחל" + "תשלח לה תודה" - לא "...מרחל תשלח לה" + "תודה");
        // לפני הפעולה אולי "אחרי X" / "תחכה X ו"
        for (int cut = 1; cut <= rest.length(); cut++) {
            if (cut < rest.length() && rest.charAt(cut) != ' ') continue;
            String trig = rest.substring(0, cut).trim(), after = rest.substring(cut).trim();
            if (after.startsWith(",")) after = after.substring(1).trim();
            Rule r = trigger(trig);
            if (r == null) continue;
            String[] aw = after.split(" ");
            if (aw.length > 1 && (aw[0].equals("אחרי") || aw[0].equals("בעוד") || aw[0].equals("תחכה") || aw[0].equals("חכה"))) {
                int[] u = {0};
                int d = HebNum.duration(aw, 1, u);
                if (d > 0) {
                    delay = d;
                    after = String.join(" ", java.util.Arrays.copyOfRange(aw, 1 + u[0], aw.length));
                }
            }
            after = after.replaceFirst("^(ואז|אז|ו)\\s+", "").trim();
            if (after.startsWith("ו") && after.length() > 3 && VERB.matcher(after.substring(1)).find()) after = after.substring(1);
            if (after.isEmpty() || !VERB.matcher(after).find()) continue;
            r.delay = Math.min(delay, MAX_DELAY);
            r.action = after;
            return r;
        }
        // נשמע כמו כלל ("כש<משהו> תעשה...") עם טריגר שלא נתמך; אחרת זה לא כלל ("כשאני עצוב מה לעשות")
        String[] rw = rest.split(" ");
        for (int k = 1; k < rw.length; k++) {
            if (!VERB.matcher(String.join(" ", java.util.Arrays.copyOfRange(rw, k, rw.length))).find()) continue;
            Rule unknown = new Rule();
            unknown.arg = String.join(" ", java.util.Arrays.copyOfRange(rw, 0, k));
            return unknown;
        }
        return null;
    }

    private static Rule trigger(String s) {
        Rule r = new Rule();
        for (String p : CHARGE_ON_P) {
            if (s.matches(p)) {
                r.trigger = CHARGE_ON;
                return r;
            }
        }
        for (String p : CHARGE_OFF_P) {
            if (s.matches(p)) {
                r.trigger = CHARGE_OFF;
                return r;
            }
        }
        Matcher m = CALL_P.matcher(s);
        if (m.find()) {
            r.trigger = CALL;
            r.arg = m.group(1).trim();
            if (r.arg.matches("^(מישהו|מישהי|כל אחד|הטלפון|המכשיר|הנייד)$")) r.arg = ""; // כל שיחה נכנסת
            return r;
        }
        m = NOTIF_P.matcher(s);
        if (m.find()) {
            r.trigger = NOTIF;
            r.arg = m.group(6).trim();
            return r;
        }
        return null;
    }
}
