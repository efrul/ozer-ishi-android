package il.ozer.assistant.sys;

import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.SpeechRecognizer;

import androidx.core.app.NotificationManagerCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

import il.ozer.assistant.BuildConfig;
import il.ozer.assistant.core.Action;
import il.ozer.assistant.core.Env;
import il.ozer.assistant.core.Reply;
import il.ozer.assistant.core.Txt;
import il.ozer.assistant.nlu.Nlu;
import il.ozer.assistant.nlu.Parse;
import il.ozer.assistant.voice.Recognizer;
import il.ozer.assistant.voice.SystemRecognizer;
import kotlin.Pair;

/**
 * יומן אבחון, ו"ייצוא יומן" בהגדרות. לכל בקשה נשמרים ב-files/trace.jsonl (עד כ-1MB, והקודם ב-trace.old.jsonl):
 * מאיפה הגיעה (קול, הקלדה, צ'יפ, כלל...), מה נשמע בהכתבה (כל החלופות והביטחון), כמה זמן לקח, מה המסווג חשב,
 * מה נרשם ביומן הפנימי בזמן הטיפול, מאיפה במוח באה התשובה ({@link Reply#origin}), התשובה והפעולות. קריסות -
 * ב-crash.txt. הייצוא מרכיב מכל אלה, מההגדרות, מההרשאות, מקובצי הנתונים ומ-logcat של התהליך קובץ טקסט אחד
 * ב-files/shared, לשיתוף. שום דבר לא יוצא מהטלפון בלי שהמשתמש שיתף.
 */
public final class Diag {
    private Diag() {
    }

    private static final long MAX_TRACE = 1024 * 1024;
    private static final long MAX_CRASH = 128 * 1024;
    private static final long MAX_DUMP = 256 * 1024;
    private static final long MAX_LOGCAT = 1536 * 1024;
    /** קבצים שהייצוא מציג בפרק משלהם (או שאין טעם להציג את התוכן שלהם). */
    private static final List<String> OWN = Arrays.asList("history.json", "history.json.tmp", "trace.jsonl",
            "trace.old.jsonl", "log.txt", "log.old.txt", "crash.txt", "crash.old.txt");
    private static final ThreadLocal<List<String>> NOTES = new ThreadLocal<>();

    // ---------- קריסות ----------

