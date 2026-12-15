package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * הבנת בקשות בעברית לפי כללים (בלי מודל שפה): טקסט -> Reply (מה להציג, מה להקריא, אילו פעולות לבצע).
 * לא נוגע בממשק ולא באנדרואיד - הכול דרך {@link Env}. רץ בתהליכון רקע; כל הכניסות מסונכרנות.
 * הכללים עצמם מחולקים לפי תחום (TimeSkills, CommSkills, PlanSkills, DeviceSkills, KnowSkills, CommandSkills),
 * וסדר הבדיקה - שקובע מי "זוכה" בבקשה - כאן, ב-{@link #handleInner}.
 */
public final class Brain {
    final Env env;
    final TimeSkills time;
    final CommSkills comm;
    final PlanSkills plan;
    final DeviceSkills device;
    final KnowSkills know;
    final CommandSkills cmds;
    final ToolSkills tools;
    final RuleSkills rules;
    /** תחבורה ציבורית דרך מובידוס (Kotlin; המסווג ב-il.ozer.assistant.nlu). */
    final TransitSkills transit;
    /** שכבת ההבנה הסטטיסטית: ניסוח מובן כשאף כלל לא תפס, והצעות ל"לא הבנתי". */
    final NluFallback nlu;
    /** מודל ההבנה (אם יובא והופעל): אחרי המסווג, כשגם הוא לא הבין. */
    final LlmFallback llm;

    // ---------- הקשר שיחה ----------
    Encyclopedia.Article article;
    int articlePos;
    People.Person lastPerson;
    Env.Call lastCaller;
    Env.Sms lastSms;
    Env.Notif lastNotif;
    /** ממה הגיעה ההודעה האחרונה שהוצגה ("תענה לו"): sms / notif / call. */
    String lastSource;
    /** סטופר: env.elapsed() בהתחלה, 0 = כבוי. */
    long stopwatchStart;
    Reply lastReply;

    // ---------- פעולה שמחכה לאישור ----------
    String pendingCall, pendingCallName;
    String pendingSmsNumber, pendingSmsName, pendingSmsText;
    String pendingNotifKey, pendingNotifName, pendingNotifText;
    boolean pendingClearNotes, pendingClearReminders;
    Commands.Cmd pendingDeleteCmd;
    /** כלי שמחכה לאישור (התשובה המוכנה), קובץ כלים לייבוא, וקובץ כלים למחיקה. */
    java.util.function.Supplier<Reply> pendingTool;
    String pendingImportName, pendingImportJson, pendingRemoveTool;
    /** כלל אוטומציה שמחכה לאישור שמירה / מספר כלל למחיקה (0 = אין). */
    Rules.Rule pendingRule;
    int pendingRemoveRule;

    // ---------- מצבים ----------
    /** מצב רשימה/הכתבה: כל משפט = פריט/קטע. null כשהמצב כבוי. */
    List<String> listItems;
    String listTitle;
    boolean listShop, dictMode;
    /** "פקודות שלי": הפקודה שמחכה לשם (0 = לא במצב מתן שם). */
    long namingId, namingAt;
    /** שם שנשמר עכשיו: "ביטול" מיד אחריו מוחק אותו. */
    String undoName;
    long undoNameAt;
    /** עומק הפעלה של פקודה שהיא בקשה לעוזר, והפקודות שרצות עכשיו - נגד לולאות. */
    int commandDepth;
    final List<Long> runningCmds = new ArrayList<>();
    /** עומק "הצלה" של בקשה שלא הובנה (תיקון/למידה/דמיון): בתוך הרצה חוזרת לא מנחשים ולא עונים "לא הבנתי". */
    int rescueDepth;
    /** לבדיקות: בלי תיקון שגיאות ודמיון, כדי לבדוק את הכללים עצמם. */
    boolean noRescue;
    /** הבקשה האחרונה שלא הובנה וההצעות שניתנו לה - כדי ללמוד מהבחירה ({@link Learned}). */
    String lastFailed;
    List<String> lastFailedChoices;
    long lastFailedAt;
    /** השמות המוכרים לבקשה הנוכחית (אנשי קשר ואפליקציות נקראים פעם אחת לבקשה). */
    private java.util.Set<String> knownCache;

    public Brain(Env env) {
        this.env = env;
        time = new TimeSkills(this);
        comm = new CommSkills(this);
        plan = new PlanSkills(this);
        device = new DeviceSkills(this);
        know = new KnowSkills(this);
        cmds = new CommandSkills(this);
        tools = new ToolSkills(this);
        rules = new RuleSkills(this);
        transit = new TransitSkills(this);
        nlu = new NluFallback(this);
        llm = new LlmFallback(this);
    }

    private static final Pattern REPEAT_THAT = Pattern.compile(
            "^(חזור על זה|תחזור על זה|תחזור על זה שוב|תחזור שוב|חזור שוב|תגיד שוב|תגיד עוד פעם|עוד פעם|מה אמרת|לא שמעתי|תקריא שוב|הקרא שוב|תחזור על התשובה)$");

    /** בקשה מפורשת לשמוע: התשובה מוקראת גם כשהבקשה הוקלדה או נלחצה (ולא "תקרא לאמא" - שם זה לקרוא למישהו). */
    private static final Pattern ALOUD = Pattern.compile("^(הקרא|תקריא|הקריאי|תקריאי)( |$)|^(תקרא|קרא|תקראי)( לי)? את ");

    /** הנקודה המרכזית: טקסט מהמשתמש -> תשובה. */
    public synchronized Reply handle(String raw) {
        String t = Txt.normalize(raw);
        // "חזור על זה" - לפני בדיקת האישורים, כדי לא לבטל שאלה שמחכה לתשובה
        if (REPEAT_THAT.matcher(t).matches() && listItems == null) {
            if (lastReply == null) return new Reply("עוד לא אמרתי כלום בשיחה הזו.");
            Reply r = new Reply(lastReply.title, lastReply.icon, lastReply.text);
            r.hero = lastReply.hero;
            r.speech = lastReply.speech;
            r.aloud = true;
            return r;
        }
        Reply r;
        // בהכתבה וברשימה "הקרא..." הוא טקסט שנכתב, לא בקשה לשמוע
        boolean modal = listItems != null || dictMode;
        knownCache = null;
        // "כן" אחרי "לא הבנתי, אולי התכוונת ל..." עם הצעה אחת: ההצעה רצה (ונלמדת, כמו לחיצה עליה)
        if (!modal && lastFailed != null && lastFailedChoices != null && Txt.YES.matcher(t).matches() && !hasPending()
                && env.elapsed() - lastFailedAt <= Learned.WINDOW_MS) {
            List<String> real = new ArrayList<>();
            for (String c : lastFailedChoices) if (!c.equals("עזרה")) real.add(c);
            if (real.size() == 1) {
                raw = real.get(0);
                t = Txt.normalize(raw);
            } else if (real.size() > 1) {
                Reply q = new Reply("לאיזו מההצעות?").asking();
                q.speech = "לאיזו? " + Txt.join(real, ", או ");
                for (String c : real) q.act(Action.SAY, c, c);
                lastFailedAt = env.elapsed();
                return q;
            }
        }
        learnChoice(t, modal);
        try {
            r = handleInner(raw, t);
        } catch (RuntimeException e) {
            env.log("שגיאה בבקשה \"" + raw + "\": " + e);
            r = Reply.fail("משהו השתבש בטיפול בבקשה. אפשר לנסות שוב או בניסוח אחר.");
        }
        if (r == null) r = notUnderstood(t);
        if (!modal && ALOUD.matcher(t).find()) r.aloud = true;
        if (!r.hasAuto() && !r.error && !r.append) lastReply = r;
        return r;
    }

    private static final Pattern EMERGENCY = Pattern.compile(
            "^(חירום|מצב חירום|עזרה דחופה|הצילו|קריאת חירום|שיחת חירום|אני צריך עזרה דחופה|אני צריכה עזרה דחופה|תעזור לי דחוף|עזרה מהר)$");
    private static final Pattern DICT_START = Pattern.compile(
            "^(בוא |אני רוצה |תתחיל |התחל |פתח |תפתח )?(נכתיב |להכתיב |לעשות |נעשה )?(הכתבה|הכתבה חדשה|מצב הכתבה|הכתבה ארוכה)$"
                    + "|^(אני רוצה להכתיב|תכתוב מה שאני אומר|תקליד מה שאני אומר|כתוב מה שאני אומר)$");
    private static final Pattern LIST_START = Pattern.compile("^(בוא |אני רוצה |תתחיל |התחל |פתח |תפתח )?(להכתיב |לכתוב |לרשום |נכתוב |נרשום )?"
            + "(רשימה חדשה|רשימת קניות חדשה|מצב רשימה|רשימה ארוכה|רשימה)( של| בשם)?( (.+))?$");
    static final Pattern MORE = Pattern.compile("^(המשך|תמשיך|עוד|הלאה|ועוד|המשך לקרוא|תמשיך לקרוא)$");

    /** סדר הכללים. פקודה שהיא בקשה לעוזר רצה דרך כאן שוב. */
    Reply handleInner(String raw, String t) {
        if (t.isEmpty()) return new Reply("לא שמעתי כלום. אפשר לנסות שוב.");
        if (listItems != null) return plan.listStep(raw, t);
        if (namingId != 0) {
            Reply named = cmds.namingStep(t);
            if (named != null) return named;
        }
        if (undoName != null) {
            Reply undone = cmds.undoStep(t);
            if (undone != null) return undone;
        }
        Reply confirm = handlePending(t);
        if (confirm != null) return confirm;

        Matcher m;
        // חירום - לפני הכול (גם לפני "עזרה" ולפני הפקודות של המשתמש)
        if (EMERGENCY.matcher(t).matches()) return comm.emergency();
        Reply mine = cmds.commands(t);
        if (mine != null) return mine;
        // כלים מקובץ שהמשתמש ייבא ואישר - כמו הפקודות שלו, לפני הכללים המובנים
        if ((mine = tools.manage(t)) != null) return mine;
        if ((mine = tools.handle(raw, t, false)) != null) return mine;
        // כללי אוטומציה ("כש...", "חצי שעה אחרי ש...") - לפני התזכורות, כי הפעולה עצמה יכולה להיות "תזכיר לי..."
        if ((mine = rules.handle(t)) != null) return mine;
        if (DICT_START.matcher(t).matches()) return plan.listStart(false, null, true);
        if ((m = LIST_START.matcher(t)).find()
                && (m.group(1) != null || m.group(2) != null || !m.group(3).equals("רשימה") || m.group(4) == null && m.group(6) == null)) {
            return plan.listStart(m.group(3).contains("קניות"), m.group(6), false);
        }
        if (t.matches("^(עזרה|מה אתה יודע( לעשות)?|מה את יודעת( לעשות)?|מה אפשר( לעשות)?|איך משתמשים|תעזור לי|במה אתה יכול לעזור)$")) return help();
        if (MORE.matcher(t).matches()) return know.more();
        Reply ext = extra(t, raw);
        if (ext != null) return ext;

        if (t.matches(".*(מה השעה|מה השעה עכשיו|כמה השעה|השעה עכשיו).*")) return time.time();
        if (t.matches(".*(פרשת השבוע|פרשת שבוע|איזו פרשה|איזה פרשה|מה הפרשה|פרשה השבוע).*")) return time.parasha(t.contains("הבא"));
        if (t.matches(".*(תאריך עברי|איזה תאריך עברי|מה התאריך העברי).*")) return time.date(true);
        if (t.matches(".*(מה התאריך|איזה תאריך|איזה יום היום|מה היום|תאריך היום|איזה יום).*")) return time.date(false);
        if (t.matches(".*(מה יש לי|מה מתוכנן|מה בלוח|לוח השנה|לוח שנה|יומן|אירועים|פגישות).*")) {
            return time.agenda(t.contains("מחר") ? -1 : t.contains("שבוע") ? 7 : 0, raw);
        }

        if (t.matches("^(תתקשר|התקשר|חייג|תחייג) (אליו|אליה)$") && lastPerson != null && !lastPerson.numbers.isEmpty()) {
            return comm.askCall(lastPerson.name, lastPerson.numbers.get(0));
        }
        if ((m = Pattern.compile("^(תתקשר|התקשר|חייג|תחייג|צלצל|תצלצל|תתקשרי|התקשרי|תחייגי)( אל| ל| ל-|)\\s*(.+)$").matcher(t)).find()) {
            return comm.call(stripL(m.group(3)), raw);
        }
        if ((m = Pattern.compile("^(מה )?(ה)?(מספר|טלפון|מספר הטלפון|הטלפון|המספר)( של| ל)\\s*(.+)$").matcher(t)).find()) {
            return comm.number(m.group(5), raw);
        }

        if ((m = Pattern.compile("^(תזכיר לי|הזכר לי|תזכורת|תזכירי לי|תעשה לי תזכורת|קבע תזכורת|תקבע תזכורת)\\s*(.*)$").matcher(t)).find()) {
            return plan.remind(m.group(2));
        }
        if ((m = Pattern.compile("^(מחק|בטל|תמחק|תבטל|הסר|תסיר|מחקי|בטלי)( את)? (ה)?תזכורת( מספר)?\\s+(.+)$").matcher(t)).find()) {
            return plan.deleteReminder(m.group(5));
        }
        if (t.matches(".*תזכורות.*") && !t.contains("מחק") && !t.contains("בטל") && !t.contains("נקה")) return plan.listReminders();
        if (t.matches("^(מחק|בטל|תמחק|תבטל|נקה|תנקה) (את )?(כל )?(ה)?תזכורות$")) {
            if (Reminders.all(env).isEmpty()) return new Reply("אין תזכורות פתוחות.");
            pendingClearReminders = true;
            return confirmCard("למחוק את כל התזכורות?", "כן, למחוק");
        }

        if ((m = Pattern.compile("^(רשום|תרשום|תרשמי|רשמי|פתק|תכתוב|כתוב|שמור פתק|תשמור|רשום פתק|פתק חדש)( ש| לי| פתק|:)?\\s*(.+)$").matcher(t)).find()
                && !m.group(3).matches("^(ים|ים שלי)$")) {
            return plan.addNote(m.group(3));
        }
        if (t.matches(".*(מה רשמתי|הפתקים|פתקים|תקרא פתקים|הקרא פתקים|מה כתבתי).*") && !t.startsWith("מחק") && !t.startsWith("נקה")) {
            return plan.listNotes();
        }
        if (t.matches("^(מחק|נקה|תמחק|תנקה) (את )?(כל )?(ה)?פתקים$")) {
            if (Notes.all(env).isEmpty()) return new Reply("אין פתקים.");
            pendingClearNotes = true;
            return confirmCard("למחוק את כל הפתקים?", "כן, למחוק");
        }
        if (t.matches("^(מחק|תמחק|בטל|תבטל) (את )?(ה)?פתק (ה)?אחרון$")) return plan.removeLastNote();

        // "כשאני אומר שם של מישהו תתקשר אליו": שם של איש קשר לבד
        String call = cmds.callByNameRequest(t);
        if (call != null) return handleInner(call, call);
        // כלים של אפליקציות מותקנות - אחרי כל הכללים המובנים (אפליקציה לא "גונבת" בקשה מוכרת)
        Reply tool = tools.handle(raw, t, true);
        if (tool != null) return tool;
        String q = KnowSkills.wikiQuery(t);
        if (q != null) return know.lookup(q, true);
        // שם של פקודה עם שגיאת הכתבה קטנה - כשאף כלל לא הבין, לפני ניחוש ערך מהמשפט כולו
        Reply near = cmds.fuzzyCommand(t);
        if (near != null) return near;
        // בתוך הרצה חוזרת של בקשה מתוקנת: לא לנחש ערך ולא לענות "לא הבנתי" - שהגרסה הבאה תנסה
        if (rescueDepth > 0) return null;
        Reply saved = rescue(t);
        if (saved != null) return saved;
        // המסווג: כוונה ברורה בניסוח שהכללים לא מכירים -> אותה בקשה בניסוח שהם מכירים
        Reply understood = nlu.handle(raw, t);
        if (understood != null) return understood;
        Reply model = llm.handle(raw, t);
        if (model != null) return model;
        Reply guess = know.lookup(t, false);
        if (guess != null) return guess;
        return notUnderstood(t);
    }

    /**
     * בקשה שאף כלל לא הבין: (1) ניסוח שהמשתמש כבר בחר לו הצעה, (2) גרסאות עם תיקון של שגיאות הקלדה
     * והכתבה ({@link Fix}) - כל גרסה רצה שוב דרך הכללים, והראשונה שהובנה זוכה, (3) דמיון גבוה מאוד
     * לדוגמה של כישור בלי פרטים ({@link Sim#direct}). null = לא נמצא.
     */
    Reply rescue(String t) {
        if (noRescue) return null;
        rescueDepth++;
        try {
            String learned = Learned.get(env, t);
            if (learned != null) {
                Reply r = handleInner(learned, Txt.normalize(learned));
                if (r != null) return r;
            }
            for (Fix.Candidate c : Fix.candidates(t, knownNames(), tools.words(), 12)) {
                if (!c.sure) continue;   // יוצע ב"אולי התכוונת ל..."
                Reply r = handleInner(c.text, c.text);
                if (r != null) {
                    env.log("תיקון: \"" + t + "\" -> \"" + c.text + "\"");
                    return r;
                }
            }
            Sim.Hit h = Sim.direct(t);
            if (h != null) {
                Reply r = handleInner(h.skill.tap, h.skill.tap);
                if (r != null) {
                    env.log("דמיון: \"" + t + "\" -> " + h);
                    return r;
                }
            }
            return null;
        } finally {
            rescueDepth--;
        }
    }

    /** מילים שאסור "לתקן" לאוצר המילים: שמות אנשי קשר, אפליקציות, כינויים ופקודות של המשתמש. */
    java.util.Set<String> knownNames() {
        if (knownCache != null) return knownCache;
        java.util.Set<String> out = new java.util.HashSet<>();
        try {
            for (Env.Contact c : env.contacts()) if (c.name != null) out.add(c.name);
            for (Env.App a : env.apps()) if (a.label != null) out.add(a.label);
            out.addAll(People.nicknames(env).keySet());
            out.addAll(Commands.allNames(Commands.load(env)));
            out.addAll(tools.words());
        } catch (RuntimeException e) {
            env.log("knownNames: " + e);
        }
        knownCache = out;
        return out;
    }

    /** בחירה באחת ההצעות של "לא הבנתי" (תוך 3 דקות) - נשמרת, והפעם הבאה הבקשה המקורית תרוץ כמוה. */
    void learnChoice(String t, boolean modal) {
        if (lastFailed == null) return;
        String failed = lastFailed;
        List<String> choices = lastFailedChoices;
        boolean fresh = env.elapsed() - lastFailedAt <= Learned.WINDOW_MS;
        lastFailed = null;
        lastFailedChoices = null;
        if (modal || !fresh || choices == null) return;
        for (String c : choices) {
            if (Txt.normalize(c).equals(t) && !c.equals("עזרה")) {
                Learned.add(env, failed, c);
                return;
            }
        }
    }

    private static final String NOTE_CALL_GUARD = "^(תזכיר|הזכר|תזכורת|תזכירי|תעשה לי תזכורת|קבע תזכורת|תקבע תזכורת|רשום|תרשום|תרשמי|רשמי|פתק|תכתוב|כתוב|"
            + "שמור פתק|תשמור|תתקשר|התקשר|חייג|תחייג|צלצל|תצלצל|תתקשרי|התקשרי|תחייגי|מה המספר|המספר של|מה הטלפון|הטלפון של|מספר של|טלפון של).*";

    /** בקשות שנבדקות לפני השעה והתאריך (כדי ש"כמה היום לעומר" לא ייתפס כ"מה היום"). */
    Reply extra(String t, String raw) {
        Matcher m;
        Reply r;
        if ((r = clearChat(t)) != null) return r;
        if ((r = time.minyan(t)) != null) return r;
        if ((r = plan.shopping(t, raw)) != null) return r;
        if ((r = phoneTools(t, raw)) != null) return r;
        if ((m = Pattern.compile("^(מה רשמתי|חפש בפתקים|תחפש בפתקים|מצא בפתקים|יש פתק|יש לי פתק)\\s+(על|לגבי|בנושא|עם|של|ש)?\\s*(.+)$").matcher(t)).find()) {
            return plan.searchNotes(m.group(3));
        }
        if ((m = Pattern.compile("^(תעיר אותי|תעירי אותי|הער אותי|תעיר|השכמה|(תכוון |כוון |תקבע |קבע |תפעיל |הפעל |תעשה |תוסיף |הוסף )?(לי )?שעון מעורר)\\s*(ל|ב-|ל-)?\\s*(.*)$").matcher(t)).find()) {
            return plan.alarm(m.group(5));
        }
        if (t.matches("^(אילו|איזה|מה ה|הצג|תציג|תראה|הראה)( לי)?( את)? ?(ה)?(שעונים המעוררים|שעונים מעוררים|התראות השעון|השעונים)( שלי)?$")) {
            return new Reply("שעונים מעוררים", "alarm", "פותח את רשימת השעונים המעוררים").act(Action.SHOW_ALARMS, null, null);
        }
        if ((m = Pattern.compile("^(תפעיל |הפעל |תקבע |קבע |תכוון |כוון |תשים |שים )?(לי )?(טיימר)\\s*(של|למשך|ל-|ל)?\\s*(.*)$").matcher(t)).find()) {
            return plan.timer(m.group(5));
        }
        if ((m = Pattern.compile("^(שלח|תשלח|שלחי|תשלחי)((?: (?:הודעה|הודעת|את|סמס|מסרון|טקסט|הודעת טקסט))*)\\s+(ל-|אל |ל)\\s*(.+)$").matcher(t)).find()) {
            return comm.sms(m.group(4), raw);
        }
        // תזכורת/פתק/חיוג - הטקסט שלהם יכול להכיל כל מילה ("תזכיר לי לבדוק את הסוללה"): לא לבצע את המילים שבתוכם
        if (t.matches(NOTE_CALL_GUARD)) {
            // חוץ מחיוג למוקד הקווים של תחנה ("חייג למוקד של תחנה 2186") - דרך מובידוס, לא לאיש קשר
            if (TransitSkills.isDialRequest(t) && (r = transit.handle(t, raw)) != null) return r;
            return null;
        }
        // "מה זה פנס" / "מי היה..." - שאלה לאנציקלופדיה; רק תרגיל חשבון נבדק כאן
        if (t.matches("^(מי |מה זה|מה זאת|מה זו|מה פירוש|מה הפירוש|מה המשמעות).*")) {
            if ((m = Pattern.compile("^(מה זה|מה זאת|מה זו)\\s+(.+)$").matcher(t)).find()) return know.calc(m.group(2));
            return null;
        }
        // תחבורה ציבורית (מובידוס): לפני הכללים הרחבים של תאריכים וניווט; המסווג מחליט, ורק עם עוגן במשפט
        if ((r = transit.handle(t, raw)) != null) return r;
        if ((r = moreTools(t)) != null) return r;
        if ((r = device.controls(t, raw)) != null) return r;
        // לוח עברי: עומר, ראש חודש, חגים
        Holidays.Holiday hol = Holidays.find(t);
        if (hol == null && t.matches(".*(ספירת העומר|לעומר|בעומר|העומר).*")) return time.omer();
        if (t.contains("ראש חודש")) return time.roshChodesh();
        if (hol != null && t.matches(".*(מתי|כמה ימים|כמה זמן|עוד כמה|באיזה תאריך|באיזה יום|תאריך|יחול|חל).*")) return time.holiday(hol);
        if ((r = time.zmanim(t)) != null) return r;
        if ((m = Pattern.compile("^(כמה זה|כמה יוצא|כמה|תחשב לי|תחשב|חשב לי|חשב|תחשבי|חשבי|מה התוצאה של|מה זה|מה יוצא)\\s+(.+)$").matcher(t)).find()) {
            Reply c = know.calc(m.group(2));
            if (c != null) return c;
        }
        if (t.matches("^[\\d(\\-].*")) {
            Reply c = know.calc(t);
            if (c != null) return c;
        }
        return null;
    }

    /** כלי טלפון: יומן, תשובה להודעה, כינוי, שיחות והודעות, אנשי קשר, מצלמה, הקלטה, מיקום ועוד. */
    Reply phoneTools(String t, String raw) {
        Matcher m;
        Reply r;
        // יומן (לוח השנה של הטלפון): הוספת אירוע - לפני בדיקת "תרשום"
        String calWords = "(ביומן|ליומן|בלוח השנה|ללוח השנה|בלוח שנה|ללוח שנה|ביומן שלי|ליומן שלי)";
        if (t.matches("^(תוסיף|הוסף|תוסיפי|הוסיפי|תרשום|רשום|תרשמי|רשמי|קבע|תקבע|שים|תשים|תכניס|הכנס|תכתוב|כתוב)( לי)? .*")
                && t.matches(".*" + calWords + "( .*|$)")) {
            String rest = t.replaceFirst("^\\S+( לי)? ", "").replaceAll("\\s*" + calWords + "\\s*", " ").trim();
            rest = rest.replaceFirst("^(אירוע|פגישה|את)\\s+", "").trim();
            return plan.calendarEvent(rest);
        }
        // תשובה להודעה - לפני הכול (הטקסט החופשי יכול להכיל כל מילה)
        if ((m = Pattern.compile("^(תענה|ענה|תעני|עני|תשיב|השב|תשיבי|תחזיר|החזר) (לו|לה|להם|להודעה|לאחרונה)( הודעה)?(:)?\\s*(.+)$").matcher(t)).find()) {
            return comm.replyMsg(m.group(5));
        }
        // כינוי לאיש קשר: "תשמור את רחל כהן בתור אמא" - לפני הפתקים ("תשמור...")
        // ("תקבע את וייז בתור אפליקציית ניווט" - לא כינוי)
        if ((m = Pattern.compile("^(שמור|תשמור|שמרי|תשמרי|קבע|תקבע)( את)? (.+?) (בתור|ככינוי|בכינוי|עם הכינוי|תחת הכינוי|בשם הכינוי) (.+)$").matcher(t)).find()
                && !t.matches(".*(ניווט|לניווט|ניווט קבועה)$")) {
            return comm.saveNickname(m.group(3), m.group(5), raw);
        }
        // הודעה בוואטסאפ: "שלח בוואטסאפ לאבא שאני מאחר"
        if ((m = Pattern.compile("^(שלח|תשלח|שלחי|תשלחי|תכתוב|כתוב)( הודעה| הודעת)? (בוואטסאפ|בווטסאפ|בוואצאפ|בווצאפ|וואטסאפ|ווטסאפ|בוואטספ)( הודעה)? (ל-|אל |ל)\\s*(.+)$").matcher(t)).find()) {
            return comm.whatsapp(m.group(6), raw);
        }
        // תזכורת/פתק/חיוג/שליחה - לא לגעת (הטקסט יכול להכיל כל מילה)
        if (t.matches("^(תזכיר|הזכר|תזכורת|תזכירי|תעשה לי תזכורת|קבע תזכורת|תקבע תזכורת|רשום|תרשום|תרשמי|רשמי|פתק|תכתוב|כתוב|שמור פתק|"
                + "תתקשר|התקשר|חייג|תחייג|צלצל|תצלצל|שלח|תשלח|שלחי|תשלחי).*")
                && !t.matches("^(תתקשר|התקשר|חייג|תחייג) (אליו|אליה|בחזרה|למי שהתקשר|לשיחה האחרונה|לשיחה שפספסתי)( בחזרה)?$")) {
            return null;
        }
        if ((r = comm.tools(t, raw)) != null) return r;
        return device.tools(t, raw);
    }

    /** סיכום יומי, דף יומי, תאריכים, יחידות, כינויים, הגדרות הדיבור. */
    Reply moreTools(String t) {
        Matcher m;
        if (t.matches("^(בוקר טוב|בוקר אור|צהריים טובים|ערב טוב|סיכום יומי|סיכום היום|סיכום בוקר|תדריך יומי|תדריך בוקר|מה מחכה לי היום)( לך| עוזר)?$")) {
            return time.daily(t.startsWith("בוקר"));
        }
        if (t.matches(".*(הדף היומי|דף יומי|דף היומי|הדף של היום|איזה דף היום|איזה דף לומדים).*")) {
            return time.dafYomi(t.contains("מחר") ? 1 : t.contains("אתמול") ? -1 : 0);
        }
        if (t.matches(".*(רמב\"ם|רמבם|הרמב\"ם|הרמבם)( ה)? ?(יומי|היומי|להיום|של היום|של מחר|למחר).*")
                || t.matches(".*(פרק|פרקי|שלושה פרקים|3 פרקים|פרק אחד) (ה)?(רמב\"ם|רמבם).*")) {
            return time.rambamYomi(t.contains("מחר") ? 1 : t.contains("אתמול") ? -1 : 0);
        }
        Reply d = time.dates(t);
        if (d != null) return d;
        Reply u = know.units(t);
        if (u != null) return u;
        if (t.matches("^(מה |הצג |תציג |תראה |הראה |תקריא )?(לי )?(את )?(ה)?כינויים( שלי)?$")) return comm.listNicknames();
        if ((m = Pattern.compile("^(מחק|תמחק|בטל|תבטל|הסר|תסיר)( את)? (ה)?כינוי (.+)$").matcher(t)).find()) {
            return comm.deleteNickname(m.group(4).trim());
        }
        return device.voiceSettings(t);
    }

    static Reply clearChat(String t) {
        if (!t.matches("^(נקה|תנקה|נקי|תנקי|מחק|תמחק|מחקי|תמחקי|אפס|תאפס)( .*)?$")) {
            if (t.matches("^(שיחה חדשה|התחל שיחה חדשה|תתחיל שיחה חדשה|נתחיל מחדש)$")) {
                return new Reply("מתחילים שיחה חדשה.").act(Action.CLEAR_CHAT, null, null);
            }
            return null;
        }
        if (t.matches(".*(הבקשה|השאלה|ההודעה|התשובה|הפקודה) האחרונה.*")) {
            return new Reply("הבקשה האחרונה נמחקה.").act(Action.CLEAR_LAST, null, null);
        }
        if (t.matches(".*(שיחה|שיחות|היסטוריה|היסטוריית|המסך|הצ'אט|הצאט).*") && !t.matches(".*(שיחות אחרונות|יומן השיחות|יומן שיחות).*")) {
            return new Reply("השיחה נוקתה.").act(Action.CLEAR_CHAT, null, null);
        }
        return null;
    }

    // ---------- אישורים ----------

    Reply handlePending(String t) {
        if (!hasPending()) return null;
        boolean yes = Txt.YES.matcher(t).matches(), no = Txt.NO.matcher(t).matches();
        if (!yes && !no) {
            clearPending();
            return null; // בקשה חדשה מבטלת את ההמתנה
        }
        if (no) {
            clearPending();
            return new Reply("בוטל.");
        }
        return confirm();
    }

    /** אישור הפעולה שמחכה (גם מכפתור). */
    public synchronized Reply confirm() {
        if (pendingTool != null) {
            // קודם מנקים, ורק אז מפעילים: כלי שמבצע בקשה ("say") יכול לבקש אישור משלו (חיוג)
            java.util.function.Supplier<Reply> run = pendingTool;
            clearPending();
            Reply r = run.get();
            return r != null ? r : Reply.fail("הכלי לא החזיר תשובה.");
        }
        try {
            if (pendingCall != null) {
                return new Reply("מתקשר ל" + pendingCallName + "…").icon("call").act(Action.CALL, null, pendingCall);
            }
            if (pendingSmsNumber != null) {
                if (!env.canSms()) {
                    // אין הרשאה / אין טלפון: פותחים את אפליקציית ההודעות עם הטקסט מוכן
                    return new Reply("פותח את ההודעות לשליחה ל" + pendingSmsName + "…").icon("sms")
                            .act(Action.SMS_APP, null, pendingSmsNumber + "|" + pendingSmsText);
                }
                String err = env.sendSms(pendingSmsNumber, pendingSmsText);
                if (err != null) {
                    return Reply.fail("השליחה נכשלה: " + err)
                            .act(Action.SMS_APP, "לשלוח מאפליקציית ההודעות", pendingSmsNumber + "|" + pendingSmsText);
                }
                env.log("SMS נשלח ל" + pendingSmsName);
                return new Reply("ההודעה נשלחה ל" + pendingSmsName + ".").icon("sms");
            }
            if (pendingNotifKey != null) {
                String err = env.replyNotif(pendingNotifKey, pendingNotifText);
                if (err != null) return Reply.fail("לא הצלחתי לענות: " + err);
                return new Reply("התשובה נשלחה ל" + pendingNotifName + ".").icon("sms");
            }
            if (pendingClearNotes) {
                Notes.clear(env);
                return new Reply("הפתקים נמחקו (עותק אחרון נשמר לגיבוי).").icon("note");
            }
            if (pendingClearReminders) {
                Reminders.clear(env);
                return new Reply("כל התזכורות נמחקו.").icon("alarm");
            }
            if (pendingImportJson != null) return tools.confirmImport(pendingImportName, pendingImportJson);
            if (pendingRemoveTool != null) return tools.confirmRemove(pendingRemoveTool);
            if (pendingRule != null) return rules.confirm(pendingRule);
            if (pendingRemoveRule != 0) return rules.confirmRemove(pendingRemoveRule);
            if (pendingDeleteCmd != null) {
                Commands.remove(env, pendingDeleteCmd.id);
                return new Reply("הפקודה \"" + pendingDeleteCmd.name() + "\" נמחקה.").icon("commands");
            }
            return new Reply("אין פעולה שמחכה לאישור.");
        } finally {
            clearPending();
        }
    }

    public synchronized void cancelPending() {
        clearPending();
    }

    void clearPending() {
        pendingCall = pendingCallName = null;
        pendingSmsNumber = pendingSmsName = pendingSmsText = null;
        pendingNotifKey = pendingNotifName = pendingNotifText = null;
        pendingClearNotes = pendingClearReminders = false;
        pendingDeleteCmd = null;
        pendingTool = null;
        pendingImportName = pendingImportJson = pendingRemoveTool = null;
        pendingRule = null;
        pendingRemoveRule = 0;
        namingId = 0;
    }

    /** יש פעולה שמחכה לאישור (לכפתורי "כן" ישנים בשיחה). */
    public synchronized boolean pending() {
        return hasPending();
    }

    boolean hasPending() {
        return pendingCall != null || pendingSmsNumber != null || pendingNotifKey != null || pendingClearNotes
                || pendingClearReminders || pendingDeleteCmd != null || pendingTool != null || pendingImportJson != null
                || pendingRemoveTool != null || pendingRule != null || pendingRemoveRule != 0;
    }

    static Reply confirmCard(String question, String yes) {
        return new Reply(question).asking().act(Action.CONFIRM, yes, null, "check").act(Action.CANCEL, "לא", null, "close");
    }

    // ---------- מצב לממשק ----------

    /** האם לפתוח שוב את המיקרופון לבד אחרי התשובה (שאלת אישור, מצב רשימה, מצב מתן שם). */
    public synchronized boolean wantsListen() {
        return hasPending() || listItems != null || namingId != 0;
    }

    /** "המשך" כשיש ערך פתוח, או כל קלט במצב רשימה - מצטרף לכרטיס הקיים, בלי בועת בקשה. */
    /** קובץ כרטיסי כלים שנפתח עם העוזר (שיתוף / "פתח באמצעות"): בדיקה ושאלה אם להוסיף. */
    public synchronized Reply offerTools(String fileName, String json) {
        clearPending();
        try {
            return tools.offer(fileName, json);
        } catch (RuntimeException e) {
            env.log("ייבוא כלים: " + e);
            return Reply.fail("לא הצלחתי לקרוא את קובץ הכלים.");
        }
    }

    public synchronized boolean isContinue(String raw) {
        if (listItems != null) return true;
        return article != null && articlePos < article.paragraphs.size() && MORE.matcher(Txt.normalize(raw)).matches();
    }

    /** כותרת המצב הפעיל (רשימה/הכתבה) לפס העליון, או null. */
    public synchronized String mode() {
        return listItems != null ? plan.listCardTitle() : namingId != 0 ? "מתן שם לפקודה" : null;
    }

    /** תשובה למיקום שנמצא (פעולת LOCATE). loc = {רוחב, אורך, דיוק, זמן} או null. */
    public synchronized Reply located(double[] loc) {
        if (transit.waitingForLocation()) return transit.located(loc);
        return device.located(loc);
    }

    // ---------- עזרים ----------

    /** בקשת הרשאה מיד; אחרי האישור הבקשה נשלחת שוב לבד. */
    static Reply needPerm(String why, String retry, String... perms) {
        Reply r = new Reply(why).icon("lock");
        StringBuilder sb = new StringBuilder();
        for (String p : perms) sb.append(sb.length() > 0 ? "," : "").append(p);
        r.act(Action.PERMIT, null, sb + "|" + (retry == null ? "" : retry));
        return r;
    }

    static String stripL(String s) {
        s = s.trim();
        if (s.startsWith("ל-")) return s.substring(2).trim();
        return s;
    }

    /** מספר טלפון שהוכתב (ספרות או מילים) - רק אם כל הטקסט הוא מספר. null אחרת. */
    static String rawNumber(String s) {
        String q = s.trim().replaceFirst("^-", "").replaceFirst("^(ה|ל)?(מספר|טלפון)\\s+", "").trim();
        if (q.isEmpty()) return null;
        String[] w = q.split("\\s+");
        HebNum.Digits d = HebNum.digits(w, 0);
        if (d == null || d.words != w.length || d.digits.replace("+", "").length() < 3) return null;
        return d.digits;
    }

    static String unquote(String s) {
        return s.trim().replaceAll("^[\"'״׳]+|[\"'״׳]+$", "").trim();
    }

    /** "לא הבנתי" עם 2-3 הצעות לבקשות דומות (כפתורים). */
    Reply notUnderstood(String t) {
        List<String> near = suggestions(t);
        if (!near.isEmpty()) {
            lastFailed = t;
            lastFailedChoices = near;
            lastFailedAt = env.elapsed();
        }
        Reply r;
        if (near.isEmpty()) {
            r = Reply.fail("לא הבנתי את הבקשה. אפשר לנסות ניסוח אחר, או לומר \"עזרה\".");
        } else {
            r = Reply.fail("לא הבנתי את הבקשה. אולי התכוונת ל:\n• " + Txt.join(near, "\n• "));
            r.speech = "לא הבנתי. אולי התכוונת ל: " + Txt.join(near, ", או ");
            for (String s : near) r.act(Action.SAY, s, s);
        }
        r.icon = "help";
        if (!near.contains("עזרה")) r.act(Action.SAY, "עזרה", "עזרה", "help");
        r.title = "לא הבנתי";
        return r;
    }

    /**
     * 2-3 הצעות ל"לא הבנתי": תיקון לא בטוח של הבקשה, הכוונות שהמסווג מעריך ({@link NluFallback#suggestions}),
     * כישור שהבקשה דומה מאוד לדוגמה שלו ({@link Sim}), אחר כך מילים משותפות ({@link Suggest}) - גם לגרסה
     * המתוקנת של הבקשה - ובסוף כישורים בדמיון בינוני.
     */
    List<String> suggestions(String t) {
        List<String> cmdNames = Commands.allNames(Commands.load(env));
        List<Sim.Hit> hits = Sim.rank(t);
        List<String> out = new ArrayList<>();
        java.util.Set<String> names = knownNames();
        // תיקון לא בטוח שדומה לבקשה מוכרת - ההצעה הראשונה (אם יבחרו בה, תילמד)
        for (Fix.Candidate c : Fix.candidates(t, names, tools.words(), 6)) {
            if (c.sure) continue;
            List<Sim.Hit> ch = Sim.rank(c.text);
            if (!ch.isEmpty() && ch.get(0).score >= 0.5) {
                out.add(c.text);
                break;
            }
        }
        // הכוונות הסבירות לפי המסווג, בניסוח שהכללים מכירים ועם הפרטים מהבקשה ("תתקשר למשה")
        for (String s : nlu.suggestions(t)) if (!out.contains(s)) out.add(s);
        for (Sim.Hit h : hits) if (h.score >= 0.55 && h.skill.tap != null && !out.contains(h.skill.tap)) out.add(h.skill.tap);
        for (String s : Suggest.closest(t, 3, cmdNames)) if (!out.contains(s)) out.add(s);
        String fixed = Fix.correct(t, names);
        if (fixed != null) for (String s : Suggest.closest(fixed, 3, cmdNames)) if (!out.contains(s)) out.add(s);
        for (Sim.Hit h : hits) if (h.score >= 0.35 && h.skill.tap != null && !out.contains(h.skill.tap)) out.add(h.skill.tap);
        return out.size() > 3 ? new ArrayList<>(out.subList(0, 3)) : out;
    }

    Reply help() {
        Reply r = new Reply("אפשר לדבר או להקליד. דוגמאות:\n"
                + "• שעה ותאריך: \"מה השעה\", \"מה התאריך העברי\", \"מה פרשת השבוע\"\n"
                + "• זמני היום: \"מתי השקיעה\", \"סוף זמן קריאת שמע\", \"זמני היום\", \"מתי הדלקת נרות\", \"מתי יוצאת שבת\"\n"
                + "• חגים ולימוד: \"מתי חנוכה\", \"ספירת העומר\", \"מתי ראש חודש\", \"מה הדף היומי\", \"הרמב״ם היומי\", \"תהילים יומי\"\n"
                + "• אנשי קשר: \"מה המספר של משה\", \"תתקשר למשה\", \"שלח הודעה למשה שאני מאחר\", \"שלח בוואטסאפ לאבא שאני בדרך\"\n"
                + "• שיחות, הודעות והתראות: \"מי התקשר\", \"תחזור אליו\", \"יש לי הודעות חדשות\", \"מה ההתראות שלי\", \"תענה לו ש...\"\n"
                + "• שעון: \"תעיר אותי בשש וחצי\", \"טיימר לרבע שעה\", \"הפעל סטופר\"\n"
                + "• תזכורות: \"תזכיר לי בעוד רבע שעה...\", \"תזכיר לי מחר בשמונה...\", \"...עשר דקות לפני השקיעה\", \"כל יום בשמונה...\"\n"
                + "• פתקים ורשימות: \"רשום פתק...\", \"מה רשמתי\", \"תוסיף חלב לרשימת הקניות\", \"רשימה חדשה\", \"הכתבה\"\n"
                + "• יומן: \"מה יש לי היום\", \"תוסיף ליומן חתונה ביום שלישי בשמונה בערב\"\n"
                + "• אנציקלופדיה ומילון: \"מי היה הרמב״ם\", \"מה זה פוטוסינתזה\" ואז \"המשך\", \"מה פירוש המילה...\"\n"
                + "• חשבון והמרות: \"כמה זה 7 כפול 8\", \"15 אחוז מ-240\", \"כמה זה 5 מייל בקילומטרים\", \"כמה בגימטריה שלום\"\n"
                + "• טלפון: \"כמה סוללה\", \"הדלק פנס\", \"מצב שקט\", \"נא לא להפריע\", \"הגבר את הקול\", \"בהירות 50 אחוז\", \"הגדרות WiFi\", \"פתח את המצלמה\"\n"
                + "• מוזיקה: \"נגן\", \"עצור את המוזיקה\", \"השיר הבא\", \"מה מתנגן\"\n"
                + "• מסך: \"צילום מסך\", \"חזור אחורה\", \"מסך הבית\", \"נעל את המסך\", \"מה כתוב על המסך\"\n"
                + "• מצלמה והקלטה: \"צלם תמונה\", \"צלם סלפי\", \"תקליט\", \"השמע את ההקלטה האחרונה\"\n"
                + "• ניווט ומפה: \"נווט מתל אביב לירושלים\", \"נווט לכותל ברגל\", \"וייז הביתה\", \"נווט לחיפה עם מוביט\", \"מעכשיו תנווט עם וייז\", \"איפה תחנת הדלק הקרובה\", \"הראה את צפת במפה\"\n"
                + "• תחבורה ציבורית (דרך האפליקציה מובידוס): \"מתי האוטובוס הבא בתחנה 2186\", \"מתי מגיע 74\", \"איך מגיעים באוטובוס לכותל\", \"מה התחנה הקרובה\", \"לאן נוסע קו 74\", \"מתי האוטובוס האחרון של קו 71\"\n"
                + "• עוד: \"איפה אני\", \"מה העתקתי\", \"חזור על זה\", \"הפעל מצב לילה\", \"דבר לאט יותר\"\n"
                + "• סיכום יומי: \"בוקר טוב\" - תאריך, פרשה, חגים קרובים, זמנים, יומן וסוללה\n"
                + "• כינויים: \"תשמור את רחל כהן בתור אמא\" ואז \"תתקשר לאמא\"\n"
                + "• פקודות שלי: \"כשאני אומר רדיו תפתח את אפליקציית הרדיו\", \"הפקודות שלי\", \"הפעל מאקרו לילה\"\n"
                + "• כלים: קובץ כלים שנפתח עם העוזר מוסיף בקשות חדשות; \"הכלים שלי\"\n"
                + "• כללים: \"כשהטלפון מתחיל להיטען, אחרי חצי שעה תזכיר לי לנתק\", \"כשמגיעה הודעה מאמא תקריא אותה\", \"הכללים שלי\"\n"
                + "• חירום: \"חירום\" - הודעה עם המיקום לאיש הקשר שבהגדרות (רק באישור), וחיוג למד״א, משטרה וכבאות");
        r.title = "מה אפשר לבקש";
        r.icon = "help";
        r.speech = "אפשר לשאול על השעה, התאריך, פרשת השבוע, זמני היום והחגים. להתקשר ולשלוח הודעות, "
                + "לקבוע שעון מעורר, טיימר ותזכורות, לרשום פתקים ורשימות, לחשב, לשאול מי היה או מה זה, "
                + "ולשלוט בפנס, בצלצול, בעוצמה, במוזיקה ובמסך. לשאול מי התקשר, לקרוא הודעות והתראות, לצלם ולהקליט. "
                + "עם האפליקציה מובידוס אפשר לשאול מתי מגיע האוטובוס ואיך מגיעים בתחבורה ציבורית. "
                + "אפשר גם לומר בוקר טוב לסיכום יומי, ולהגדיר פקודות משלך. במצב חירום אומרים חירום.";
        r.act(Action.SAY, "מה השעה", "מה השעה").act(Action.SAY, "בוקר טוב", "בוקר טוב").act(Action.SAY, "זמני היום", "זמני היום");
        return r;
    }
}
