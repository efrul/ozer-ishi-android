package il.ozer.assistant.core;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** כללי אוטומציה בקול: "כשהטלפון מתחיל להיטען, אחרי חצי שעה תזכיר לי לנתק", "הכללים שלי", "מחק את הכלל 2". */
final class RuleSkills {
    private final Brain b;
    private final Env env;

    RuleSkills(Brain b) {
        this.b = b;
        this.env = b.env;
    }

    static final String SUPPORTED = "כשהטלפון מתחיל להיטען / מתנתק מהמטען, כש<איש קשר> מתקשר, כשמגיעה התראה מ<אפליקציה או אדם>"
            + " - ואפשר להוסיף המתנה: \"חצי שעה אחרי ש...\" או \"כש... אחרי 10 דקות ...\"";

    private static final Pattern LIST = Pattern.compile("^(הכללים שלי|האוטומציות שלי|אילו כללים יש( לי)?|איזה כללים יש( לי)?|רשימת (ה)?כללים|רשימת (ה)?אוטומציות|הצג (את )?(ה)?כללים)$");
    private static final Pattern REMOVE = Pattern.compile("^(מחק|תמחק|בטל|תבטל|הסר|תסיר) (את )?(ה)?(כלל|אוטומציה) (מספר )?(.+)$");

    /** בקשה שלא נדחית: תזכורות ושעון מעורר (יש להם זמן משלהם), שאלות, ותחבורה ("מתי האוטובוס בעוד שעה"). */
    private static final Pattern NOT_LATER = Pattern.compile(
            "^(תזכיר|הזכר|תזכורת|תזכירי|הזכירי|תעשה לי תזכורת|קבע תזכורת|תעיר|תעירי|הער|העירי|שעון|השכמה|מה|מי|איך|כמה|מתי|איפה|למה|האם|יש|אין|"
                    + "איזה|איזו|אילו|תגיד לי|תגידי לי)( |$)|(?<![א-ת])(אוטובוס|אוטובוסים|קו|רכבת|נסיעה|מסלול|תחנה|תחנת|מזג|תזכורת)(?![א-ת])"
                    + "|^(תז|הז)|(?<![א-ת])(ש|ל)?(תעיר|תעירי|להעיר|להשכים|השכמה|לקום|תקים)(?![א-ת])"
                    + "|^(ה)?(טיימר|שעון עצר|התראה|אזעקה)$|^(תפעיל|הפעל|תעשה|תשים|שים|תכוון|כוון)( לי)? (ה)?(טיימר|שעון עצר|התראה|אזעקה)$");
    /** "<בקשה> בעוד X" באמצע או בסוף: לא בהודעה או בפתק, שם "בעוד" הוא חלק מהתוכן ("שלח לאמא שאגיע בעוד שעה"). */
    private static final Pattern CONTENT = Pattern.compile("(?<![א-ת])(שלח|תשלח|שלחי|תשלחי|הודעה|הודעת|כתוב|תכתוב|רשום|תרשום|פתק|תגיד|תאמר|תודיע|ענה|תענה)(?![א-ת])");

    /** "<בקשה> בעוד X" (לא בהתחלה): רק כשהבקשה מתחילה בפועל או ב"טיימר" - לא "אני צריך ש... בעוד שעה". */
    private static final Pattern STARTS_ACT = Pattern.compile("^(ת[א-ת]{2,}|הדלק|כבה|הפעל|פתח|התקשר|חייג|נגן|השתק|הגבר|הנמך|עצור|נווט|טיימר|מצב)( |$)");

