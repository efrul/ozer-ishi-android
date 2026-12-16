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
    /** קובץ הכלים של העוזר ({@link ToolBook}) שמחכה לאישור ההחלפה. */
    String pendingBookJson;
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
    /** בתוך הרצה של חלק מבקשה כפולה ({@link #compound}) - חלק לא נחתך שוב. */
    int compoundDepth;
    /** החלקים של בקשה כפולה שעוד לא רצו, כי חלק קודם עצר בשאלה ("להתקשר לאמא?") - ירוצו אחרי התשובה. */
    List<String> compoundRest;
    long compoundRestAt;
    /** לבדיקות: בלי תיקון שגיאות ודמיון, כדי לבדוק את הכללים עצמם. */
    boolean noRescue;
    /** הבקשה האחרונה שלא הובנה וההצעות שניתנו לה - כדי ללמוד מהבחירה ({@link Learned}). */
    String lastFailed;
    List<String> lastFailedChoices;
    long lastFailedAt;
    /**
     * איזו שכבה שאחרי הכללים ענתה על הבקשה האחרונה ("" = הכללים עצמם): "learned", "fix", "sim", "nlu:כוונה:ביטחון",
     * "llm". ליומן האבחון ול"מבחן העוזר" (CorpusEval) - כדי לדעת מי ביצע פעולה שגויה.
     */
    public String via = "";
    /** השמות המוכרים לבקשה הנוכחית (אנשי קשר ואפליקציות נקראים פעם אחת לבקשה). */
    private java.util.Set<String> knownCache;

    // ---- הקשר קצר: שאלה שמחכה לתשובה, והבקשה האחרונה שנענתה ----
    /** כמה זמן שאלה של העוזר (או הבקשה הקודמת) עדיין "בתוקף" להמשך. */
    static final long CONTEXT_MS = 120_000;
    /** תבנית להשלמת התשובה לשאלה ששאלנו ("שלח הודעה לאמא %s"), סוג התשובה (text/time/duration/name) ומתי נשאלה. */
    String expectTemplate, expectKind;
    long expectAt;
    /** הבקשה האחרונה שנענתה בלי שגיאה (אחרי נרמול וניסוח), הסמל של התשובה, ומתי. */
    String ctxText, ctxIcon;
    long ctxAt;
    /** הבקשה הנוכחית כפי שהכללים ראו אותה (בזמן הטיפול). */
    private String curText;
    /** נמענים נוספים להודעה שמחכה לאישור ("וגם לאמא"): {מספר, שם}. */
    final List<String[]> pendingSmsMore = new ArrayList<>();

    /** העוזר שאל שאלה: התשובה הבאה (בלבד, ותוך שתי דקות) תושלם לתוך התבנית. */
    void expect(String template, String kind) {
        expectTemplate = template;
        expectKind = kind;
        expectAt = env.elapsed();
    }

    public Brain(Env env) {
        this.env = env;
        ToolBook.load(env); // קובץ הכלים: זה שיובא (אם תקין ולא ישן), אחרת המובנה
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
        via = "";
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
        curText = null;
        firstDone = false;
        llm.newTurn();
        try {
            r = handleInner(raw, t);
        } catch (RuntimeException e) {
            env.log("שגיאה בבקשה \"" + raw + "\": " + e);
            r = Reply.fail("משהו השתבש בטיפול בבקשה. אפשר לנסות שוב או בניסוח אחר.");
        }
        if (r == null) r = notUnderstood(t);
        if (!modal) r = compoundContinue(t, r);
        if (!modal && ALOUD.matcher(t).find()) r.aloud = true;
        if (!r.hasAuto() && !r.error && !r.append) lastReply = r;
        if (!modal && !r.error && curText != null) {
            ctxText = curText;
            ctxIcon = r.icon == null ? "" : r.icon;
            ctxAt = env.elapsed();
        } else if (r.error) {
            ctxText = null;
        }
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

    private static final String AGENDA_NOT = "^(תוסיף|הוסף|קבע|תקבע|מחק|תמחק|בטל|תבטל|הסר|תסיר|תזיז|הזז|דחה|תדחה|שנה|תשנה|צור|תיצור|תזמן|זמן|תכניס|הכנס"
            + "|שלח|תשלח|תזכיר|הזכר|עדכן|תעדכן|נקה|תנקה|תזמין|הזמן|תעביר|העבר|תקדים|הקדם|תרשום|רשום|תכתוב|כתוב|שים|תשים|אל )( .*)?$";
    private static final String AGENDA_ASK = "^(מה|מתי|איזה|אילו|איזו|יש|האם|כמה|תראה|הראה|הצג|תציג|תקריא|הקרא|תגיד|פתח|תפתח|תבדוק|בדוק)( .*)?$";

    /** המפתח של ההגדרה "קודם כללים ואז מודל" (0, ברירת המחדל) או "ישר מודל" (1). */
    public static final String MODEL_FIRST = "model_first";
    /** בבקשה הזאת (או בחלק הזה של בקשה כפולה) המודל כבר ניסה לפני הכללים. */
    private boolean firstDone;

    /**
     * "ישר מודל": מודל ההבנה שנבחר (דיקטה ו/או Gemma) מקבל את הבקשה לפני הכללים המובנים, ומה שהוא הבין רץ דרך
     * הכללים בניסוח שהם מכירים - כך שהאישורים ("להתקשר ל…?"), הספים וההצעה-בכפתור לפעולות שמשנות משהו נשארים.
     * לא כאן: מצב חירום, הפקודות והכלים של המשתמש, תשובה לשאלה שהעוזר שאל (כולם לפני), "אל ת…", בקשה כפולה
     * (מתפצלת קודם, וכל חלק מגיע לכאן לבד) והרצה חוזרת של ניסוח מתוקן. כשהמודל לא מבין - ממשיכים לכללים כרגיל.
     */
    private Reply modelFirst(String raw, String t) {
        if (firstDone || rescueDepth > 0 || nlu.busy() || llm.busy()) return null;
        if (!"1".equals(env.pref(MODEL_FIRST, "0"))) return null;
        if (DONT.matcher(t).find()) return null;
        if (compoundDepth == 0 && Compound.split(raw).size() > 1) return null;
        firstDone = true;
        if (il.ozer.assistant.nlu.Nlu.getScorer() != null) {
            Reply r = nlu.handle(raw, t, true);
            nlu.offered = null;
            if (r != null) return r;
        }
        Reply r = llm.handle(raw, t);
        if (r != null) via = "first:llm";
        return r;
    }

    /** סדר הכללים. פקודה שהיא בקשה לעוזר רצה דרך כאן שוב. */
    private static final Pattern PASTE_VERB = Pattern.compile("^(רשום|תרשום|תרשמי|רשמי|פתק|תכתוב|כתוב|שמור|תשמור|שלח|תשלח|שלחי|תשלחי|הודעה|תזכיר|תזכירי|הזכר|"
            + "הוסף|תוסיף|תוסיפי|תרגם|תרגמי|הכתבה|חפש|תחפש)( |$)");

    /** שלוש שורות ומעלה שלא נפתחות בבקשה לרשום, לשלוח או להזכיר: שואלים מה לעשות בטקסט, עם כפתור לשמירה כפתק. */
    private Reply pasted(String raw) {
        if (raw == null || raw.indexOf('\n') < 0) return null;
        List<String> lines = new ArrayList<>();
        for (String l : raw.split("\n")) if (!l.trim().isEmpty()) lines.add(l.trim());
        if (lines.size() < 3 || PASTE_VERB.matcher(Txt.normalize(lines.get(0))).find()) return null;
        String one = String.join(" / ", lines);
        if (one.length() > 500) one = one.substring(0, 500);
        return new Reply("טקסט שהודבק", "note", "זה נראה כמו טקסט של כמה שורות שהודבק, ולא בקשה. אפשר לשמור אותו כפתק, או לכתוב מה לעשות.")
                .act(Action.SAY, "לשמור כפתק", "רשום פתק " + one, "note");
    }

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
        // תשובה קצרה לשאלה שהעוזר שאל ("מה לכתוב בהודעה?" -> "שאני בדרך")
        if (expectTemplate != null) {
            String tpl = expectTemplate, kind = expectKind;
            boolean fresh = env.elapsed() - expectAt <= CONTEXT_MS;
            expectTemplate = expectKind = null;
            if (fresh && rescueDepth == 0) {
                Reply a = answerExpected(tpl, kind, raw, t);
                if (a != null) return a;
            }
        }

        Matcher m;
        // חירום - לפני הכול (גם לפני "עזרה" ולפני הפקודות של המשתמש)
        if (EMERGENCY.matcher(t).matches()) return comm.emergency();
        Reply mine = cmds.commands(t);
        if (mine != null) return mine;
        // טקסט של כמה שורות שהודבק (למשל תשובה שהועתקה) - לא בקשה: לא מנחשים ממנו תזכורת או שיחה
        if (rescueDepth == 0 && compoundDepth == 0 && (mine = pasted(raw)) != null) return mine;
        // כלים מקובץ שהמשתמש ייבא ואישר - כמו הפקודות שלו, לפני הכללים המובנים
        if ((mine = tools.manage(t)) != null) return mine;
        if ((mine = tools.handle(raw, t, false)) != null) return mine;
        // ההגדרה "ישר מודל": מודל ההבנה שנבחר מנסה לפני הכללים המובנים
        if ((mine = modelFirst(raw, t)) != null) return mine;
        // כללי אוטומציה ("כש...", "חצי שעה אחרי ש...") - לפני התזכורות, כי הפעולה עצמה יכולה להיות "תזכיר לי..."
        // "תדליק פנס ותזכיר לי בעוד עשר דקות לכבות אותו": ה"בעוד" שייך רק לחלק השני - לא לדחות את הכול
        if (compoundDepth == 0 && rescueDepth == 0 && t.contains("בעוד ")) {
            List<String> ps = Compound.split(raw);
            if (ps.size() > 1 && !ps.get(0).contains("בעוד ")) {
                Reply both = compound(raw);
                if (both != null) return both;
            }
        }
        if ((mine = rules.handle(t)) != null) return mine;
        // בקשה כפולה ("תדליק פנס ותזכיר לי...", "מה השעה וכמה סוללה") - החלקים רצים לפי הסדר
        if (compoundDepth == 0 && rescueDepth == 0) {
            Reply both = compound(raw);
            if (both != null) return both;
        }
        // ניסוחים נפוצים שהכללים לא מכירים (לשון נקבה, "תחבר אותי ל...", "מה קורה עם השעה") - לניסוח שהם מכירים
        // לפי מה שנאמר ממש: הנרמול כבר הופך "אתה יכול להתקשר" ל"תתקשר"
        Reply can = canDo(raw.replaceAll("[?!.,]", " ").replaceAll("\\s+", " ").trim());
        if (can != null) return can;
        String phrased = Phrasing.rewrite(t, this);
        if (!phrased.equals(t)) {
            t = phrased;
            raw = phrased;
        } else {
            // כללים שקוראים את הטקסט כמו שנאמר (רשימת קניות, פתק) - שיראו גם הם "תוסיף" ולא "הוסיפי"/"תוכלו להוסיף"
            raw = Txt.requestForm(raw);
        }
        if (curText == null) curText = t;
        // "אל תדליק פנס", "לא להתקשר לאמא": בקשה שלא לעשות - לא עושים (הכללים מחפשים את הפועל ולא רואים את ה"אל")
        if (rescueDepth == 0 && DONT.matcher(t).find()) return new Reply("בסדר, לא עושה כלום.");
        // בקשה שאין לעוזר כלי בשבילה וכלל אחר היה "גונב" אותה (שעון עולמי, אור בחדר, מייל) - תשובה כנה.
        // כלי של אפליקציה מותקנת שיודע לעשות את זה - קודם.
        if ((mine = NoSkill.early(t)) != null) {
            Reply tool = tools.handle(raw, t, true);
            return tool != null ? tool : mine;
        }
        // המשך של הבקשה הקודמת: "וגם ביצים", "בעצם לירושלים", "תכבה אותו", "ומחר?"
        if ((mine = followUp(t)) != null) return mine;
        if (t.matches("^(שלח|תשלח)( לי)?( הודעה| סמס| מסרון| הודעת טקסט)$")) {
            expect("שלח הודעה ל%s", "name");
            return new Reply("למי לשלוח? למשל: \"שלח הודעה לאבא שאני מאחר\".").asking().icon("sms");
        }
        if (t.matches("^(פתח|תפתח|הפעל|תפעיל)( לי)?( אפליקציה| את האפליקציה| אפליקציות| את אפליקציות| את האפליקציות)?$")) {
            expect("פתח את %s", "name");
            return new Reply("מה לפתוח? למשל: \"פתח את המצלמה\".").asking().icon("apps");
        }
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
        // יומן: "מה יש לי מחר", "מה ביומן", "הפגישות שלי". משפט ארוך שרק מזכיר פגישה או יומן, או בקשה לשנות ("תזיז את הפגישה") - לא
        if (t.matches(".*(מה יש לי|מה מתוכנן|מה בלוח).*")
                || t.matches(".*(לוח השנה|לוח שנה|יומן|אירועים|פגישות).*") && !t.matches(AGENDA_NOT)
                        && (t.split(" ").length <= 4 || t.matches(AGENDA_ASK))) {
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
        if ((m = Pattern.compile("^(מחק|בטל|תמחק|תמחוק|תבטל|הסר|תסיר|מחקי|בטלי|תמחקי|תבטלי)( לי)?( את)? (ה)?תזכורת(?:( מספר)?\\s+(.+))?$").matcher(t)).find()) {
            // בלי לומר איזו: אם יש אחת - היא; אם יש כמה - שואלים איזו
            return plan.deleteReminder(m.group(6) == null ? "" : m.group(6));
        }
        if (t.matches(".*תזכורות.*") && !t.contains("מחק") && !t.contains("בטל") && !t.contains("נקה")) return plan.listReminders();
        if (t.matches("^(מחק|בטל|תמחק|תבטל|נקה|תנקה) (את )?(כל )?(ה)?תזכורות$")) {
            if (Reminders.all(env).isEmpty()) return new Reply("אין תזכורות פתוחות.");
            pendingClearReminders = true;
            return confirmCard("למחוק את כל התזכורות?", "כן, למחוק");
        }

        if ((m = Pattern.compile("^(רשום|תרשום|תרשמי|רשמי|פתק|תכתוב|כתוב|שמור פתק|תשמור|רשום פתק|פתק חדש)( ש| לי(?= |$)| פתק|:)?\\s*(.+)$").matcher(t)).find()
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
        Reply brief = shortRequest(t);
        if (brief != null) return brief;
        // כלים של אפליקציות מותקנות - אחרי כל הכללים המובנים (אפליקציה לא "גונבת" בקשה מוכרת)
        Reply tool = tools.handle(raw, t, true);
        if (tool != null) return tool;
        // נושא שאין לעוזר מקור בשבילו (מזג אוויר, חדשות, הזמנות) - תשובה כנה, לפני הניחושים שבהמשך
        Reply none = NoSkill.late(t);
        if (none != null) return none;
        String q = KnowSkills.wikiQuery(t);
        if (q != null) return know.lookup(q, true);
        // שם של פקודה עם שגיאת הכתבה קטנה - כשאף כלל לא הבין, לפני ניחוש ערך מהמשפט כולו
        Reply near = cmds.fuzzyCommand(t);
        if (near != null) return near;
        // בתוך הרצה חוזרת של בקשה מתוקנת: לא לנחש ערך ולא לענות "לא הבנתי" - שהגרסה הבאה תנסה
        if (rescueDepth > 0) return null;
        Reply appt = appointment(t);
        if (appt != null) return appt;
        Reply saved = rescue(t);
        if (saved != null) return saved;
        // המסווג: כוונה ברורה בניסוח שהכללים לא מכירים -> אותה בקשה בניסוח שהם מכירים
        Reply understood = nlu.handle(raw, t);
        if (understood != null) return understood;
        Reply model = llm.handle(raw, t);
        if (model != null) {
            via = "llm";
            return model;
        }
        // המסווג זיהה כוונה אבל לא בטוח מספיק כדי לבצע פעולה: מציעים אותה בכפתור במקום לבצע
        if (nlu.offered != null) return offer(t, nlu.offered);
        Reply guess = know.lookup(t, false);
        if (guess != null) return guess;
        return notUnderstood(t);
    }

    /**
     * בקשה כפולה: מריצים את החלקים ({@link Compound#split}) לפי הסדר ומחזירים תשובה אחת. אם החלק הראשון לא
     * הובן - null, והבקשה כולה ממשיכה כרגיל כבקשה אחת (עוד לא בוצע כלום).
     */
    Reply compound(String raw) {
        List<String> parts = Compound.split(raw);
        if (parts.size() < 2) return null;
        // "אל תתקשר לאמא ותדליק פנס": לא ברור על מה חל ה"אל" - לא חותכים, והבקשה כולה לא מבוצעת
        if (DONT.matcher(Txt.normalize(raw)).find()) return null;
        compoundDepth++;
        try {
            return runParts(parts, null);
        } finally {
            compoundDepth--;
        }
    }

    /**
     * החלקים לפי הסדר. חלק ששואל ("להתקשר לאמא?", "מתי להזכיר?") עוצר את הרצף - השאר נשמרים ב-{@link #compoundRest}
     * ורצים אחרי התשובה. חלק שלא הובן לא מבוצע, והתשובה אומרת איזה. before = תשובה שכבר ניתנה (המשך אחרי שאלה).
     */
    private Reply runParts(List<String> parts, Reply before) {
        List<Reply> done = new ArrayList<>();
        if (before != null) done.add(before);
        List<String> missed = new ArrayList<>(), rest = null;
        for (int i = 0; i < parts.size(); i++) {
            String p = parts.get(i);
            String f = lastFailed;
            List<String> fc = lastFailedChoices;
            long fa = lastFailedAt;
            firstDone = false; // כל חלק הוא בקשה בפני עצמה גם ל"ישר מודל"
            Reply r = handleInner(p, Txt.normalize(p));
            if (r == null || r.error && "לא הבנתי".equals(r.title) || "התכוונת ל…?".equals(r.title)) {
                lastFailed = f;
                lastFailedChoices = fc;
                lastFailedAt = fa;
                if (i == 0 && before == null) return null;
                missed.add(p);
                continue;
            }
            done.add(r);
            // "תדליק פנס ואז תכבה אותו": החלק הבא יכול להתייחס למה שנעשה בחלק הזה
            if (!r.error) {
                ctxText = Txt.normalize(p);
                ctxIcon = r.icon == null ? "" : r.icon;
                ctxAt = env.elapsed();
            }
            if (r.ask || hasPending() || expectTemplate != null) {
                if (i + 1 < parts.size()) rest = new ArrayList<>(parts.subList(i + 1, parts.size()));
                break;
            }
        }
        Reply m = done.size() == 1 ? done.get(0) : merge(done);
        if (!missed.isEmpty()) {
            String what = "\"" + Txt.join(missed, "\", \"") + "\"";
            m.text = (m.text == null || m.text.isEmpty() ? "" : m.text + "\n") + "את החלק הזה לא הבנתי ולא ביצעתי: " + what;
            m.speech = m.speakText() + ". את החלק " + what + " לא הבנתי";
            for (String x : missed) m.act(Action.SAY, x, x);
        }
        if (rest != null) {
            compoundRest = rest;
            compoundRestAt = env.elapsed();
            m.text = (m.text == null || m.text.isEmpty() ? "" : m.text + "\n") + "אחר כך: " + Txt.join(rest, ", ");
        }
        return m;
    }

    /** אחרי תשובה לשאלה שעצרה בקשה כפולה: ממשיכים לחלקים שנשארו. ביטול עוצר גם אותם (ואומרים מה לא בוצע). */
    private Reply compoundContinue(String t, Reply r) {
        if (compoundRest == null) return r;
        if (env.elapsed() - compoundRestAt > CONTEXT_MS) {
            compoundRest = null;
            return r;
        }
        if (r.ask || hasPending() || expectTemplate != null) {
            compoundRestAt = env.elapsed();   // עוד שאלה באותו חלק ("מה לכתוב בהודעה?")
            return r;
        }
        List<String> rest = compoundRest;
        compoundRest = null;
        if (r.error || Txt.NO.matcher(t).matches()) {
            r.text = (r.text == null || r.text.isEmpty() ? "" : r.text + "\n") + "לא המשכתי ל: " + Txt.join(rest, ", ");
            for (String x : rest) r.act(Action.SAY, x, x);
            return r;
        }
        compoundDepth++;
        try {
            return runParts(rest, r);
        } finally {
            compoundDepth--;
        }
    }

    /** כמה תשובות בכרטיס אחד: הכותרת והסמל של הראשונה, הטקסטים זה אחר זה, כל הפעולות; שאלה - של האחרונה. */
    private static Reply merge(List<Reply> rs) {
        Reply first = rs.get(0), last = rs.get(rs.size() - 1);
        StringBuilder text = new StringBuilder(), speech = new StringBuilder();
        for (Reply r : rs) {
            StringBuilder line = new StringBuilder();
            for (String x : new String[]{r == first ? null : r.title, r.hero, r.text}) {
                if (x == null || x.trim().isEmpty()) continue;
                if (line.length() > 0) line.append(" - ");
                line.append(x);
            }
            if (line.length() > 0) text.append(text.length() > 0 ? "\n" : "").append(line);
            String sp = r.speakText();
            if (sp != null && !sp.trim().isEmpty()) speech.append(speech.length() > 0 ? ". " : "").append(sp);
        }
        Reply m = new Reply(first.title, first.icon, text.toString());
        m.speech = speech.toString();
        for (Reply r : rs) {
            m.actions.addAll(r.actions);
            m.choices.addAll(r.choices);
        }
        m.ask = last.ask;
        m.error = last.error && rs.size() == 1;
        m.style = last.style;
        return m;
    }

    /**
     * בקשות של מילה-שתיים שאף כלל לא תפס: ברכה, תודה, "תעצור" בלי לומר מה, שם של אפליקציה לבד, שם של איש קשר
     * לבד. שם של אפליקציה פותח אותה (פעולה שקל לבטל); שם של איש קשר רק שואל מה לעשות - לא מחייגים לבד.
     */
    Reply shortRequest(String t) {
        if (rescueDepth > 0 || t.isEmpty() || t.split(" ").length > 3) return null;
        if (GREETING.matcher(t).matches()) {
            return new Reply("שלום! אפשר לבקש למשל \"מה השעה\" או \"תתקשר לאמא\". לכל האפשרויות: \"עזרה\".").act(Action.SAY, "עזרה", "עזרה", "help");
        }
        if (THANKS.matcher(t).matches()) return new Reply("בשמחה.");
        if (STOP.matcher(t).matches()) {
            // מה שפועל עכשיו: סטופר, ואם אין - המוזיקה (השהיה לא מזיקה גם כשלא מתנגן כלום)
            String what = stopwatchStart != 0 ? "עצור סטופר" : "עצור את המוזיקה";
            return handleInner(what, what);
        }
        String[] svc = CommSkills.service(t);
        if (svc != null) return handleInner("תתקשר ל" + t, "תתקשר ל" + t);   // "משטרה" - שואל לפני החיוג
        if (comm.knows(t)) {
            Reply r = new Reply("מה לעשות עם " + t + "?").asking().icon("person");
            r.act(Action.SAY, "להתקשר", "תתקשר ל" + t, "call").act(Action.SAY, "לשלוח הודעה", "שלח הודעה ל" + t, "sms");
            expect("%s ל" + t, "text");
            return r;
        }
        if (device.findAppExact(t) != null) return device.openApp(t, false);
        return null;
    }

    /**
     * "התכוונת ל…?" - הצעה לבקשה שלא בטוח שהובנה, בכפתור. "כן" (או לחיצה) מריץ אותה, והבחירה נלמדת כמו
     * ב"לא הבנתי" ({@link #learnChoice}). לא מבצעים כלום עד אז.
     */
    Reply offer(String t, String first) {
        List<String> near = new ArrayList<>();
        near.add(first);
        for (String s : suggestions(t)) if (near.size() < 3 && !near.contains(s)) near.add(s);
        lastFailed = t;
        lastFailedChoices = near;
        lastFailedAt = env.elapsed();
        Reply r = new Reply("התכוונת ל…?", "help", "לא בטוח שהבנתי. אולי התכוונת ל:\n• " + Txt.join(near, "\n• "));
        r.speech = "לא בטוח שהבנתי. אולי התכוונת ל: " + Txt.join(near, ", או ");
        for (String s : near) r.act(Action.SAY, s, s);
        return r;
    }

    private static final String CAN_HEAD = "^(?:האם )?(?:אתה יכול|את יכולה|אתה יודע|את יודעת|אתה מסוגל|את מסוגלת|אפשר|ניתן|יש אפשרות|העוזר יכול|העוזר יודע) ";
    /** שאלה כללית על יכולת, בלי פרטים שאפשר לבצע: {מה נשאל, התשובה, דוגמה לכפתור}. */
    private static final String[][] CAN = {
            {"(?:לפתוח|להפעיל) (?:אפליקציות|אפליקציה|יישומים|יישומונים)", "כן. אומרים \"פתח את\" ואת שם האפליקציה.", "פתח את המצלמה"},
            {"(?:להתקשר|לחייג|להתקשר לאנשים|לחייג לאנשים|לעשות שיחות|לבצע שיחות)", "כן. אומרים למי להתקשר.", "תתקשר לאמא"},
            {"(?:לשלוח|לכתוב) (?:הודעות|הודעה|סמס|מסרונים|הודעות טקסט)", "כן. אומרים למי ומה לכתוב.", "שלח הודעה לאבא שאני בדרך"},
            {"(?:להזכיר(?: לי)?(?: דברים)?|לקבוע תזכורות|לקבוע תזכורת|לעשות תזכורות)", "כן. אומרים מתי ומה להזכיר.", "תזכיר לי בעוד עשר דקות לכבות את הגז"},
            {"(?:להעיר(?: אותי)?|לקבוע שעון מעורר|לכוון שעון מעורר)", "כן. אומרים מתי להעיר.", "תעיר אותי מחר בשבע"},
            {"(?:לנווט|לפתוח ניווט)", "כן. אומרים לאן, והעוזר פותח את אפליקציית הניווט.", "נווט הביתה"},
    };

    /** "אתה יכול לפתוח אפליקציות?": עונים על השאלה עם דוגמה, במקום לנסות לפתוח אפליקציה בשם "אפליקציות". */
    Reply canDo(String t) {
        if (!t.matches(CAN_HEAD + ".*") && !t.matches("^(איזה|אילו|איזו) אפליקציות (אתה יכול|את יכולה|אפשר) לפתוח$")) return null;
        for (String[] c : CAN) {
            if (!t.matches(CAN_HEAD + c[0] + "$") && !(c == CAN[0] && !t.matches(CAN_HEAD + ".*"))) continue;
            Reply r = new Reply(c[1] + " למשל: \"" + c[2] + "\".").icon("help");
            r.act(Action.SAY, c[2], c[2]).act(Action.SAY, "עזרה", "עזרה", "help");
            return r;
        }
        return null;
    }

    private static final Pattern APPT = Pattern.compile(
            "^(?:יש לי|יש לנו|קבעתי|קבעו לי|נקבע לי) ((?:תור|פגישה|בדיקה|ראיון|טיפול|אירוע|חתונה|שיעור|מבחן|טיסה)(?: .+)?)$");
    private static final String PART_OF_DAY = "(?: ב(?:בוקר|צהריים|צהרים|ערב|לילה))?";
    private static final Pattern APPT_WHEN = Pattern.compile(
            " ((?:מחר|מחרתיים|היום|הערב|הלילה|בשבת|בשבוע הבא|ביום (?:ראשון|שני|שלישי|רביעי|חמישי|שישי))" + PART_OF_DAY
                    + "(?: (?:בשעה |ב-?)\\S+(?: וחצי| ורבע)?" + PART_OF_DAY + ")?"
                    + "|(?:בשעה |ב-?)(?:\\d\\S*|אחת|שתיים|שלוש|ארבע|חמש|שש|שבע|שמונה|תשע|עשר|אחת עשרה|שתים עשרה)(?: וחצי| ורבע)?" + PART_OF_DAY + ")$");

    /**
     * "יש לי תור לרופא מחר בעשר": לא בקשה, אבל כנראה כדאי להזכיר. מציעים תזכורת בכפתור ("כן" מפעיל אותה) ולא
     * קובעים כלום לבד; בלי יום או שעה - התזכורת תשאל "מתי להזכיר?".
     */
    Reply appointment(String t) {
        Matcher m = APPT.matcher(t);
        if (!m.find() || Learned.get(env, t) != null) return null;
        String what = m.group(1), when = "";
        Matcher w = APPT_WHEN.matcher(what);
        if (w.find()) {
            when = w.group(1) + " ";
            what = what.substring(0, w.start());
        }
        String say = "תזכיר לי " + when + what;
        lastFailed = t;
        lastFailedChoices = new ArrayList<>(java.util.Collections.singletonList(say));
        lastFailedAt = env.elapsed();
        Reply r = new Reply("תזכורת?", "alarm", "להזכיר על " + what + (when.isEmpty() ? "" : " " + when.trim()) + "?");
        r.speech = "להזכיר על " + what + "?";
        r.act(Action.SAY, "כן, להזכיר", say, "alarm");
        return r;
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
                if (r != null) {
                    via = "learned";
                    return r;
                }
            }
            for (Fix.Candidate c : Fix.candidates(t, knownNames(), tools.words(), 12)) {
                if (!c.sure) continue;   // יוצע ב"אולי התכוונת ל..."
                // נשארו מילים לא מוכרות: כנראה משפט על משהו אחר ולא פקודה עם שגיאת הקלדה - לא מבצעים
                if (Fix.unknownWords(c.text, knownNames(), tools.words()) > 0) continue;
                // מחיקה או ביטול לא מבצעים על סמך ניחוש של מילה ("תמחק את רשימת המשימות" אינה "נקה את השיחה")
                if (UNDO_FIRST.matcher(c.text).find()) continue;
                Reply r = handleInner(c.text, c.text);
                if (r != null) {
                    env.log("תיקון: \"" + t + "\" -> \"" + c.text + "\"");
                    via = "fix";
                    return r;
                }
            }
            Sim.Hit h = Sim.direct(t);
            if (h != null) {
                Reply r = handleInner(h.skill.tap, h.skill.tap);
                if (r != null) {
                    env.log("דמיון: \"" + t + "\" -> " + h);
                    via = "sim";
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
        // ביטול שעון מעורר: אנדרואיד לא נותן לאפליקציה אחרת לבטל שעון - פותחים את הרשימה, ושם מכבים
        if (ALARM_OFF.matcher(t).matches()) {
            return new Reply("שעונים מעוררים", "alarm", "העוזר לא יכול לבטל שעון מעורר בעצמו. פותח את רשימת השעונים המעוררים - שם אפשר לכבות אותו.")
                    .act(Action.SHOW_ALARMS, null, null);
        }
        // גם טיימר רץ באפליקציית השעון, ורק שם אפשר לעצור אותו
        if (t.matches("^(בטל|תבטל|מחק|תמחק|כבה|תכבה|הסר|תסיר|תפסיק|הפסק|תעצור|עצור)( לי)? (את )?(כל )?(ה)?(טיימר|טיימרים)$")) {
            return new Reply("טיימר", "timer", "העוזר לא יכול לעצור טיימר בעצמו. פותח את אפליקציית השעון - שם אפשר לעצור אותו.")
                    .act(Action.SHOW_ALARMS, null, null);
        }
        if (t.matches("^(אילו|איזה|מה ה|הצג|תציג|תראה|הראה)( לי)?( את)? ?(ה)?(שעונים המעוררים|שעונים מעוררים|התראות השעון|השעונים)( שלי)?$")) {
            return new Reply("שעונים מעוררים", "alarm", "פותח את רשימת השעונים המעוררים").act(Action.SHOW_ALARMS, null, null);
        }
        if ((m = Pattern.compile("^(תפעיל |הפעל |תקבע |קבע |תכוון |כוון |תשים |שים )?(לי )?(טיימר)\\s*(של|למשך|ל-|ל)?\\s*(.*)$").matcher(t)).find()) {
            return plan.timer(m.group(5));
        }
        if ((m = Pattern.compile("^(שלח|תשלח|שלחי|תשלחי)((?: (?:הודעה|הודעת|את|סמס|מסרון|טקסט|הודעת טקסט))*)\\s+(ל-|אל |ל)(?!י( |$))\\s*(.+)$").matcher(t)).find()) {
            return comm.sms(m.group(5), raw);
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
        // תרגיל חשבון מלא ("1200 חלקי 3", "כמה זה 18 כפול 7") - לפני התחבורה, שרואה במספר לבד מספר קו
        String expr = calcExpr(t);
        if (expr.matches(".*\\d.*|.*(כפול|חלקי|ועוד|פחות|בחזקת|שורש|אחוז|פלוס|מינוס|לחלק|חילוק).*") && Calc.isMath(expr)) return know.calc(expr);
        // תחבורה ציבורית (מובידוס): לפני הכללים הרחבים של תאריכים וניווט; המסווג מחליט, ורק עם עוגן במשפט
        // "תחנה את האוטו" הוא פועל (להחנות), לא תחנת אוטובוס
        if (!t.matches("^(תחנה|תחני|תחנו|החנה|להחנות) (לי )?את .*") && (r = transit.handle(t, raw)) != null) return r;
        if ((r = moreTools(t)) != null) return r;
        if ((r = device.controls(t, raw)) != null) return r;
        // לוח עברי: עומר, ראש חודש, חגים
        Holidays.Holiday hol = Holidays.find(t);
        if (hol == null && t.matches(".*(ספירת העומר|לעומר|בעומר|העומר).*")) return time.omer();
        if (t.contains("ראש חודש")) return time.roshChodesh();
        if (hol != null && t.matches(".*(מתי|כמה ימים|כמה זמן|עוד כמה|באיזה תאריך|באיזה יום|תאריך|יחול|חל).*")) return time.holiday(hol);
        if ((r = time.zmanim(t)) != null) return r;
        if (!calcExpr(t).equals(t)) {
            Reply c = know.calc(calcExpr(t));
            if (c != null) return c;
        }
        if (t.matches("^[\\d(\\-].*")) {
            Reply c = know.calc(t);
            if (c != null) return c;
        }
        return null;
    }

    /** התרגיל בלי המילים שמסביב: "תחשב כמה זה 100 חלקי 5" ו"15 כפול 4 כמה זה" -> התרגיל לבד. */
    private static String calcExpr(String t) {
        return t.replaceFirst("^(" + CALC_ASK + ")\\s+", "").replaceFirst("^(כמה זה יוצא|כמה זה|כמה יוצא|כמה)\\s+(?=.*\\d)", "")
                .replaceFirst("(?<=\\d)\\s+(כמה זה|זה כמה|כמה יוצא|כמה זה יוצא|שווה כמה)$", "");
    }

    private static final String CALC_ASK = "כמה זה יוצא|כמה זה|כמה יוצא|כמה הם|כמה|תחשב לי|תחשב|חשב לי|חשב|תחשבי|חשבי|מה התוצאה של|מה זה|מה יוצא|מה";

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
        // "קבע פגישה עם דני מחר בעשר" - גם בלי המילה "יומן"
        if ((m = Pattern.compile("^(קבע|תקבע|תוסיף|הוסף|צור|תיצור|תזמן|זמן|תכניס|הכנס)( לי)? ((?:פגישה|אירוע|ישיבה|תור|פגישת|ישיבת) .+)$").matcher(t)).find()) {
            return plan.calendarEvent(m.group(3).replaceFirst("^אירוע\\s+", ""));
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

    private static final Pattern DAY_WORD = Pattern.compile(
            "(?<![א-ת])(היום|מחרתיים|מחר|אתמול|השבוע|בשבוע הבא|שבוע הבא|ביום (?:ראשון|שני|שלישי|רביעי|חמישי|שישי)|בשבת)(?![א-ת])");

    /** תשובה קצרה לשאלה שהעוזר שאל: משלימים אותה לתוך הבקשה המלאה. null = זו לא תשובה (מטפלים בה כבקשה חדשה). */
    private Reply answerExpected(String tpl, String kind, String raw, String t) {
        if (Txt.NO.matcher(t).matches() || t.matches("^(לא משנה|עזוב|ביטול|בטל|די)$")) return new Reply("בוטל.");
        String ans = raw.trim().replaceAll("[?!.]+$", "").trim();
        if (ans.isEmpty()) return null;
        if (kind.equals("text")) {
            // "מה השעה" באמצע - בקשה חדשה, לא תוכן ההודעה. תשובה שמתחילה ב"ש" ("שאני בדרך") היא תמיד התוכן
            if (!t.startsWith("ש")) {
                rescueDepth++;
                Reply alone;
                try {
                    alone = handleInner(raw, t);
                } finally {
                    rescueDepth--;
                }
                if (alone != null && !alone.error) return alone;
                expectTemplate = null;
            }
            return handleInner(String.format(tpl, ans), Txt.normalize(String.format(tpl, ans)));
        }
        List<String> tries = new ArrayList<>();
        String bare = t.replaceFirst("^(ל-|אל |ל(?=[א-ת]{2}))", "");
        if (kind.equals("name") || kind.equals("duration")) tries.add(bare);
        tries.add(t);
        if (kind.equals("time") && !t.matches("^(ב|ל|עוד|מחר|היום|כל).*")) tries.add("ב" + t);
        for (String a : tries) {
            String full = String.format(tpl, a);
            Reply r = handleInner(full, Txt.normalize(full));
            // אותה שאלה שוב = התשובה לא הובנה כזמן/שם; ממשיכים כאילו זו בקשה חדשה
            boolean again = tpl.equals(expectTemplate);
            if (r != null && !r.error && !again) {
                curText = Txt.normalize(full);
                return r;
            }
            if (again) expectTemplate = expectKind = null;
        }
        return null;
    }

    /** המשך קצר של הבקשה הקודמת (שתי דקות אחורה). null = זה לא המשך. */
    private Reply followUp(String t) {
        if (ctxText == null || rescueDepth > 0 || env.elapsed() - ctxAt > CONTEXT_MS) return null;
        String prev = ctxText, icon = ctxIcon == null ? "" : ctxIcon;
        Matcher m;
        String next = null;
        // "וגם ביצים" אחרי הוספה לרשימת הקניות
        if (icon.equals("cart") && prev.matches("^(תוסיף|הוסף|תכניס|הכנס|תרשום|רשום|שים|תשים) .*")
                && (m = Pattern.compile("^(?:וגם|ועוד|גם|ו-?)\\s*(?=\\S)(.+)$").matcher(t)).find()) {
            next = "תוסיף " + m.group(1) + " לרשימת הקניות";
        }
        // "בעצם לירושלים" אחרי ניווט
        else if (icon.equals("navigation") && (m = Pattern.compile("^(?:בעצם|לא|לא לא|סליחה|התכוונתי|בעצם לא)(?: רק)? (?:ל-?|אל )(?=\\S)(.+)$").matcher(t)).find()) {
            next = "נווט ל" + m.group(1);
        }
        // "תכבה אותו" / "תבטל אותו" - לפי מה שנעשה הרגע
        else if (t.matches("^(כבה|תכבה|סגור|תסגור|הפסק|תפסיק|עצור|תעצור|בטל|תבטל|מחק|תמחק) (אותו|אותה|את זה)$")) {
            if (icon.equals("flashlight")) next = "כבה פנס";
            else if (icon.equals("timer")) next = "בטל טיימר";
            else if (icon.equals("music") || icon.equals("play")) next = "עצור את המוזיקה";
            else if (icon.equals("alarm") && prev.matches("^(תזכיר|הזכר|תזכורת).*")) next = "מחק תזכורת האחרונה";
            else if (icon.equals("note")) next = "מחק את הפתק האחרון";
        } else if (t.matches("^(הדלק|תדליק|הפעל|תפעיל) (אותו|אותה)( שוב)?$") && icon.equals("flashlight")) {
            next = "הדלק פנס";
        }
        // "תמחק" / "בטל" לבד, מיד אחרי תזכורת שנקבעה (היא) או אחרי רשימת התזכורות (אחת - היא; כמה - שואלים איזו)
        else if (icon.equals("alarm") && t.matches("^(מחק|תמחק|תמחוק|בטל|תבטל|מחקי|תמחקי|בטלי|תבטלי)$")
                && prev.matches("^(תזכיר|הזכר|תזכורת|תזכירי).*|.*תזכורות.*")) {
            next = prev.contains("תזכורות") ? "מחק תזכורת" : "מחק תזכורת האחרונה";
        }
        // "תמחק את 2" / "מחק הכל" אחרי רשימת התזכורות
        else if (icon.equals("alarm") && prev.contains("תזכורות")
                && (m = Pattern.compile("^(?:מחק|תמחק|תמחוק|בטל|תבטל|הסר|תסיר)(?: את)?(?: מספר)? (\\d{1,2}|אחת|אחד|שתיים|שניים|שלוש|ארבע|חמש|שש|שבע|שמונה|תשע|עשר|הראשונה|האחרונה)$").matcher(t)).find()) {
            next = "מחק תזכורת " + m.group(1);
        } else if (icon.equals("alarm") && prev.contains("תזכורות")
                && t.matches("^(מחק|תמחק|תמחוק|בטל|תבטל|נקה|תנקה)( את)? (הכל|הכול|כולן|כולם|כל הרשימה)$")) {
            next = "מחק את כל התזכורות";
        }
        // "ומחר?" / "ובשבוע הבא?" אחרי שאלה - אותה שאלה ליום אחר
        else if ((m = Pattern.compile("^ו?-?(?:מה )?(?:עם |לגבי |ב|ל)?(מחר|מחרתיים|היום|אתמול|שבוע הבא|השבוע|יום (?:ראשון|שני|שלישי|רביעי|חמישי|שישי)|שבת)$").matcher(t)).find()
                && prev.matches("^(מה|מתי|איזה|איזו|אילו|כמה|יש|האם|באיזו|באיזה|זמני) .*")) {
            String day = m.group(1);
            if (day.equals("שבוע הבא")) day = "בשבוע הבא";
            else if (day.startsWith("יום ")) day = "ב" + day;
            else if (day.equals("שבת")) day = "בשבת";
            Matcher d = DAY_WORD.matcher(prev);
            next = d.find() ? d.replaceFirst(day) : prev + " " + day;
        }
        if (next == null) return null;
        String saved = ctxText;
        ctxText = null; // בלי המשך-של-המשך בתוך אותה בקשה
        Reply r = handleInner(next, Txt.normalize(next));
        ctxText = saved;
        if (r == null || r.error) return null;
        curText = Txt.normalize(next);
        return r;
    }

    Reply handlePending(String t) {
        if (!hasPending()) return null;
        Matcher re;
        // "לא, לרחל" / "בעצם לרחל" - אותה בקשה, לאיש קשר אחר
        if ((pendingCall != null || pendingSmsNumber != null)
                && (re = Pattern.compile("^(?:לא|בעצם|לא לא|סליחה|התכוונתי|בעצם לא)(?: רק)? (?:ל-?|אל )(?=\\S)(.+)$").matcher(t)).find()
                && comm.knows(re.group(1))) {
            String name = re.group(1), text = pendingSmsText;
            boolean call = pendingCall != null;
            clearPending();
            return call ? comm.call(name, "תתקשר ל" + name) : comm.sms(name + " " + text, "שלח הודעה ל" + name + " " + text);
        }
        // "וגם לאמא" - נמען נוסף לאותה הודעה (נשלחת לכולם רק אחרי אישור)
        if (pendingSmsNumber != null && (re = Pattern.compile("^(?:וגם|גם|ו)\\s*(?:ל-?|אל )(?=\\S)(.+)$").matcher(t)).find()) {
            Reply more = comm.addRecipient(re.group(1));
            if (more != null) return more;
        }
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
                    return new Reply("פותח את ההודעות לשליחה ל" + pendingSmsName + "…"
                            + (pendingSmsMore.isEmpty() ? "" : "\nלשאר הנמענים צריך לשלוח בנפרד.")).icon("sms")
                            .act(Action.SMS_APP, null, pendingSmsNumber + "|" + pendingSmsText);
                }
                String err = env.sendSms(pendingSmsNumber, pendingSmsText);
                if (err != null) {
                    return Reply.fail("השליחה נכשלה: " + err)
                            .act(Action.SMS_APP, "לשלוח מאפליקציית ההודעות", pendingSmsNumber + "|" + pendingSmsText);
                }
                env.log("SMS נשלח ל" + pendingSmsName);
                List<String> sentTo = new ArrayList<>(), failed = new ArrayList<>();
                sentTo.add(pendingSmsName);
                for (String[] more : pendingSmsMore) {
                    if (env.sendSms(more[0], pendingSmsText) == null) sentTo.add(more[1]);
                    else failed.add(more[1]);
                }
                Reply sent = new Reply("ההודעה נשלחה " + Txt.toList(sentTo) + "."
                        + (failed.isEmpty() ? "" : "\nלא הצלחתי לשלוח " + Txt.toList(failed) + ".")).icon("sms");
                return sent;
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
            if (pendingBookJson != null) return tools.confirmBook(pendingBookJson);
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
        pendingSmsMore.clear();
        pendingNotifKey = pendingNotifName = pendingNotifText = null;
        pendingClearNotes = pendingClearReminders = false;
        pendingDeleteCmd = null;
        pendingTool = null;
        pendingImportName = pendingImportJson = pendingRemoveTool = pendingBookJson = null;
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
                || pendingClearReminders || pendingDeleteCmd != null || pendingTool != null || pendingImportJson != null || pendingBookJson != null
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

    private static final Pattern ALARM_OFF = Pattern.compile("^(בטל|תבטל|מחק|תמחק|כבה|תכבה|הסר|תסיר|תפסיק|הפסק|תעצור|עצור)( לי)? (את )?(כל )?(ה)?"
            + "(שעון המעורר|שעון מעורר|שעונים המעוררים|שעונים מעוררים|השכמה|השכמות|התראה (של |ל-?|ב-?)(?=\\S).+)( שלי| של (?=\\S).+| ל-?(?=\\S).+| ב-?(?=\\S).+)?$");
    private static final Pattern GREETING = Pattern.compile("^(שלום|היי|הי|אהלן|הלו|שלום לך|שלום עוזר|היי עוזר|מה נשמע|מה שלומך|מה קורה|מה המצב|מה העניינים)$");
    private static final Pattern THANKS = Pattern.compile("^(תודה|תודה רבה|תודה לך|תודה רבה לך|יפה|מעולה|מצוין|כל הכבוד|אחלה|יופי|סבבה)$");
    private static final Pattern STOP = Pattern.compile("^(תעצור|עצור|תפסיק|הפסק|סטופ|תעצור את זה|תפסיק את זה|עצור את זה)$");
    private static final Pattern UNDO_FIRST = Pattern.compile("^(מחק|תמחק|תמחוק|בטל|תבטל|הסר|תסיר|נקה|תנקה|אפס|תאפס) ");
    /** בקשה שלא לעשות משהו. "אל תשכח..." היא תזכורת, ו"אל תפריע" / "לא להפריע" - מצב נא לא להפריע. */
    private static final Pattern DONT = Pattern.compile("^(אל (?!תשכח|תשכחי|תיתן לי לשכוח|תתן לי לשכוח|תפריע)ת[א-ת]{2,}|לא (?!להפריע|לשכוח)ל[א-ת]{3,})( |$)");
    private static final Pattern NEGATED = Pattern.compile("^(אל(?! תשכח| תיתן לי לשכוח| תתן לי לשכוח)|לא|בלי|אסור) ");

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
        // "אל תעיר אותי", "לא להתקשר": לא מציעים את ההפך ממה שנאמר
        if (NEGATED.matcher(t).find()) return new ArrayList<>();
        List<String> cmdNames = Commands.allNames(Commands.load(env));
        List<Sim.Hit> hits = Sim.rank(t);
        List<String> out = new ArrayList<>();
        java.util.Set<String> names = knownNames();
        // תיקון לא בטוח שדומה לבקשה מוכרת - ההצעה הראשונה (אם יבחרו בה, תילמד)
        for (Fix.Candidate c : Fix.candidates(t, names, tools.words(), 6)) {
            if (c.sure && Fix.unknownWords(c.text, names, tools.words()) == 0) continue;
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
        // דמיון בינוני: מתחת ל-0.45 ההצעות כבר לא קשורות לבקשה ("איזה שיר" -> "מה הדף היומי")
        for (Sim.Hit h : hits) if (h.score >= 0.45 && h.skill.tap != null && !out.contains(h.skill.tap)) out.add(h.skill.tap);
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
