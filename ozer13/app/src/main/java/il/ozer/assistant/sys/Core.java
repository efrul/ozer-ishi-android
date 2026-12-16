package il.ozer.assistant.sys;

import android.content.Context;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import il.ozer.assistant.core.Action;
import il.ozer.assistant.core.Brain;
import il.ozer.assistant.core.Reply;
import il.ozer.assistant.core.Rules;
import il.ozer.assistant.voice.Recognizer;
import il.ozer.assistant.voice.Speaker;
import il.ozer.assistant.voice.Speech;
import il.ozer.assistant.voice.SystemRecognizer;

/**
 * הלב של התהליך: מחזיק את הבינה, ההכתבה, ההקראה וההיסטוריה מעבר למסכים (וסיבובי מסך).
 * הבקשות רצות בתהליכון "brain"; כל השאר - בתהליכון הראשי. המסכים נרשמים כ-{@link Listener}.
 */
public final class Core {
    public interface Listener {
        /** השיחה השתנתה: index = הפריט שנוסף/עודכן; -1 = הכול התחלף. */
        void onHistory(int index, boolean added);

        /** תשובה חדשה (גם המשך): המסך מבצע את הפעולות האוטומטיות שלה. */
        void onReply(Reply r, Entry e, boolean voice);

        /** חושב / מקריא השתנה. */
        void onState();

        /** לפתוח שוב את המיקרופון (העוזר שאל שאלה, מצב רשימה או הכתבה). */
        void onListenAgain();

        /** תשובה שהייתה אמורה להיות מוקראת, אבל עוצמת המדיה על אפס: להציע להגביר ולהקריא. */
        default void onSilent(String say) {
        }
    }

    /** תוכן הלוח האחרון שהמסך ראה (אנדרואיד 10+ מרשה לקרוא את הלוח רק כשהאפליקציה בחזית). */
    public static volatile String clip;

    private static Core inst;

    public static synchronized Core get(Context c) {
        if (inst == null) inst = new Core(c.getApplicationContext());
        return inst;
    }

    private static final int MAX_HISTORY = 300;

