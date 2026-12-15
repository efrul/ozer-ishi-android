// מקור: "עוזר אישי" של יאיר דניאל (github.com/YairDaniel11/ozer-ishi-android, AssistantCommands.java), עם שינויים.
package il.ozer.assistant.core;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "פקודות שלי": הפעלה לפי שם שהמשתמש בחר (אפליקציה, קיצור דרך, מסך באפליקציה, מאקרו של מאקרו דרואיד, בקשה לעוזר),
 * ניהול בקול ("כשאני אומר X תפעיל Y", "הוסף שם לפקודה...", "הפקודות שלי", "מחק פקודה..."), ומצב מתן שם:
 * המשפט הבא הוא השם - כך הוא נשמר בדיוק כמו שההכתבה שומעת אותו.
 */
final class CommandSkills {
    private final Brain b;
    private final Env env;
    private final SecureRandom random = new SecureRandom();

    CommandSkills(Brain b) {
        this.b = b;
        env = b.env;
    }

    /** מצב מתן שם נגמר לבד - כדי שבקשה רגילה, הרבה אחר כך, לא תהפוך לשם. */
    static final long NAMING_MS = 5 * 60 * 1000L;

    // "מי/מה שאני אומר" - כך ההכתבה שומעת לפעמים "כשאני אומר"
    static final String SAY = "(כשאני אומר|כשאני אומרת|כשאני אגיד|כשאגיד|כשאומר|אם אני אומר|אם אני אומרת|אם אגיד|ברגע שאני אומר|ברגע שאני אומרת"
            + "|מי שאני אומר|מה שאני אומר|מי שאני אומרת|מה שאני אומרת)";
    static final String RUN_VERBS = "(תפעיל|הפעל|תפעילי|הפעילי|תפתח|פתח|תפתחי|פתחי|תעשה|עשה|תעשי|עשי|תבצע|בצע|תבצעי|בצעי|תריץ|הרץ|תריצי|הריצי)";
    static final Pattern WHEN_I_SAY = Pattern.compile("^" + SAY + "( לך)? (.+?) (אז )?" + RUN_VERBS + "( לי)?( את)? (.+)$");
    /** "כשאני אומר X <כל בקשה>": השם (1-4 מילים) ואחריו פועל - בעתיד ("תתקשר"), בציווי, או "אפתח" (כך נשמע "תפתח"). */
    static final Pattern SAY_ANY = Pattern.compile("^" + SAY + "( לך)? (.+)$");
    static final Pattern ANY_VERB = Pattern.compile("^(אז |ואז )?(ת[א-ת]{2,}|הפעל|פתח|התקשר|חייג|שלח|הדלק|כבה|הגבר|הנמך|השתק|נגן|קרא|הקרא|רשום|כתוב|"
            + "נווט|עבור|צלם|עצור|הזכר|אפתח|אפעיל|אתקשר|אדליק|אכבה|אשלח|אנגן|אריץ|אעשה|אבצע)( |$)");
    /** מילים שמתחילות ב-ת' ואינן פועל. */
    static final Pattern NOT_VERB = Pattern.compile("^(תפילה|תפילת|תפילות|תהילים|תורה|תמונה|תמונות|תחנה|תחנת|תודה|תשובה|תוכנית|תכנית|תוכנה|"
            + "תיקייה|תור|תאריך|תנאי|תנועה|תינוק|תוצאה|תוצאות|תקליט|תכנית|תפוז|תה)( |$)");
    /** "שם של איש קשר" - לא שם של פקודה, אלא כל שם שיש באנשי הקשר. */
    static final Pattern ANY_CONTACT = Pattern.compile("^(שם של |שם |את השם של )?(איש קשר|אנשי קשר|מישהו|מישהי|איש קשר כלשהו)$");
    static final Pattern CALL_VERB = Pattern.compile("^(אז )?(תתקשר|התקשר|תתקשרי|התקשרי|חייג|תחייג|תחייגי|תצלצל|צלצל)( |$)");
    static final String CALL_BY_NAME = "call_by_name";
    static final Pattern CALL_BY_NAME_OFF = Pattern.compile(
            "^(בטל|תבטל|כבה|תכבה|הפסק|תפסיק|עצור|תעצור)( את)? (ה)?(התקשרות|חיוג|שיחה|שיחות) (לפי |בשם |מ)(ה)?(שם|שמות|איש קשר|אנשי קשר)$");
    static final Pattern LIST_CMDS = Pattern.compile(
            "^(מה |הצג |תציג |תראה |הראה |תקריא |הקרא |אילו |איזה )?(לי )?(את )?(ה)?(פקודות|פקודות קוליות|פקודות מיוחדות)( שלי| שיש לי| שהגדרתי| יש לי| יש)?$");
    static final Pattern NEW_CMD = Pattern.compile(
            "^(הוסף|תוסיף|הוסיפי|תוסיפי|צור|תיצור|צרי|תצרי|הגדר|תגדיר|הגדירי|תגדירי)( לי)? (פקודה|פקודה חדשה|פקודה קולית)( חדשה| קולית)?$");
    static final Pattern ADD_NAME = Pattern.compile("^(תן|תני|הוסף|תוסיף|הוסיפי|תוסיפי|קבע|תקבע)( עוד)? (שם|שם נוסף|שם חדש) (לפקודה|לפקודת|ל)\\s*(.+)$");
    static final Pattern DEL_CMD = Pattern.compile("^(מחק|תמחק|מחקי|תמחקי|בטל|תבטל|הסר|תסיר)( את)? (ה)?פקודה (.+)$");
    static final Pattern DEL_NAME = Pattern.compile("^(מחק|תמחק|מחקי|תמחקי|הסר|תסיר)( את)? (ה)?שם (.+)$");
    static final Pattern MACRO_RUN = Pattern.compile("^(הפעל|תפעיל|הפעילי|תפעילי|הרץ|תריץ|הריצי|תריצי)( לי)?( את)? (ה)?מאקרו (.+)$");
    /** "מאקרו לילה" בלי פועל: רק עד שלוש מילים, ולא "המאקרו לא עובד" / "מאקרו לא...". */
    static final Pattern MACRO_BARE = Pattern.compile("^מאקרו (?!לא(?: |$))(\\S+(?: \\S+){0,2})$");