    /** "בעוד רבע שעה מצב שקט", "טיימר בעוד 10 דקות לחמש דקות": הבקשה תרוץ פעם אחת, אחרי הזמן. null = לא בקשה כזו. */
    Reply later(String t) {
        String[] w = t.split(" ");
        for (int i = 0; i < w.length - 1; i++) {
            if (!w[i].equals("בעוד")) continue;
            int[] used = new int[1];
            int min = HebNum.duration(w, i + 1, used);
            if (min <= 0) return null;
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < w.length; j++) {
                if (j >= i && j <= i + used[0]) continue;
                if (sb.length() > 0) sb.append(' ');
                sb.append(w[j]);
            }
            String req = sb.toString().trim();
            if (req.isEmpty() || NOT_LATER.matcher(req).find()) return null;
            if (i > 0 && (CONTENT.matcher(req).find() || !STARTS_ACT.matcher(req).find())) return null;
            if (min > Rules.MAX_DELAY) return Reply.fail("אפשר לדחות פעולה עד יממה.").icon("commands");
            Rules.Rule r = Rules.once(env, req, min);
            if (r == null) return Reply.fail("יש כבר " + Rules.MAX_RULES + " כללים. אפשר למחוק: \"הכללים שלי\".");
            Reply out = new Reply("בעוד " + Txt.minutesText(min), "commands", "בשעה " + r.arg + ": \"" + req + "\"");
            out.hero = r.arg;
            out.speech = "בסדר. בעוד " + Txt.minutesText(min) + ", " + req + ".";
            out.act(Action.SAY, "ביטול", "מחק את הכלל " + r.id, "close");
            return out;
        }
        return null;
    }

    Reply handle(String t) {
        if (LIST.matcher(t).matches()) return list();
        if (t.contains("בעוד ")) {
            Reply l = later(t);
            if (l != null) return l;
        }
        Matcher m = REMOVE.matcher(t);
        if (m.find()) return remove(m.group(6).trim());
        Rules.Rule r = Rules.parse(t);
        if (r == null) return null;
        if (r.trigger == null) {
            // אולי שגיאת הקלדה בטריגר ("להיתען"): גרסאות מתוקנות; כרטיס האישור מראה מה הובן
            Rules.Rule fixed = b.noRescue || b.rescueDepth > 0 ? null : fixTrigger(t);
            if (fixed == null) return Reply.fail("עוד לא יודע להגיב ל\"" + r.arg + "\". אפשר: " + SUPPORTED + ".").icon("commands");
            r = fixed;
        }
        if (Rules.CALL.equals(r.trigger) && !r.arg.isEmpty()) {
            Reply[] err = new Reply[1];
            List<People.Person> p = b.comm.people(r.arg, t, err);
            if (p.isEmpty()) return err[0];
        }
        if (Rules.NOTIF.equals(r.trigger) && People.nickname(env, r.arg) == null) {
            // "מוואטסאפ" = כל התראה של האפליקציה; אחרת - שם של שולח שמופיע בהתראה
            Env.App a = b.device.findApp(r.arg);
            if (a != null && a.pkg != null) r.pkg = a.pkg;
        }
        b.pendingRule = r;
        Reply q = Brain.confirmCard("לשמור את הכלל? " + r.describe(), "כן, לשמור");
        q.speech = "לשמור את הכלל? " + r.describe().replace("\"", "");
        return q;
    }

    private Rules.Rule fixTrigger(String t) {
        for (Fix.Candidate c : Fix.candidates(t, b.knownNames(), b.tools.words(), 12)) {
            Rules.Rule r = Rules.parse(c.text);
            if (r != null && r.trigger != null) return r;
        }
        return null;
    }

    Reply confirm(Rules.Rule r) {
        Rules.Rule saved = Rules.add(env, r);
        if (saved == null) return Reply.fail("יש כבר " + Rules.MAX_RULES + " כללים. אפשר למחוק: \"הכללים שלי\".");
        StringBuilder sb = new StringBuilder(saved.describe());
        Reply out = new Reply("כלל " + saved.id + " נשמר", "commands", "");
        // מה צריך כדי שהכלל באמת יפעל
        if (Rules.NOTIF.equals(saved.trigger) && !env.notifAccess()) {
            sb.append("\n\nכדי לראות התראות, העוזר צריך גישה להתראות.");
            out.act(Action.SETTINGS, "גישה להתראות", "notif_access", "settings");
        } else if (Rules.CALL.equals(saved.trigger) && (!env.granted(Env.PHONE) || !env.granted(Env.CALLLOG))) {
            sb.append("\n\nכדי לדעת מי מתקשר, העוזר צריך הרשאת טלפון ויומן שיחות.");
            out.act(Action.PERMIT, "לאשר", Env.PHONE + "," + Env.CALLLOG + "|", "lock");
        } else if (!env.notifAccess()) {
            sb.append("\n\nהכלל פועל כשהעוזר רץ ברקע: עם גישה להתראות או \"מוכן ברקע\" בהגדרות.");
        }
        sb.append("\nכשהכלל פועל מופיעה התראה; פעולה שצריכה מסך נפתחת בלחיצה עליה.");
        out.text = sb.toString();
        out.speech = "שמרתי את הכלל.";
        out.act(Action.SAY, "הכללים שלי", "הכללים שלי", "list");
        return out;
    }

    private Reply list() {
        List<Rules.Rule> all = Rules.load(env);
        if (all.isEmpty()) {
            return new Reply("הכללים שלי", "commands", "עוד אין כללים. למשל: \"כשהטלפון מתחיל להיטען, אחרי חצי שעה תזכיר לי לנתק\".\n"
                    + "אפשר: " + SUPPORTED + ".");
        }
        StringBuilder sb = new StringBuilder();
        for (Rules.Rule r : all) sb.append(r.id).append(". ").append(r.describe()).append('\n');
        Reply out = new Reply("הכללים שלי (" + all.size() + ")", "commands", sb.toString().trim());
        out.speech = all.size() == 1 ? "יש כלל אחד: " + all.get(0).describe().replace("\"", "") : "יש " + all.size() + " כללים.";
        out.act(Action.SAY, "מחק את כלל " + all.get(0).id, "מחק את הכלל " + all.get(0).id, "delete");
        return out;
    }

    private Reply remove(String which) {
        int id = -1;
        if (which.matches("\\d+")) id = Integer.parseInt(which);
        else {
            HebNum.Num n = HebNum.parse(which.split(" "), 0);
            if (n != null) id = n.value;
        }
        for (Rules.Rule r : Rules.load(env)) {
            if (r.id != id) continue;
            b.pendingRemoveRule = r.id;
            return Brain.confirmCard("למחוק את כלל " + r.id + "? " + r.describe(), "כן, למחוק");
        }
        return Reply.fail("אין כלל מספר " + which + ". אפשר לומר \"הכללים שלי\".").icon("commands");
    }

    Reply confirmRemove(int id) {
        return Rules.remove(env, id) ? new Reply("הכלל נמחק.").icon("commands") : Reply.fail("הכלל כבר לא קיים.");
    }
}