    public final Context app;
    public final AndroidEnv env;
    public final Brain brain;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "brain");
        t.setPriority(Thread.NORM_PRIORITY);
        return t;
    });
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Entry> history = new ArrayList<>();
    private final List<Listener> listeners = new ArrayList<>();
    private long nextId = 1;
    private int busy;
    private Speaker speaker;
    private Recognizer recognizer;
    private Speech speech;
    private int speechKind = -1;
    private boolean importing;
    private String askOnReturn;
    /** כותרת המצב הפעיל (רשימה / הכתבה / מתן שם) - מתעדכנת אחרי כל בקשה, כדי שהמסך לא יחכה לבינה. */
    private volatile String mode;
    private final Runnable saveTask = this::save;

    private Core(Context c) {
        app = c;
        env = new AndroidEnv(c);
        brain = new Brain(env);
        TinyModel.install(c);   // מודל דיקטה במקום המסווג הקטן, אם יובא ונבחר
        load();
        Macro.listen(c, this::macroReply);
        RuleRunner.listen(c);
    }

    // ---------- מאזינים ----------

    public void addListener(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    private Listener top() {
        return listeners.isEmpty() ? null : listeners.get(listeners.size() - 1);
    }

    private void changed(int index, boolean added) {
        for (Listener l : new ArrayList<>(listeners)) l.onHistory(index, added);
        main.removeCallbacks(saveTask);
        main.postDelayed(saveTask, 800);
    }

    private void state() {
        for (Listener l : new ArrayList<>(listeners)) l.onState();
    }

    // ---------- בקשות ----------

    public List<Entry> entries() {
        return history;
    }

    public boolean busy() {
        return busy > 0;
    }

    /** בקשה מהמשתמש (הקלדה, הכתבה או כפתור). */
    public void ask(String text, boolean voice) {
        ask(text, voice, null);
    }

    /** source - מאיפה הבקשה הגיעה, ליומן האבחון ({@link Diag}); null = "קול" או "הקלדה". */
    public void ask(String text, boolean voice, String source) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return;
        String src = source != null ? source : voice ? "קול" : "הקלדה";
        stopSpeaking();
        busy++;
        state();
        worker.execute(() -> {
            boolean cont = brain.isContinue(t);
            main.post(() -> {
                if (!cont) add(Entry.user(nextId++, t, voice));
            });
            Diag.Req d = Diag.begin(src, t, voice);
            Reply r = brain.handle(t);
            boolean want = brain.wantsListen();
            mode = brain.mode();
            Diag.done(d, r, mode);
            main.post(() -> {
                busy--;
                apply(r, voice, want);
            });
            Diag.record(app, d);
        });
    }

    /** הבקשה שוב, בלי בועת בקשה נוספת (אחרי שאושרה הרשאה). */
    public void retry(String text, boolean voice) {
        if (text == null || text.trim().isEmpty()) return;
        run(() -> brain.handle(text.trim()), voice, "שוב, אחרי הרשאה", text.trim());
    }

    /** כפתור "כן"/"שלח" של אישור. number - לחיוג אם האישור כבר לא בתוקף (כפתור ישן בשיחה). */
    public void confirm(boolean voice, String number) {
        run(() -> {
            if (number != null && !number.isEmpty() && !brain.pending())
                return new Reply("מתקשר…").icon("call").act(il.ozer.assistant.core.Action.CALL, null, number);
            return brain.confirm();
        }, voice, "כפתור אישור", "כן");
    }

    /** כפתור "ביטול"/"לא" של אישור. */
    public void cancel(boolean voice) {
        run(() -> {
            boolean had = brain.pending();
            brain.cancelPending();
            Reply r = new Reply(had ? "בוטל." : "אין מה לבטל.").icon("close");
            r.speech = had ? "בוטל" : "";
            return r;
        }, voice, "כפתור ביטול", "ביטול");
    }

    public void cancelPending() {
        worker.execute(() -> {
            brain.cancelPending();
            mode = brain.mode();
        });
    }

    /** המצב הפעיל לפס העליון, או null. */
    public String mode() {
        return mode;
    }

    /** קובץ כרטיסי כלים שנפתח עם העוזר: המוח בודק ושואל אם להוסיף ({@code Brain.offerTools}). מהתהליכון הראשי. */
    public void offerTools(String fileName, String json) {
        run(() -> brain.offerTools(fileName, json), false, "ייבוא כלים", fileName);
    }

    /** תשובות של כללים שפעלו בלי מסך ויש בהן פעולה שצריכה מסך: מזהה הכרטיס -> התשובה (עד הלחיצה על ההתראה). */
    private final Map<Long, Reply> waiting = new HashMap<>();

    /**
     * כלל אוטומציה פעל ({@link RuleRunner}): תשובה מהאירוע עצמו ("תקריא אותה") או הבקשה של הכלל - במוח של השיחה,
     * ונכנסת לשיחה כמו בקשה. מסך פתוח מקבל אותה כמו כל תשובה; בלי מסך - התראה, ופעולה שצריכה מסך (פתיחת אפליקציה,
     * ניווט) מתבצעת בלחיצה עליה. באמצע רשימה/הכתבה הבקשה רצה במוח נפרד, כדי שלא תיכנס לרשימה. מהתהליכון הראשי.
     */
    public void automation(Rules.Rule rule, String data) {
        worker.execute(() -> {
            Diag.Req d = Diag.begin("כלל " + rule.id, rule.action, false);
            d.note("אירוע: " + event(data));
            Reply direct = Rules.eventReply(rule, data);
            Reply r = direct != null ? direct : (brain.mode() == null ? brain : new Brain(env)).handle(rule.action);
            mode = brain.mode();
            Diag.done(d, r, mode);
            main.post(() -> {
                add(Entry.user(nextId++, "כלל " + rule.id + ": " + rule.action, false));
                boolean screen = top() != null;
                apply(r, false, false);
                if (screen) return;
                Entry e = lastReply();
                boolean auto = r.hasAuto() && e != null;
                if (auto) {
                    if (waiting.size() > 20) waiting.clear();
                    waiting.put(e.id, r);
                }
                Notify.rule(app, rule, r, auto ? e.id : 0);
            });
            Diag.record(app, d);
        });
    }

    /** האירוע שהפעיל כלל, ליומן: בלי גוף ההודעה (חבילה, אפליקציה, שולח). */
    private static String event(String data) {
        if (data == null || data.isEmpty()) return "-";
        String[] p = data.split("\n", 4);
        return p.length < 4 ? data.replace("\n", " · ") : p[0] + " · " + p[1] + " · " + p[2];
    }

    /** לחיצה על התראה של כלל: הפעולה שחיכתה למסך, ואם התהליך כבר התחלף - הבקשה של הכלל שוב. */
    public void runWaiting(long entryId, String request, Listener l) {
        Reply r = waiting.remove(entryId);
        Entry e = null;
        for (Entry x : history) if (x.id == entryId) e = x;
        if (r != null && e != null) l.onReply(r, e, false);
        else if (request != null && !request.isEmpty()) ask(request, false);
    }

    /** תשובה שנוצרה בממשק עצמו (הקלטה נשמרה, תמונה צולמה, הרשאה נדחתה) - נכנסת לשיחה כמו תשובה של העוזר. */
    public void post(Reply r) {
        apply(r, false, false);
    }

    /** הכפתורים של כרטיס שכבר טופל (אישור/ביטול) יורדים, כדי שלא ילחצו פעמיים. */
    public void consume(Entry e) {
        int i = history.indexOf(e);
        if (i < 0 || e.actions.isEmpty()) return;
        e.actions.clear();
        changed(i, false);
    }

    /** תשובה למיקום שנמצא (פעולת LOCATE). */
    public void located(double[] loc) {
        run(() -> brain.located(loc), locateVoice, "מיקום", "המיקום נמצא");
    }

    private interface Job {
        Reply run();
    }

    /** source ו-text - ליומן האבחון ({@link Diag}). */
    private void run(Job job, boolean voice, String source, String text) {
        busy++;
        state();
        worker.execute(() -> {
            Diag.Req d = Diag.begin(source, text, false);
            Reply r = job.run();
            boolean want = brain.wantsListen();
            mode = brain.mode();
            Diag.done(d, r, mode);
            main.post(() -> {
                busy--;
                apply(r, voice, want);
            });
            Diag.record(app, d);
        });
    }

    private void apply(Reply r, boolean voice, boolean wantsListen) {
        Entry e;
        Entry last = lastReply();
        if (r.append && last != null) {
            last.append(r);
            e = last;
            changed(history.indexOf(last), false);
        } else {
            e = Entry.reply(nextId++, r);
            add(e);
        }
        // חיפוש מיקום - כאן ולא במסך: גם כשאין מסך פתוח (חלון מהיר שנסגר), והתשובה תוקרא אם הבקשה הייתה בקול
        if (r.find(Action.LOCATE) != null) locate(voice);
        Listener l = top();
        if (l != null) l.onReply(r, e, voice);
        state();
        boolean again = wantsListen && voice && Prefs.on(app, Prefs.FOLLOW, true);
        String say = r.speakText();
        if ((shouldSpeak(voice) || r.aloud) && say != null && !say.isEmpty()) {
            if (muted()) {
                // מקריאים לתוך שקט: עדיף להגיד את זה פעם אחת ולהציע להגביר
                warnMuted(say);
                if (again) listenAgain();
            } else {
                speak(say, again);
            }
        } else if (again) {
            listenAgain();
        }
    }

    private long mutedWarned;

    /** עוצמת המדיה (הערוץ שבו ההקראה נשמעת) על אפס או מושתקת. */
    public boolean muted() {
        try {
            AudioManager am = app.getSystemService(AudioManager.class);
            return am != null && (am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 || am.isStreamMute(AudioManager.STREAM_MUSIC));
        } catch (Throwable t) {
            return false;
        }
    }

    private void warnMuted(String say) {
        long now = System.currentTimeMillis();
        // מי שהשתיק בכוונה לא יקבל את ההודעה בכל תשובה
        if (now - mutedWarned < 20 * 60 * 1000L) return;
        mutedWarned = now;
        Listener l = top();
        if (l != null) l.onSilent(say);
    }

    private Entry lastReply() {
        for (int i = history.size() - 1; i >= 0; i--) {
            Entry e = history.get(i);
            if (!e.isUser()) return e;
        }
        return null;
    }

    private void add(Entry e) {
        history.add(e);
        while (history.size() > MAX_HISTORY) history.remove(0);
        changed(history.size() - 1, true);
    }

    public void clear() {
        history.clear();
        changed(-1, false);
    }

    /** "שיחה חדשה": הכול נמחק חוץ מהתשובה שאישרה את זה. */
    public void clearExcept(Entry keep) {
        history.clear();
        if (keep != null) history.add(keep);
        changed(-1, false);
    }

    /** עותק של השיחה (לביטול ניקוי). */
    public List<Entry> snapshot() {
        return new ArrayList<>(history);
    }

    public void restore(List<Entry> old) {
        history.clear();
        history.addAll(old);
        changed(-1, false);
    }

    public void remove(Entry e) {
        int i = history.indexOf(e);
        if (i < 0) return;
        history.remove(i);
        changed(-1, false);
    }

    /** "מחק את הבקשה האחרונה": הבקשה הזו ותשובתה, וגם הבקשה שלפניה עם התשובות שלה. */
    public void removeLastExchange(Entry current) {
        int i = history.indexOf(current);
        if (i < 0) i = history.size() - 1;
        int users = 0;
        while (i >= 0 && users < 2) {
            if (history.get(i).isUser()) users++;
            history.remove(i);
            i--;
        }
        changed(-1, false);
    }

    /** בקשה שתישלח כשמסך השיחה יחזור לחזית (למשל "תן שם לפקודה החדשה" מההגדרות). */
    public void askOnReturn(String text) {
        askOnReturn = text;
    }

    public String takeAskOnReturn() {
        String t = askOnReturn;
        askOnReturn = null;
        return t;
    }

    // ---------- תשובות ממאקרו דרואיד ----------

    private void macroReply(String id, String text) {
        main.post(() -> {
            for (int i = history.size() - 1; i >= 0; i--) {
                Entry e = history.get(i);
                if (id.equals(e.waitId)) {
                    Reply r = new Reply(text == null ? "(עדיין לא הגיעה תשובה)" : text);
                    r.append = true;
                    r.sep = "\n\n";
                    e.append(r);
                    changed(i, false);
                    if (text != null && shouldSpeak(e.voice)) speak(text, false);
                    return;
                }
            }
        });
    }

    // ---------- הקראה ----------

    public Speaker speaker() {
        if (speaker == null) {
            speaker = new Speaker(app);
            speaker.setOnStateChanged(this::state);
        }
        speaker.setRate(rate());
        return speaker;
    }

    float rate() {
        try {
            return Math.max(0.5f, Math.min(2f, Float.parseFloat(Prefs.get(app, Prefs.RATE, "1"))));
        } catch (NumberFormatException e) {
            return 1f;
        }
    }

    public boolean shouldSpeak(boolean voice) {
        String m = Prefs.get(app, Prefs.SPEAK, "voice");
        return "always".equals(m) || "voice".equals(m) && voice;
    }

    public boolean speaking() {
        return speaker != null && speaker.speaking();
    }

    public void speak(String text, boolean thenListen) {
        speaker().say(text, ok -> {
            if (ok && thenListen) listenAgain();
        });
    }

    public void stopSpeaking() {
        if (speaker != null) speaker.stop();
    }

    private void listenAgain() {
        Listener l = top();
        if (l != null) l.onListenAgain();
    }

    // ---------- הכתבה ----------

    /** מנוע ההקשבה לפי ההגדרות (המובנה, אם יש מודל - ארוז או מיובא; אחרת של המערכת). */
    public Speech speech() {
        int kind = Prefs.num(app, Prefs.ENGINE, 0);
        boolean model = Recognizer.available(app);
        if (kind == 0 && !model) kind = 1;
        if (kind == 1 && !SystemRecognizer.available(app) && model) kind = 0;
        if (speech == null || kind != speechKind) {
            if (speech != null) speech.cancel();
            speech = kind == 0 ? recognizer() : new SystemRecognizer(app);
            speechKind = kind;
        }
        return speech;
    }

    public Recognizer recognizer() {
        if (recognizer == null) recognizer = new Recognizer(app);
        return recognizer;
    }

    /** טעינת המודלים מראש (כשהמסך נפתח), כדי שההקשבה והבקשה הראשונות יתחילו מיד. */
    public void preload() {
        TinyModel.preload();
        LlmModel.preload(app);
        if (importing) return;   // הקבצים מתחלפים; אחרי הייבוא נטען מחדש
        if (speech() instanceof Recognizer) ((Recognizer) speech).preload(null);
    }

    private boolean importingLlm;

    /** ייבוא מודל ההבנה מקובץ .litertlm - ברקע. then מקבל null כשהצליח, אחרת הסבר; בתהליכון הראשי. */
    public void importLlm(Uri uri, Consumer<String> then) {
        if (importingLlm) {
            then.accept("ייבוא קודם עוד לא הסתיים");
            return;
        }
        importingLlm = true;
        new Thread(() -> {
            String err;
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                err = in == null ? "לא הצלחתי לפתוח את הקובץ" : LlmModel.importFile(app, in);
            } catch (Throwable e) {
                err = "לא הצלחתי לקרוא את הקובץ (" + e.getMessage() + ")";
            }
            String result = err;
            main.post(() -> {
                importingLlm = false;
                if (result == null) LlmModel.preload(app);
                then.accept(result);
            });
        }, "llm-import").start();
    }

    public boolean importingLlm() {
        return importingLlm;
    }

    private boolean importingTiny;

    /** ייבוא מודל דיקטה מקובץ zip - ברקע. then מקבל null כשהצליח, אחרת הסבר; בתהליכון הראשי. */
    public void importTiny(Uri uri, Consumer<String> then) {
        if (importingTiny) {
            then.accept("ייבוא קודם עוד לא הסתיים");
            return;
        }
        importingTiny = true;
        new Thread(() -> {
            String err;
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                err = in == null ? "לא הצלחתי לפתוח את הקובץ" : TinyModel.importFile(app, in);
            } catch (Throwable e) {
                err = "לא הצלחתי לקרוא את הקובץ (" + e.getMessage() + ")";
            }
            String result = err;
            main.post(() -> {
                importingTiny = false;
                if (result == null) TinyModel.preload();
                then.accept(result);
            });
        }, "tiny-import").start();
    }

    public boolean importingTiny() {
        return importingTiny;
    }

    /** zip שנפתח עם העוזר: מודל דיקטה (true) או מודל ההכתבה - לפי הקבצים שבתוכו. ברקע; התשובה בתהליכון הראשי. */
    public void zipIsDicta(Uri uri, Consumer<Boolean> then) {
        new Thread(() -> {
            boolean dicta = false;
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                dicta = in != null && il.ozer.assistant.dicta.DictaFiles.looksLike(in);
            } catch (Throwable e) {
                // לא נקרא - שהייבוא הרגיל יסביר
            }
            boolean result = dicta;
            main.post(() -> then.accept(result));
        }, "zip-kind").start();
    }

    /** החלפת קובץ הכלים של העוזר (אחרי אישור בהגדרות), או חזרה לכלים המובנים (book = null). */
    public void setToolBook(il.ozer.assistant.core.ToolBook book) {
        if (book == null) il.ozer.assistant.core.ToolBook.reset(env);
        else il.ozer.assistant.core.ToolBook.install(env, book);
    }

    /** שחרור המודל מהזיכרון (גם באמצע הקשבה), לפני שמחליפים או מוחקים אותו. */
    private void dropModel() {
        if (recognizer != null) {
            recognizer.release();
            recognizer = null;
        }
        if (speechKind == 0) {
            speech = null;
            speechKind = -1;
        }
    }

    /**
     * ייבוא מודל ההכתבה מקובץ zip (מההגדרות, או קובץ שנפתח או שותף עם העוזר) - ברקע.
     * then מקבל null כשהצליח, אחרת הסבר; בתהליכון הראשי. מהתהליכון הראשי.
     */
    public void importModel(Uri uri, Consumer<String> then) {
        if (importing) {
            then.accept("ייבוא קודם עוד לא הסתיים");
            return;
        }
        importing = true;
        dropModel();
        new Thread(() -> {
            String err;
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                err = in == null ? "לא הצלחתי לפתוח את הקובץ" : Recognizer.importModel(app, in);
            } catch (Throwable e) {
                err = "לא הצלחתי לקרוא את הקובץ (" + e.getMessage() + ")";
            }
            String result = err;
            main.post(() -> {
                importing = false;
                if (result == null) {
                    // מי שייבא את המודל רוצה בו: ההקשבה עוברת למנוע המובנה, עם טעינה מחדש מהקבצים החדשים
                    // (מסך שנפתח בזמן הייבוא יכול היה לטעון את הקודמים)
                    Prefs.put(app, Prefs.ENGINE, "0");
                    dropModel();
                    preload();
                }
                then.accept(result);
            });
        }, "asr-import").start();
    }

    /** האם ייבוא של מודל ההכתבה רץ עכשיו. */
    public boolean importingModel() {
        return importing;
    }

    /** מחיקת המודל שיובא; אם אין מודל ארוז, ההקשבה חוזרת לזיהוי הדיבור של המערכת. */
    public void deleteModel() {
        dropModel();
        Recognizer.deleteImported(app);
    }

    /** זיכרון נמוך: שחרור המודל אם לא מקשיבים עכשיו. */
    public void trim() {
        TinyModel.release();
        LlmModel.release();
        if (recognizer != null && !recognizer.listening()) {
            recognizer.release();
            recognizer = null;
            if (speechKind == 0) {
                speech = null;
                speechKind = -1;
            }
        }
    }

    // ---------- מיקום ----------

    private CancellationSignal locating;

    /** האם הבקשה שחיכתה למיקום נאמרה בקול (אז גם התשובה אחרי המיקום מוקראת). */
    private boolean locateVoice;

    /** מיקום עכשווי (עד 20 שניות), ואז התשובה מהבינה. */
    public void locate(boolean voice) {
        locateVoice = voice;
        LocationManager lm = app.getSystemService(LocationManager.class);
        if (lm == null || !AndroidEnv.granted(app, AndroidEnv.LOCATION)) {
            located(null);
            return;
        }
        if (locating != null) locating.cancel();
        CancellationSignal cs = new CancellationSignal();
        locating = cs;
        boolean[] done = {false};
        Runnable timeout = () -> {
            if (done[0]) return;
            done[0] = true;
            cs.cancel();
            located(env.lastLocation());
        };
        main.postDelayed(timeout, 20000);
        try {
            String provider = Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER) ? LocationManager.FUSED_PROVIDER
                    : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : LocationManager.GPS_PROVIDER;
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(provider, cs, app.getMainExecutor(), loc -> {
                    if (done[0]) return;
                    done[0] = true;
                    main.removeCallbacks(timeout);
                    located(loc != null ? toArray(loc) : env.lastLocation());
                });
            } else {
                //noinspection deprecation
                lm.requestSingleUpdate(provider, new android.location.LocationListener() {
                    @Override
                    public void onLocationChanged(Location loc) {
                        if (done[0]) return;
                        done[0] = true;
                        main.removeCallbacks(timeout);
                        located(toArray(loc));
                    }

                    @Override
                    public void onProviderDisabled(String p) {
                    }

                    @Override
                    public void onProviderEnabled(String p) {
                    }

                    @Override
                    public void onStatusChanged(String p, int status, android.os.Bundle extras) {
                    }
                }, Looper.getMainLooper());
            }
        } catch (Throwable e) {
            Logs.w(app, "מיקום: " + e);
            main.removeCallbacks(timeout);
            if (!done[0]) {
                done[0] = true;
                located(env.lastLocation());
            }
        }
    }

    private static double[] toArray(Location l) {
        return new double[]{l.getLatitude(), l.getLongitude(), l.getAccuracy(), l.getTime()};
    }

    // ---------- שמירה ----------

    private File historyFile() {
        return new File(app.getFilesDir(), "history.json");
    }

    private void load() {
        try (FileInputStream in = new FileInputStream(historyFile())) {
            byte[] b = new byte[(int) historyFile().length()];
            int n = 0;
            while (n < b.length) {
                int k = in.read(b, n, b.length - n);
                if (k < 0) break;
                n += k;
            }
            JSONArray a = new JSONArray(new String(b, 0, n, StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Entry e = Entry.fromJson(o);
                history.add(e);
                nextId = Math.max(nextId, e.id + 1);
            }
        } catch (Throwable ignored) {
            // אין עדיין היסטוריה, או קובץ פגום - מתחילים שיחה חדשה
        }
    }

    private void save() {
        final String json;
        try {
            JSONArray a = new JSONArray();
            for (Entry e : history) a.put(e.toJson());
            json = a.toString();
        } catch (Throwable e) {
            return;
        }
        worker.execute(() -> {
            File f = historyFile(), tmp = new File(f.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(json.getBytes(StandardCharsets.UTF_8));
                out.getFD().sync();
            } catch (Throwable e) {
                return;
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.renameTo(f);
        });
    }
}