    private long now() {
        return env.now().getTimeInMillis();
    }

    List<Commands.Cmd> list() {
        return Commands.load(env);
    }

    /** הפקודות שאפשר להפעיל עכשיו: בלי אלה שכבר רצות (בקשה של פקודה שמזכירה את שמה - לכללים הרגילים). */
    List<Commands.Cmd> usable() {
        List<Commands.Cmd> all = list();
        if (b.runningCmds.isEmpty()) return all;
        List<Commands.Cmd> l = new ArrayList<>();
        for (Commands.Cmd c : all) if (!b.runningCmds.contains(c.id)) l.add(c);
        return l;
    }

    // ---------- מתן שם ----------

    Reply startNaming(Commands.Cmd c) {
        b.namingId = c.id;
        b.namingAt = now();
        Reply r = new Reply("שם לפקודה", "commands", "אמור את השם שיפעיל את " + c.what() + " (או הקלד אותו).\nשם קצר, של מילה או שתיים, עובד הכי טוב.");
        r.speech = "אמור את השם לפקודה.";
        r.ask = true;
        r.act(Action.SAY, "ביטול", "ביטול", "close");
        return r;
    }

    /** המשפט שנאמר במצב מתן שם. null = זו בקשה רגילה (המצב בוטל, ממשיכים בכללים הרגילים). */
    Reply namingStep(String t) {
        long id = b.namingId;
        b.namingId = 0;
        if (now() - b.namingAt > NAMING_MS) return null;
        if (t.matches("^(ביטול|בטל|תבטל|עזוב|תעזוב|לא משנה|לא|אל תשמור|בטל את זה)$")) return new Reply("בסדר, לא נשמר שם.").icon("commands");
        String name = Brain.unquote(t.replaceFirst("^(השם (הוא|יהיה|שלה|שלו)|תקרא לזה|קרא לזה|תקרא לה|תקרא לו|תקראי לה|תקראי לו|בשם)\\s+", ""));
        // "עזרה", "מה השעה", "עזרה דחופה", שאלה או משפט ארוך - בקשה רגילה, לא שם
        if (Commands.reserved(name) || Commands.key(name).split(" ").length > 4
                || name.matches("^(מה|מי|איך|כמה|מתי|איפה|למה|לאן|מאיפה|האם|תזכיר|הזכר|תתקשר|התקשר|חייג|תחייג|שלח|תשלח|רשום|תרשום)( .*)?$")) {
            return null;
        }
        List<Commands.Cmd> all = list();
        Commands.Cmd c = Commands.byId(all, id);
        if (c == null) return Reply.fail("הפקודה כבר לא קיימת.");
        String err = Commands.nameProblem(all, c, name);
        if (err != null) {
            b.namingId = id; // אפשר לנסות שם אחר
            b.namingAt = now();
            Reply r = Reply.fail(err + "\nאפשר לומר שם אחר, או \"ביטול\".");
            r.speech = err + " אמור שם אחר, או ביטול.";
            r.ask = true;
            r.act(Action.SAY, "ביטול", "ביטול", "close");
            return r;
        }
        Commands.addName(env, id, name);
        b.undoName = Commands.clean(name);
        b.undoNameAt = now();
        Reply r = new Reply("השם נשמר", "commands", "מעכשיו, כשתגיד \"" + name + "\" - " + c.action() + ".\n(טעות? \"ביטול\" מוחק את השם.)");
        r.speech = "השם נשמר. מעכשיו כשתגיד " + name + ", " + c.action() + ".";
        r.act(Action.SAY, "נסה עכשיו", name, "play");
        r.act(Action.SAY, "עוד שם", "הוסף שם לפקודה " + name, "add");
        r.act(Action.SAY, "ביטול", "ביטול", "close");
        return r;
    }