    /** קריסה נרשמת ב-crash.txt לפני שהתהליך נסגר (מ-{@code App.onCreate}). */
    public static void install(Context c) {
        final Context app = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((th, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                append(new File(app.getFilesDir(), "crash.txt"), MAX_CRASH, stamp(System.currentTimeMillis())
                        + " קריסה בתהליכון " + th.getName() + " (גרסה " + BuildConfig.VERSION_NAME + ")\n" + sw + "\n");
            } catch (Throwable ignored) {
            }
            if (prev != null) {
                prev.uncaughtException(th, e);
            } else {
                android.os.Process.killProcess(android.os.Process.myPid());
                System.exit(10);
            }
        });
    }

    // ---------- הכתבה ----------

    private static String asrEngine, asrExtra;
    private static List<String> asrAlts;
    private static float[] asrConf;
    private static long asrAt;

    /**
     * תוצאת הכתבה: המנוע, כל החלופות (הראשונה היא מה שנשלח לעוזר), הביטחון אם המנוע נתן, ופרטים נוספים
     * (זמני פענוח). נצמדת לבקשה הקולית הבאה ב-30 השניות הקרובות.
     */
    public static synchronized void heard(String engine, List<String> alts, float[] conf, String extra) {
        asrEngine = engine;
        asrAlts = alts == null ? new ArrayList<>() : new ArrayList<>(alts);
        asrConf = conf;
        asrExtra = extra;
        asrAt = SystemClock.elapsedRealtime();
    }

    private static synchronized JSONObject takeHeard() throws JSONException {
        if (asrAlts == null || SystemClock.elapsedRealtime() - asrAt > 30000) return null;
        JSONObject o = new JSONObject();
        put(o, "engine", asrEngine);
        JSONArray a = new JSONArray();
        for (int i = 0; i < asrAlts.size(); i++) {
            JSONObject x = new JSONObject().put("t", asrAlts.get(i));
            if (asrConf != null && i < asrConf.length && asrConf[i] >= 0 && !Float.isNaN(asrConf[i])) {
                x.put("c", Math.round(asrConf[i] * 100) / 100.0);
            }
            a.put(x);
        }
        o.put("alts", a);
        put(o, "extra", asrExtra);
        asrAlts = null;
        return o;
    }

    // ---------- בקשות ----------

    /** בקשה בטיפול, בתהליכון המוח: מ-{@link #begin} עד {@link #done}, ואז {@link #record}. */
    public static final class Req {
        final String source, text;
        final boolean voice;
        final long at = System.currentTimeMillis(), start = SystemClock.elapsedRealtime();
        final List<String> notes = new ArrayList<>();
        long ms;
        Reply reply;
        String mode;

        Req(String source, String text, boolean voice) {
            this.source = source;
            this.text = text;
            this.voice = voice;
        }

        /** פרט על הבקשה שלא מגיע מהמוח (למשל האירוע שהפעיל כלל). */
        public void note(String s) {
            if (notes.size() < 50) notes.add(s);
        }
    }

    public static Req begin(String source, String text, boolean voice) {
        Req q = new Req(source, text, voice);
        NOTES.set(q.notes);
        return q;
    }

    /** התשובה מוכנה: עוצרים את השעון ואת האיסוף מהיומן הפנימי. */
    public static void done(Req q, Reply r, String mode) {
        q.ms = SystemClock.elapsedRealtime() - q.start;
        q.reply = r;
        q.mode = mode;
        NOTES.remove();
    }

    /** שורה מהיומן הפנימי ({@code Env.log}): נצמדת גם לבקשה שבטיפול בתהליכון הזה, אם יש. */
    static void note(String msg) {
        List<String> l = NOTES.get();
        if (l != null && l.size() < 50) l.add(msg);
    }

    /** הבקשה ל-trace.jsonl - אחרי שהתשובה כבר נשלחה למסך, כדי שהסיווג בשביל היומן לא יעכב אותה. */
    public static void record(Context c, Req q) {
        try {
            JSONObject o = new JSONObject();
            o.put("at", q.at).put("src", q.source).put("text", q.text).put("ms", q.ms);
            if (q.voice) {
                JSONObject h = takeHeard();
                if (h != null) o.put("heard", h);
            }
            put(o, "nlu", classify(q.text));
            if (!q.notes.isEmpty()) o.put("log", new JSONArray(q.notes));
            if (q.reply != null) o.put("reply", reply(q.reply));
            put(o, "mode", q.mode);
            append(new File(c.getFilesDir(), "trace.jsonl"), MAX_TRACE, o + "\n");
        } catch (Throwable t) {
            Logs.w(c, "יומן אבחון: " + t);
        }
    }

    /** מה המסווג חושב על הבקשה (גם כשהכללים הבינו אותה לבד): הכוונה, הביטחון, המשבצות ושתי החלופות. */
    private static String classify(String text) {
        try {
            String t = Txt.normalize(text);
            if (t.isEmpty()) return null;
            Parse p = Nlu.INSTANCE.parse(t, LocalDate.now());
            StringBuilder sb = new StringBuilder(p.toString());
            // מי חישב: המודל הזעיר (tiny) או המסווג הקטן (lr)
            sb.insert(0, p.getPrediction().getSource() + ": ");
            List<Pair<String, Double>> top = p.getPrediction().top(3);
            for (int i = 1; i < top.size(); i++) {
                sb.append(i == 1 ? " · אחריה: " : ", ").append(top.get(i).getFirst())
                        .append(String.format(Locale.ROOT, " %.2f", top.get(i).getSecond()));
            }
            return sb.toString();
        } catch (Throwable e) {
            return "שגיאה בסיווג: " + e;
        }
    }

    private static JSONObject reply(Reply r) throws JSONException {
        JSONObject o = new JSONObject();
        put(o, "title", r.title);
        put(o, "hero", r.hero);
        put(o, "icon", r.icon);
        put(o, "text", r.text);
        if (r.speech != null) o.put("speech", r.speech);
        if (r.error) o.put("error", true);
        if (r.ask) o.put("ask", true);
        if (r.append) o.put("append", true);
        if (r.aloud) o.put("aloud", true);
        put(o, "origin", r.origin);
        if (!r.actions.isEmpty()) o.put("actions", actions(r.actions));
        if (!r.choices.isEmpty()) o.put("choices", actions(r.choices));
        return o;
    }

    private static JSONArray actions(List<Action> l) {
        JSONArray a = new JSONArray();
        for (Action x : l) a.put((x.auto() ? "מיד: " : "כפתור: ") + x);
        return a;
    }

    // ---------- מחיקה ----------

    /** מחיקת פירוט הבקשות והייצוא הקודם - עם "מחיקת היסטוריית השיחה" בהגדרות. */
    public static void clear(Context c) {
        File d = c.getFilesDir();
        for (String n : new String[]{"trace.jsonl", "trace.old.jsonl"}) {
            //noinspection ResultOfMethodCallIgnored
            new File(d, n).delete();
        }
        deleteExports(c);
    }

    private static void deleteExports(Context c) {
        File[] old = new File(c.getFilesDir(), "shared").listFiles((dir, n) -> n.startsWith("ozer-log-"));
        if (old == null) return;
        for (File f : old) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    // ---------- ייצוא ----------

    /** קובץ היומן המלא ב-files/shared (הקודם נמחק), או null. לא מהתהליכון הראשי: logcat וקריאת קבצים. */
    public static File export(Context c, List<Entry> history) {
        try {
            File dir = new File(c.getFilesDir(), "shared");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            deleteExports(c);
            File f = new File(dir, "ozer-log-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".txt");
            try (Writer w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8))) {
                Out o = new Out(w);
                o.line("יומן עוזר - נוצר " + stamp(System.currentTimeMillis()));
                o.line("כולל תוכן אישי: בקשות, תשובות, פתקים, תזכורות והגדרות. לשתף רק עם מי שסומכים עליו.");
                section(o, () -> device(c, o));
                section(o, () -> settings(c, o));
                section(o, () -> speech(c, o));
                section(o, () -> access(c, o));
                section(o, () -> apps(c, o));
                section(o, () -> requests(c, o));
                section(o, () -> history(history, o));
                section(o, () -> files(c, o));
                section(o, () -> raw(c, o, "היומן הפנימי", "log.old.txt", "log.txt"));
                section(o, () -> raw(c, o, "קריסות", "crash.old.txt", "crash.txt"));
                section(o, () -> logcat(o));
            }
            return f;
        } catch (Throwable t) {
            Logs.w(c, "ייצוא יומן: " + t);
            return null;
        }
    }

    private interface Part {
        void write() throws Exception;
    }

    /** פרק שנכשל לא מפיל את הייצוא: השגיאה נכתבת במקומו. */
    private static void section(Out o, Part p) throws IOException {
        try {
            p.write();
        } catch (Throwable t) {
            o.line("(שגיאה בפרק הזה: " + t + ")");
        }
    }

    private static void device(Context c, Out o) throws Exception {
        o.head("אפליקציה ומכשיר");
        o.kv("גרסה", BuildConfig.VERSION_NAME + " (קוד " + BuildConfig.VERSION_CODE + ", " + BuildConfig.BUILD_TYPE + ")");
        PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
        o.kv("חבילה", c.getPackageName() + " · הותקנה " + stamp(pi.firstInstallTime) + " · עודכנה " + stamp(pi.lastUpdateTime));
        o.kv("מודל ההכתבה המובנה", Recognizer.imported(c) ? "מיובא מקובץ" : Recognizer.bundled(c) ? "ארוז (גרסה מלאה)" : "אין (גרסה קלה)");
        o.kv("מודל דיקטה (כוונות)", TinyModel.status(c));
        o.kv("מודל Gemma", !LlmModel.available(c) ? "לא יובא" : LlmModel.enabled(c) ? "יובא ונבחר" : "יובא, לא נבחר בהגדרות");
        o.kv("סדר ההבנה", Prefs.on(c, Prefs.ORDER, false) ? "ישר מודל" : "קודם כללים, ואז מודל");
        il.ozer.assistant.core.ToolBook tb = il.ozer.assistant.core.ToolBook.current();
        o.kv("קובץ הכלים", tb.name + ", גרסה " + tb.version + (il.ozer.assistant.core.ToolBook.imported() ? " (יובא מקובץ)" : " (מובנה)"));
        o.kv("אנדרואיד", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ", עדכון אבטחה " + Build.VERSION.SECURITY_PATCH + ")");
        o.kv("מכשיר", Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ", " + String.join("/", Build.SUPPORTED_ABIS) + ")");
        o.kv("שפה ואזור זמן", Locale.getDefault().toLanguageTag() + " · " + TimeZone.getDefault().getID());
        Configuration cf = c.getResources().getConfiguration();
        o.kv("מסך", cf.screenWidthDp + "x" + cf.screenHeightDp + "dp, " + cf.densityDpi + "dpi, גופן x" + cf.fontScale
                + ((cf.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES ? ", כהה" : ", בהיר"));
        ActivityManager am = c.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        Runtime rt = Runtime.getRuntime();
        o.kv("זיכרון", "פנוי " + mb(mi.availMem) + " מתוך " + mb(mi.totalMem) + (mi.lowMemory ? " (נמוך)" : "")
                + " · התהליך " + mb(rt.totalMemory() - rt.freeMemory()) + " מתוך " + mb(rt.maxMemory()));
        o.kv("אחסון פנוי", mb(c.getFilesDir().getUsableSpace()));
        o.kv("התהליך רץ", (SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()) / 1000 + " שניות");
    }

    private static void settings(Context c, Out o) throws Exception {
        o.head("הגדרות");
        Map<String, ?> all = c.getSharedPreferences("ozer", Context.MODE_PRIVATE).getAll();
        for (Map.Entry<String, ?> e : new TreeMap<>(all).entrySet()) o.kv(e.getKey(), secret(e.getKey(), e.getValue()));
        File[] other = new File(c.getApplicationInfo().dataDir, "shared_prefs").listFiles((d, n) -> !n.equals("ozer.xml"));
        if (other != null) for (File f : other) o.kv("קובץ הגדרות נוסף", f.getName() + " (" + f.length() + " בתים)");
    }

    /** קוד "איפה הטלפון" וכדומה לא נכנסים לקובץ שמשתפים. */
    private static String secret(String key, Object v) {
        String k = key.toLowerCase(Locale.ROOT), s = String.valueOf(v);
        boolean hide = k.contains("code") || k.contains("pin") || k.contains("pass") || k.contains("token") || k.contains("secret");
        return hide && !s.isEmpty() ? "(מוסתר, " + s.length() + " תווים)" : s;
    }

    private static void speech(Context c, Out o) throws IOException {
        o.head("זיהוי דיבור והקראה");
        ContentResolver cr = c.getContentResolver();
        o.kv("ספק הזיהוי שנבחר במכשיר", secure(cr, "voice_recognition_service"));
        String p = SystemRecognizer.providerName(c);
        o.kv("ספק שהעוזר מתחבר אליו ישירות", p != null ? p : "אין (זיהוי על המכשיר או ברירת המחדל)");
        o.kv("זיהוי של המערכת זמין", yes(SystemRecognizer.available(c)));
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                o.kv("זיהוי על המכשיר זמין", yes(SpeechRecognizer.isOnDeviceRecognitionAvailable(c)));
            } catch (Throwable t) {
                o.kv("זיהוי על המכשיר זמין", "לא ידוע (" + t.getClass().getSimpleName() + ")");
            }
        }
        o.kv("עוזר ברירת המחדל", secure(cr, "assistant"));
        o.kv("שירות קולי", secure(cr, "voice_interaction_service"));
        o.kv("מנוע ההקראה", secure(cr, "tts_default_synth"));
        o.kv("מקלדת", secure(cr, Settings.Secure.DEFAULT_INPUT_METHOD));
    }

    private static String secure(ContentResolver cr, String key) {
        try {
            String s = Settings.Secure.getString(cr, key);
            return s == null || s.isEmpty() ? "(ריק)" : s;
        } catch (Throwable t) {
            return "לא ניתן לקרוא (" + t.getClass().getSimpleName() + ")";
        }
    }

    private static void access(Context c, Out o) throws Exception {
        o.head("הרשאות וגישה");
        String pkg = c.getPackageName();
        PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, PackageManager.GET_PERMISSIONS);
        if (pi.requestedPermissions != null) {
            for (int i = 0; i < pi.requestedPermissions.length; i++) {
                boolean g = pi.requestedPermissionsFlags != null
                        && (pi.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                String n = pi.requestedPermissions[i];
                o.kv(n.substring(n.lastIndexOf('.') + 1), g ? "ניתנה" : "לא ניתנה");
            }
        }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        o.kv("התראות מוצגות", yes(NotificationManagerCompat.from(c).areNotificationsEnabled()));
        o.kv("גישה להתראות", yes(NotificationManagerCompat.getEnabledListenerPackages(c).contains(pkg)));
        String acc = secure(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        o.kv("נגישות (מקש העוצמה, הקראת המסך)", yes(acc.contains(pkg + "/")));
        o.kv("חלון מעל אפליקציות", yes(Settings.canDrawOverlays(c)));
        o.kv("שינוי הגדרות מערכת", yes(Settings.System.canWrite(c)));
        o.kv("נא לא להפריע", yes(nm != null && nm.isNotificationPolicyAccessGranted()));
        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager al = c.getSystemService(AlarmManager.class);
            o.kv("שעונים מדויקים", yes(al != null && al.canScheduleExactAlarms()));
        }
        if (Build.VERSION.SDK_INT >= 34 && nm != null) o.kv("מסך מלא לתזכורות", yes(nm.canUseFullScreenIntent()));
        PowerManager pm = c.getSystemService(PowerManager.class);
        o.kv("בלי הגבלת סוללה", yes(pm != null && pm.isIgnoringBatteryOptimizations(pkg)));
        if (Build.VERSION.SDK_INT >= 29) {
            RoleManager rm = c.getSystemService(RoleManager.class);
            o.kv("העוזר הוא עוזר ברירת המחדל", yes(rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT)
                    && rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)));
        }
    }

    private static void apps(Context c, Out o) throws IOException {
        o.head("אפליקציות קשורות");
        Env env = Core.get(c).env;
        o.kv("מובידוס", yes(env.moovidosApp()));
        StringBuilder nav = new StringBuilder();
        for (Env.App a : env.navApps()) nav.append(nav.length() > 0 ? ", " : "").append(a.label).append(" (").append(a.pkg).append(')');
        o.kv("אפליקציות ניווט", nav.length() > 0 ? nav.toString() : "אין");
        List<String[]> tools = env.appTools();
        for (String[] t : tools) {
            o.kv("כלים מאפליקציה", t[1] + " (" + t[0] + ")");
            if (t.length > 2 && t[2] != null) for (String line : t[2].split("\n", -1)) o.line("    " + line);
        }
        if (tools.isEmpty()) o.kv("כלים מאפליקציות", "אין");
    }

    private static void requests(Context c, Out o) throws IOException {
        o.head("פירוט הבקשות, מהישנה לחדשה");
        int n = 0;
        for (String name : new String[]{"trace.old.jsonl", "trace.jsonl"}) {
            File f = new File(c.getFilesDir(), name);
            if (!f.isFile()) continue;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                for (String line; (line = r.readLine()) != null; ) {
                    if (line.trim().isEmpty()) continue;
                    try {
                        request(new JSONObject(line), o);
                    } catch (JSONException e) {
                        o.line(line);
                    }
                    n++;
                }
            }
        }
        if (n == 0) o.line("אין עדיין (נשמר מהגרסה שבה נוסף ייצוא היומן).");
    }

    private static void request(JSONObject q, Out o) throws IOException {
        o.line("");
        o.line("— " + stamp(q.optLong("at")) + " · " + q.optString("src") + " · " + q.optLong("ms") + "ms");
        o.line("  בקשה: " + q.optString("text"));
        JSONObject h = q.optJSONObject("heard");
        if (h != null) {
            StringBuilder sb = new StringBuilder();
            JSONArray a = h.optJSONArray("alts");
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x == null) continue;
                sb.append(i > 0 ? " | " : "").append(x.optString("t"));
                if (x.has("c")) sb.append(" (").append(x.optDouble("c")).append(')');
            }
            o.line("  נשמע (" + h.optString("engine") + "): " + sb + (h.has("extra") ? " · " + h.optString("extra") : ""));
        }
        if (q.has("nlu")) o.line("  המסווג: " + q.optString("nlu"));
        JSONArray log = q.optJSONArray("log");
        for (int i = 0; log != null && i < log.length(); i++) o.line("  יומן: " + log.optString(i));
        JSONObject r = q.optJSONObject("reply");
        if (r != null) {
            if (r.has("origin")) o.line("  מקור התשובה: " + r.optString("origin"));
            StringBuilder sb = new StringBuilder();
            if (r.has("title")) sb.append('[').append(r.optString("title")).append("] ");
            if (r.has("hero")) sb.append('{').append(r.optString("hero")).append("} ");
            if (r.has("text")) sb.append(r.optString("text"));
            o.line("  תשובה" + (r.optBoolean("error") ? " (שגיאה)" : "") + (r.optBoolean("append") ? " (המשך)" : "")
                    + (r.optBoolean("ask") ? " (שאלה)" : "") + ": " + oneLine(sb.toString().trim()));
            if (r.has("speech")) o.line("  הקראה: " + oneLine(r.optString("speech")));
            for (String k : new String[]{"actions", "choices"}) {
                JSONArray a = r.optJSONArray(k);
                for (int i = 0; a != null && i < a.length(); i++) o.line("  " + (k.equals("choices") ? "בחירה: " : "") + a.optString(i));
            }
        }
        if (q.has("mode")) o.line("  מצב: " + q.optString("mode"));
    }

    private static void history(List<Entry> history, Out o) throws IOException {
        o.head("השיחה (" + history.size() + " פריטים)");
        for (Entry e : history) {
            if (e.isUser()) {
                o.line(stamp(e.time) + " משתמש" + (e.voice ? " (קול)" : "") + ": " + e.text);
            } else {
                o.line(stamp(e.time) + " עוזר" + (e.error ? " (שגיאה)" : "") + ": " + oneLine(e.plain()));
                for (Action a : e.actions) o.line("    כפתור: " + a);
                for (Action a : e.choices) o.line("    בחירה: " + a);
            }
        }
    }

    /** כל הקבצים של העוזר: שם, גודל ותאריך, והתוכן של קובצי טקסט קטנים (פקודות, כלים, כללים, פתקים...). */
    private static void files(Context c, Out o) throws IOException {
        o.head("הקבצים של העוזר");
        walk(c.getFilesDir(), "", o, true);
        File ext = c.getExternalFilesDir(null);
        if (ext != null) walk(ext, "חיצוני/", o, false);
    }

    private static void walk(File dir, String prefix, Out o, boolean dump) throws IOException {
        File[] list = dir.listFiles();
        if (list == null) return;
        Arrays.sort(list, (a, b) -> a.getName().compareTo(b.getName()));
        for (File f : list) {
            String path = prefix + f.getName();
            if (f.isDirectory()) {
                // המודל, הייבוא וקובצי הייצוא - רק הרשימה
                boolean inside = dump && !f.getName().startsWith("asr") && !f.getName().equals("shared");
                walk(f, path + "/", o, inside);
                continue;
            }
            o.line(path + " · " + f.length() + " בתים · " + stamp(f.lastModified()));
            if (!dump || OWN.contains(f.getName()) || f.length() > MAX_DUMP) continue;
            String s = text(f);
            if (s == null) continue;
            for (String line : s.split("\n", -1)) o.line("    " + line);
        }
    }

    /** תוכן קובץ טקסט, או null לקובץ בינארי. */
    private static String text(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) {
                int k = in.read(b, n, b.length - n);
                if (k < 0) break;
                n += k;
            }
            for (int i = 0; i < n; i++) if (b[i] == 0) return null;
            return new String(b, 0, n, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    private static void raw(Context c, Out o, String title, String... names) throws IOException {
        o.head(title);
        boolean any = false;
        for (String n : names) {
            File f = new File(c.getFilesDir(), n);
            String s = f.isFile() ? text(f) : null;
            if (s == null || s.isEmpty()) continue;
            o.raw(s.endsWith("\n") ? s : s + "\n");
            any = true;
        }
        if (!any) o.line("אין.");
    }

    /** ה-logcat של התהליך (אפליקציה רואה רק את השורות שלה). */
    private static void logcat(Out o) throws Exception {
        o.head("logcat");
        java.lang.Process p = new ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", "4000").redirectErrorStream(true).start();
        long size = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                size += line.length() + 1;
                if (size > MAX_LOGCAT) {
                    o.line("(נחתך)");
                    break;
                }
                o.line(line);
            }
        } finally {
            if (!p.waitFor(3, TimeUnit.SECONDS)) p.destroy();
        }
    }

    // ---------- עזרים ----------

    private static final class Out {
        private final Writer w;

        Out(Writer w) {
            this.w = w;
        }

        void head(String title) throws IOException {
            w.write("\n========== " + title + " ==========\n");
        }

        void kv(String k, String v) throws IOException {
            w.write(k + ": " + v + "\n");
        }

        void line(String s) throws IOException {
            w.write(s + "\n");
        }

        void raw(String s) throws IOException {
            w.write(s);
        }
    }

    /** הוספה לקובץ, וכשהוא גדל מעבר ל-max - הוא עובר ל-<שם>.old.<סיומת> (הקודם נמחק). */
    static synchronized void append(File f, long max, String s) throws IOException {
        if (f.length() > max) {
            String n = f.getName();
            int dot = n.lastIndexOf('.');
            File old = new File(f.getParentFile(), dot < 0 ? n + ".old" : n.substring(0, dot) + ".old" + n.substring(dot));
            //noinspection ResultOfMethodCallIgnored
            old.delete();
            //noinspection ResultOfMethodCallIgnored
            f.renameTo(old);
        }
        try (FileOutputStream out = new FileOutputStream(f, true)) {
            out.write(s.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void put(JSONObject o, String k, String v) throws JSONException {
        if (v != null) o.put(k, v);
    }

    private static String stamp(long t) {
        return t <= 0 ? "-" : new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date(t));
    }

    private static String mb(long bytes) {
        return String.format(Locale.ROOT, "%.0fMB", bytes / 1048576.0);
    }

    private static String yes(boolean b) {
        return b ? "כן" : "לא";
    }

    private static String oneLine(String s) {
        return s == null ? "" : s.replace("\n", " ⏎ ");
    }
}