    /** המשפט שאחרי שמירת שם: "ביטול" מוחק את השם ששמרנו. null = כל משפט אחר (ואז אי אפשר כבר לבטל). */
    Reply undoStep(String t) {
        String n = b.undoName;
        b.undoName = null;
        if (n == null || now() - b.undoNameAt > NAMING_MS) return null;
        if (!t.matches("^(ביטול|בטל|תבטל|בטל את זה|תבטל את זה|בטל את השם|תבטל את השם|טעות|זו טעות|לא נכון)$")) return null;
        Commands.Cmd c = Commands.removeName(env, n);
        if (c == null) return null;
        Reply r = new Reply("השם \"" + n + "\" נמחק." + (c.names.isEmpty() ? "" : " נשארו: " + Txt.join(c.names, ", ") + ".")).icon("commands");
        r.speech = "השם " + n + " נמחק.";
        r.act(Action.SAY, "שם אחר", Commands.nameRequest(list(), c), "add");
        return r;
    }

    // ---------- זיהוי והפעלה ----------

    /** ניהול הפקודות בקול, או פקודה שנאמרה בשמה (או "הפעל מאקרו X"). null = לא קשור לפקודות. */
    Reply commands(String t) {
        Matcher m;
        if (LIST_CMDS.matcher(t).matches()) return listCommands();
        if (NEW_CMD.matcher(t).matches()) return newCommandHelp();
        if ((m = WHEN_I_SAY.matcher(t)).find()) {
            boolean justDo = m.group(5).matches("^(תעשה|עשה|תעשי|עשי|תבצע|בצע|תבצעי|בצעי)$");
            // בקשה לעוזר נשמרת כמו שנאמרה ("תפעיל לי טיימר..."), חוץ מ"תעשה/תבצע" שלפניה
            return createFromChat(m.group(3), m.group(8), justDo ? m.group(8) : t.substring(m.start(5)), justDo);
        }
        if ((m = SAY_ANY.matcher(t)).find()) {
            Reply r = anyRequest(m.group(3));
            if (r != null) return r;
        }
        if (CALL_BY_NAME_OFF.matcher(t).matches()) {
            env.setPref(CALL_BY_NAME, "");
            return new Reply("בסדר. מעכשיו שם של איש קשר לבד לא יתחיל שיחה.").icon("call");
        }
        if (t.matches("^" + SAY + " .*")) {
            return new Reply("פקודה חדשה", "commands", "כדי להגדיר פקודה אפשר לומר למשל:\n• \"כשאני אומר רדיו תפתח את אפליקציית הרדיו\"\n"
                    + "• \"כשאני אומר לילה טוב תפעיל מאקרו לילה\"\n• \"כשאני אומר שיעור תעשה מה הדף היומי\"");
        }
        if ((m = ADD_NAME.matcher(t)).find()) {
            Reply r = addNameRequest(m.group(4), m.group(5));
            if (r != null) return r;
        }
        if ((m = DEL_CMD.matcher(t)).find()) {
            Reply r = deleteCommand(m.group(4));
            if (r != null) return r;
        }
        if ((m = DEL_NAME.matcher(t)).find()) {
            Reply r = deleteName(m.group(4));
            if (r != null) return r;
        }
        List<Commands.Cmd> all = usable();
        if (!all.isEmpty()) {
            Commands.Match hit = Commands.find(all, t, false);
            if (hit != null) return run(hit.cmd, hit.rest);
        }
        // מאקרו לפי שמו במאקרו דרואיד, גם בלי פקודה שהוגדרה כאן
        if ((m = MACRO_RUN.matcher(t)).find()) return macro(m.group(5).trim(), "", null, false);
        if ((m = MACRO_BARE.matcher(t)).find() && env.macroApp()) return macro(m.group(1).trim(), "", null, false);
        return null;
    }

    /** אחרי כל הכללים ולפני ניחוש ערך מהמשפט כולו: שם של פקודה עם שגיאה של אות אחת (הכתבה לא מדויקת). */
    Reply fuzzyCommand(String t) {
        List<Commands.Cmd> all = usable();
        if (all.isEmpty()) return null;
        Commands.Match hit = Commands.find(all, t, true);
        if (hit == null) return null;
        Reply r = run(hit.cmd, "");
        if (r != null && !r.error) r.text = (r.text == null ? "" : r.text + "\n") + "(הבנתי: \"" + hit.name + "\")";
        return r;
    }

    Reply run(Commands.Cmd c, String rest) {
        env.log("פקודה: " + c.name() + " -> " + c.what());
        String more = c.rest() ? rest : "";
        switch (c.type) {
            case Commands.APP: {
                String pkg = c.target.contains("/") ? c.target.substring(0, c.target.indexOf('/')) : c.target;
                return new Reply("פותח את " + c.label).icon("apps").act(Action.OPEN_APP, null, pkg);
            }
            case Commands.ACTIVITY: {
                String[] pc = Commands.component(c.target);
                if (pc == null) return Reply.fail("הפקודה פגומה. אפשר למחוק אותה ולהוסיף מחדש בהגדרות > הפקודות שלי.");
                return new Reply("פותח את " + c.label).icon("apps")
                        .act(Action.INTENT, null, "intent:#Intent;action=android.intent.action.MAIN;component=" + pc[0] + "/" + pc[1] + ";end");
            }
            case Commands.SHORTCUT:
                if (c.target.contains("action=android.intent.action.CALL;") && !env.granted(Env.PHONE)) {
                    return Brain.needPerm("כדי לחייג מקיצור הדרך צריך הרשאת חיוג.", c.name(), Env.PHONE);
                }
                return new Reply("מפעיל את " + c.label).icon("commands").act(Action.INTENT, null, c.target);
            case Commands.MACRO:
                return macro(c.target, more, "מאקרו: " + c.label, c.reply());
            default:
                return runRequest(c, more);
        }
    }

    /** בקשה לעוזר בשם אחר. המילים שאחרי השם (אם מותר) מצטרפות בסוף הבקשה. */
    Reply runRequest(Commands.Cmd c, String rest) {
        if (b.commandDepth >= 3 || b.runningCmds.contains(c.id)) {
            return Reply.fail("הפקודה \"" + c.name() + "\" מפעילה פקודות בלולאה. אפשר לתקן בהגדרות > הפקודות שלי.");
        }
        String req = (c.target + (rest.isEmpty() ? "" : " " + rest)).trim();
        b.commandDepth++;
        b.runningCmds.add(c.id);
        try {
            return b.handleInner(req, Txt.normalize(req));
        } finally {
            b.commandDepth--;
            b.runningCmds.remove(Long.valueOf(c.id));
        }
    }

    private String newReplyId() {
        byte[] x = new byte[8];
        random.nextBytes(x);
        StringBuilder sb = new StringBuilder();
        for (byte v : x) sb.append(String.format("%02x", v & 0xff));
        return sb.toString();
    }

    /** שליחה למאקרו דרואיד. title = כותרת הכרטיס (גם של התשובה מהמאקרו, שמצטרפת אליו). */
    Reply macro(String name, String text, String title, boolean wait) {
        if (name.isEmpty()) return null;
        if (title == null) title = "מאקרו: " + name;
        if (!env.macroApp()) {
            return Reply.fail("מאקרו דרואיד (MacroDroid) לא מותקן בטלפון, ולכן אי אפשר להפעיל את המאקרו \"" + name + "\".");
        }
        String id = wait ? newReplyId() : null;
        String err = env.sendMacro(name, text, id);
        if (err != null) return Reply.fail(err);
        Reply r = new Reply(title, "commands", wait ? "שלחתי. מחכה לתשובה…" : "שלחתי למאקרו דרואיד.");
        r.speech = wait ? "" : "שלחתי.";
        r.waitId = id;
        if (text != null && !text.isEmpty()) r.text += "\n(עם: " + text + ")";
        return r;
    }

    // ---------- ניהול בקול ----------

    Reply listCommands() {
        List<Commands.Cmd> all = list();
        if (all.isEmpty()) {
            Reply r = new Reply("הפקודות שלי", "commands", "עוד אין פקודות משלך. אפשר להוסיף בהגדרות (אפליקציה, קיצור דרך, מסך באפליקציה, "
                    + "מאקרו של מאקרו דרואיד או בקשה), או לומר למשל: \"כשאני אומר רדיו תפתח את אפליקציית הרדיו\".");
            r.act(Action.OUR_SETTINGS, "הוספה בהגדרות", "commands", "add");
            return r;
        }
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        for (Commands.Cmd c : all) {
            sb.append("• ").append(c.names.isEmpty() ? "(בלי שם)" : Txt.join(c.names, " / ")).append(" - ").append(c.what()).append('\n');
            if (!c.names.isEmpty()) sp.append(sp.length() > 0 ? ", " : "").append(c.names.get(0));
        }
        Reply r = new Reply("הפקודות שלי (" + all.size() + ")", "commands", sb.toString().trim());
        r.speech = sp.length() > 0 ? "הפקודות שלך: " + sp + "." : "לפקודות שלך עוד אין שמות.";
        int n = 0;
        for (Commands.Cmd c : all) {
            if (c.names.isEmpty() || n >= 6) continue;
            r.act(Action.SAY, c.names.get(0), c.names.get(0));
            n++;
        }
        r.act(Action.OUR_SETTINGS, "ניהול בהגדרות", "commands", "settings");
        return r;
    }

    Reply newCommandHelp() {
        Reply r = new Reply("פקודה חדשה", "commands", "פקודה = שם שאתה בוחר, שמפעיל אפליקציה, קיצור דרך, מסך באפליקציה, מאקרו של מאקרו דרואיד או בקשה לעוזר.\n"
                + "בהגדרות > הפקודות שלי בוחרים מה להפעיל, ואז מקלידים או אומרים את השם.\n"
                + "אפשר גם לומר: \"כשאני אומר רדיו תפתח את אפליקציית הרדיו\".");
        r.speech = "אפשר להוסיף פקודה בהגדרות, בפקודות שלי. או לומר למשל: כשאני אומר רדיו, תפתח את אפליקציית הרדיו.";
        r.act(Action.OUR_SETTINGS, "הוספה בהגדרות", "commands", "add");
        return r;
    }

    /**
     * "כשאני אומר X <בקשה>" עם כל פועל ("כשאני אומר דנה תתקשר אליה"): השם הוא המילים עד הפועל הראשון (עד 4),
     * והבקשה - כל מה שאחריו, עם "אליו/אליה/לו/לה" במקום השם. null = לא נמצא פועל אחרי השם.
     */
    Reply anyRequest(String rest) {
        String[] w = rest.trim().split("\\s+");
        for (int k = 1; k <= Math.min(4, w.length - 1); k++) {
            String name = String.join(" ", java.util.Arrays.copyOfRange(w, 0, k));
            String req = String.join(" ", java.util.Arrays.copyOfRange(w, k, w.length));
            if (!ANY_VERB.matcher(req).find() || NOT_VERB.matcher(req).find()) continue;
            req = req.replaceFirst("^(אז |ואז )", "");
            // "אפתח" - כך נשמע "תפתח"
            req = req.replaceFirst("^א(פתח|פעיל|תקשר|דליק|כבה|שלח|נגן|ריץ|עשה|בצע)(?= |$)", "ת$1");
            if (ANY_CONTACT.matcher(Brain.unquote(name)).matches() && CALL_VERB.matcher(req).find()) return callByName();
            req = req.replaceAll("(?<=^| )(אליו|אליה|לו|לה)(?= |$)", "ל" + Brain.unquote(name));
            Matcher m = Pattern.compile("^" + RUN_VERBS + "( לי)?( את)? (.+)$").matcher(req);
            if (m.find()) {
                boolean justDo = m.group(1).matches("^(תעשה|עשה|תעשי|עשי|תבצע|בצע|תבצעי|בצעי)$");
                return createFromChat(name, m.group(4), justDo ? m.group(4) : req, justDo);
            }
            return createFromChat(name, req, req, true);
        }
        return null;
    }

    /** "כשאני אומר שם של מישהו תתקשר אליו": מעכשיו שם של איש קשר לבד - שאלה אם להתקשר אליו. */
    Reply callByName() {
        env.setPref(CALL_BY_NAME, "1");
        Reply r = new Reply("התקשרות לפי שם", "call", "מעכשיו, כשתגיד רק שם של איש קשר (למשל \"אמא\"), אשאל אם להתקשר אליו.\n"
                + "כדי להפסיק אפשר לומר \"בטל התקשרות לפי שם\".");
        r.speech = "בסדר. מעכשיו כשתגיד רק שם של איש קשר, אשאל אם להתקשר אליו.";
        r.act(Action.SAY, "ביטול", "בטל התקשרות לפי שם", "close");
        return r;
    }

    /** שם של איש קשר לבד, כשההתקשרות לפי שם פועלת: הבקשה "תתקשר ל..." (שמבקשת אישור). null = לא שם של איש קשר. */
    String callByNameRequest(String t) {
        if (!"1".equals(env.pref(CALL_BY_NAME, "")) || t.split(" ").length > 3) return null;
        String key = Commands.key(t);
        if (key.isEmpty()) return null;
        for (Env.Contact c : env.contacts()) if (Commands.key(c.name).equals(key)) return "תתקשר ל" + t;
        return null;
    }

    /** "כשאני אומר X תפעיל Y": מאקרו, אפליקציה, או בקשה לעוזר. */
    Reply createFromChat(String rawName, String what, String request, boolean justDo) {
        String name = Brain.unquote(rawName);
        what = Brain.unquote(what);
        List<Commands.Cmd> all = list();
        String err = Commands.nameProblem(all, null, name);
        if (err != null) return Reply.fail(err);
        Commands.Cmd c = new Commands.Cmd();
        Matcher m;
        String appName = null; // לא null = חיפשנו אפליקציה בשם הזה
        if ((m = Pattern.compile("^(ה)?מאקרו (.+)$").matcher(what)).find()) {
            c.type = Commands.MACRO;
            c.target = c.label = Brain.unquote(m.group(2));
        } else {
            m = Pattern.compile("^(ה)?(אפליקציה|אפליקציית|יישום) (.+)$").matcher(what);
            boolean explicitApp = m.find();
            String app = explicitApp ? m.group(3).trim() : what;
            // "תפתח רדיו" - אפליקציה; "תפעיל טיימר לעשר דקות" (יותר משתי מילים) - בקשה לעוזר
            if (explicitApp || !justDo && app.split("\\s+").length <= 2) {
                appName = app;
                Env.App a = b.device.findApp(appName);
                if (a != null) {
                    c.type = Commands.APP;
                    c.target = a.pkg;
                    c.label = a.label;
                } else if (explicitApp) {
                    return Reply.fail("לא מצאתי אפליקציה בשם \"" + appName + "\".");
                }
            }
            if (c.target.isEmpty()) {
                c.type = Commands.REQUEST;
                c.target = c.label = Brain.unquote(request);
            }
        }
        // בקשה שמזכירה את השם ("רדיו" -> "תפתח רדיו") בסדר: כשהיא רצה, הפקודה עצמה לא נבדקת. אבל בקשה שהיא בדיוק השם - לא
        if (c.type == Commands.REQUEST && Commands.key(c.target).equals(Commands.key(name))) {
            return Reply.fail("הפקודה לא יכולה להפעיל את עצמה.");
        }
        c.names.add(Commands.clean(name));
        if (Commands.add(env, c) == null) return Reply.fail("אפשר לשמור עד " + Commands.MAX_COMMANDS + " פקודות.");
        String noApp = appName != null && c.type == Commands.REQUEST
                ? "לא מצאתי אפליקציה בשם \"" + appName + "\", אז זו תהיה בקשה לעוזר.\n" : "";
        Reply r = new Reply("פקודה חדשה", "commands", noApp + "מעכשיו, כשתגיד \"" + name + "\" - " + c.action() + ".\nאפשר לשנות ולמחוק בהגדרות > הפקודות שלי.");
        r.speech = (noApp.isEmpty() ? "בסדר. " : "לא מצאתי אפליקציה בשם " + appName + ", אז זו תהיה בקשה. ")
                + "מעכשיו כשתגיד " + name + ", " + c.action() + ".";
        r.act(Action.SAY, "נסה עכשיו", name, "play");
        return r;
    }

    /** "תן שם לפקודה החדשה", "הוסף שם לוואטסאפ". null = לא נמצאה פקודה והבקשה לא הזכירה "פקודה". */
    Reply addNameRequest(String prep, String x) {
        String q = x.trim();
        boolean explicit = !prep.equals("ל") || q.startsWith("פקודה");
        q = q.replaceFirst("^(ה)?פקודה\\s*", "").replaceFirst("^(של|בשם)\\s+", "").trim();
        List<Commands.Cmd> all = list();
        Commands.Cmd c = q.isEmpty() || q.matches("^(החדשה|האחרונה|שהוספתי|החדשה שהוספתי|האחרונה שהוספתי|החדשה ביותר)$")
                ? Commands.newest(all) : Commands.byName(all, q);
        if (c == null) {
            if (!explicit) return null;
            return Reply.fail(all.isEmpty() ? "עוד אין פקודות. אפשר להוסיף בהגדרות > הפקודות שלי."
                    : "לא מצאתי פקודה בשם \"" + q + "\". אפשר לומר \"הפקודות שלי\".");
        }
        if (c.names.size() >= Commands.MAX_NAMES) {
            return Reply.fail("לפקודה הזו כבר יש " + Commands.MAX_NAMES + " שמות. אפשר למחוק שם בהגדרות > הפקודות שלי.");
        }
        return startNaming(c);
    }

    Reply deleteCommand(String x) {
        String q = x.trim().replaceFirst("^(של|בשם)\\s+", "").trim();
        if (q.matches("^(ה)?(אחרונה|קודמת)( .*)?$")) return null; // "מחק את הפקודה האחרונה" = מחיקה מהשיחה
        Commands.Cmd c = Commands.byName(list(), q);
        if (c == null) return Reply.fail("לא מצאתי פקודה בשם \"" + q + "\". אפשר לומר \"הפקודות שלי\".");
        b.pendingDeleteCmd = c;
        Reply r = Brain.confirmCard("למחוק את הפקודה \"" + c.name() + "\" (" + c.what() + ")?", "כן, למחוק");
        r.speech = "למחוק את הפקודה " + c.name() + "?";
        r.icon = "commands";
        return r;
    }

    /** "מחק את השם X" - רק אם X הוא שם של פקודה (אחרת זו בקשה אחרת). */
    Reply deleteName(String x) {
        String q = Brain.unquote(x.replaceFirst("\\s+(מהפקודה|מפקודה|של הפקודה)( .*)?$", ""));
        String k = Commands.key(q);
        Commands.Cmd owner = null;
        for (Commands.Cmd c : list()) for (String n : c.names) if (Commands.key(n).equals(k)) owner = c;
        if (owner == null) return null;
        if (owner.names.size() == 1) {
            return Reply.fail("זה השם היחיד של " + owner.what() + ". כדי למחוק את כל הפקודה אפשר לומר \"מחק פקודה " + q + "\".");
        }
        Commands.Cmd after = Commands.removeName(env, q);
        Reply r = new Reply("השם \"" + q + "\" נמחק." + (after != null ? " נשארו: " + Txt.join(after.names, ", ") + "." : "")).icon("commands");
        r.speech = "השם " + q + " נמחק.";
        return r;
    }
}
