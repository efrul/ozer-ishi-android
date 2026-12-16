package il.ozer.assistant.core;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;

import il.ozer.assistant.dicta.TinyTesting;
import il.ozer.assistant.nlu.Nlu;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * "מבחן העוזר" (מחקר העומק, שלב 0): מריץ סטים של בקשות בעברית דרך המוח וכותב מה יצא מכל בקשה -
 * כותרת, סמל, פעולות ותופעות לוואי בטלפון המדומה - לקובצי TSV, לניתוח מחוץ לבדיקה.
 * מודד, לא נכשל על תוצאות: התוויות הצפויות מושוות בניתוח (סקריפט בסקיל), לא כאן.
 * הסטים: corpus/ozer.tsv, corpus/dialogs.tsv ו-corpus/compound.tsv (בקשות מורכבות) - שלנו, ו-MASSIVE he-IL (Amazon, CC BY 4.0) כשהורד ל-MASSIVE_DIR
 * (tools/get-massive.sh; עובר כ-massive.dir ב-build.gradle). הפלט: build/reports/tests/testDebugUnitTest/corpus - נכלל ב-artifact של דוח הבדיקות.
 */
public class CorpusEval {
    private static final File OUT = new File("build/reports/tests/testDebugUnitTest/corpus");
    private static final String HEADER = "src\tid\tpart\texpect\tturn\ttext\tnorm\ttitle\ticon\thero\terr\task\treply\tactions\tchoices\tfx\tmicros\tvia";

    /**
     * המבחן מודד את העוזר כמו שהוא בטלפון: עם המודל הזעיר במקום המסווג הקטן (sys/TinyModel, ברירת המחדל).
     * להשוואה: -Dnlu.scorer=off - המסווג הקטן בלבד; -Dnlu.transit=tiny - בלי החלוקה בתחבורה
     * (המודל הזעיר בוחר גם איזו שאלת תחבורה; ראו Nlu.transitSplit).
     */
    @BeforeClass
    public static void israel() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"));
        if (!"off".equals(System.getProperty("nlu.scorer"))) TinyTesting.install();
        if ("tiny".equals(System.getProperty("nlu.transit"))) Nlu.setTransitSplit(false);
    }

    @AfterClass
    public static void smallClassifierAgain() {
        TinyTesting.reset();
    }

    /** טלפון מדומה של משתמש רגיל: אנשי קשר, אפליקציות, שיחות, הודעות, התראות ויומן - כדי שכל בקשה תוכל להתבצע. */
    static final class PhoneEnv extends FakeEnv {
        PhoneEnv() {
            super(2026, Calendar.DECEMBER, 9, 10, 0); // יום רביעי, 10:00
            String[][] people = {{"אמא", "050-1111111"}, {"אבא", "052-2222222"}, {"סבתא", "02-6543210"},
                    {"משה כהן", "050-1234567"}, {"רחל לוי", "054-1112222"}, {"יוסי לוי", "053-3333333"},
                    {"דני", "058-4444444"}, {"שרה", "050-5555555"}, {"דוד", "052-6666666"}, {"נועה", "054-7777777"},
                    {"מיכל", "050-8888888"}, {"יעל", "052-9999999"}, {"אורי", "054-1212121"}, {"רוני", "050-3434343"},
                    {"תמר", "052-5656565"}, {"אבי", "054-7878787"}, {"ישראל ישראלי", "050-9090909"},
                    {"טלי", "053-1231231"}, {"הבית", "02-5555555"}};
            for (String[] p : people) contacts.add(new Env.Contact(p[0], p[1]));
            String[][] apps = {{"WhatsApp", "com.whatsapp"}, {"Waze", "com.waze"}, {"מפות Google", "com.google.android.apps.maps"},
                    {"Moovit", "com.tranzmate"}, {"YouTube", "com.google.android.youtube"}, {"Spotify", "com.spotify.music"},
                    {"רדיו FM", "com.example.radio"}, {"מחשבון", "com.google.android.calculator"},
                    {"מצלמה", "com.android.camera"}, {"גלריה", "com.android.gallery3d"}, {"שעון", "com.google.android.deskclock"},
                    {"הגדרות", "com.android.settings"}, {"Chrome", "com.android.chrome"}, {"Gmail", "com.google.android.gm"},
                    {"Telegram", "org.telegram.messenger"}};
            for (String[] a : apps) this.apps.add(new Env.App(a[0], a[1]));
            navApps.add(new Env.App("Waze", "com.waze"));
            navApps.add(new Env.App("מפות Google", "com.google.android.apps.maps"));
            navApps.add(new Env.App("Moovit", "com.tranzmate"));
            long t = now.getTimeInMillis();
            callLog.add(new Env.Call("אמא", "050-1111111", Env.Call.MISSED, t - 20 * 60_000L));
            callLog.add(new Env.Call("משה כהן", "050-1234567", Env.Call.IN, t - 3 * 3600_000L));
            inbox.add(new Env.Sms("אבא", "052-2222222", "אני בדרך הביתה", t - 15 * 60_000L, false));
            inbox.add(new Env.Sms("רחל לוי", "054-1112222", "מתי נפגשים?", t - 2 * 3600_000L, true));
            calendar.add(new Env.CalEvent("פגישה עם משה", t + 2 * 3600_000L, t + 3 * 3600_000L, false));
            calendar.add(new Env.CalEvent("רופא שיניים", t + 26 * 3600_000L, t + 27 * 3600_000L, false));
            macroApp = true;
        }

        @Override
        public String ringer(int mode) {
            return null;
        }

        @Override
        public boolean dndAccess() {
            return true;
        }

        @Override
        public String dnd(boolean on) {
            return null;
        }

        @Override
        public int brightness(int pct) {
            return pct < 0 ? 50 : pct;
        }

        @Override
        public long[] storage() {
            return new long[]{40L << 30, 128L << 30}; // {פנוי, סה"כ}
        }

        @Override
        public String wifi() {
            return "connected:Home";
        }

        @Override
        public double[] lastLocation() {
            return new double[]{31.7767, 35.2345, 15, now.getTimeInMillis()};
        }

        @Override
        public String clipboard() {
            return "טקסט שהועתק";
        }

        @Override
        public String media(String cmd) {
            return null;
        }

        @Override
        public String nowPlaying() {
            return "שיר לדוגמה - זמר לדוגמה";
        }

        @Override
        public boolean notifAccess() {
            return true;
        }

        @Override
        public List<Env.Notif> notifications() {
            List<Env.Notif> l = new ArrayList<>();
            long t = now.getTimeInMillis();
            l.add(new Env.Notif("n1", "WhatsApp", "אמא", "תתקשר אליי כשאתה יכול", t - 5 * 60_000L, true));
            l.add(new Env.Notif("n2", "Gmail", "חשבון חשמל", "החשבון שלך מוכן", t - 60 * 60_000L, false));
            return l;
        }

        @Override
        public String replyNotif(String key, String text) {
            return null;
        }

        @Override
        public boolean screenService() {
            return true;
        }

        @Override
        public String global(String action) {
            return null;
        }

        @Override
        public String screenText() {
            return "הזמנה מספר 4417 מוכנה לאיסוף. לבירורים: 03-6123456";
        }

        @Override
        public boolean camera() {
            return true;
        }
    }

    /** מצב הטלפון המדומה לפני בקשה - כדי לרשום מה השתנה בעקבותיה. */
    private static final class Snap {
        final Boolean torch;
        final int volume, sent, macros, scheduled;
        final Map<String, String> files, prefs;

        Snap(PhoneEnv e) {
            torch = e.torchOn;
            volume = e.volume;
            sent = e.sent.size();
            macros = e.macros.size();
            scheduled = e.scheduled.size();
            files = new HashMap<>(e.files);
            prefs = new HashMap<>(e.prefs);
        }

        String diff(PhoneEnv e) {
            StringBuilder sb = new StringBuilder();
            if (e.torchOn != null && !e.torchOn.equals(torch)) sb.append("torch=").append(e.torchOn ? "on" : "off").append(' ');
            if (e.volume != volume) sb.append("vol=").append(e.volume).append(' ');
            for (int i = sent; i < e.sent.size(); i++) sb.append("sent=").append(e.sent.get(i)).append(' ');
            for (int i = macros; i < e.macros.size(); i++) sb.append("macro=").append(e.macros.get(i)).append(' ');
            if (e.scheduled.size() != scheduled) sb.append("scheduled=").append(e.scheduled.size()).append(' ');
            for (Map.Entry<String, String> f : e.files.entrySet()) {
                if (!Objects.equals(f.getValue(), files.get(f.getKey()))) sb.append("file=").append(f.getKey()).append(' ');
            }
            for (Map.Entry<String, String> p : e.prefs.entrySet()) {
                if (!Objects.equals(p.getValue(), prefs.get(p.getKey()))) sb.append("pref=").append(p.getKey()).append(' ');
            }
            return sb.toString().trim();
        }
    }

    private static String clean(String s) {
        if (s == null) return "";
        return s.replace('\t', ' ').replace("\r", "").replace("\n", " ⏎ ");
    }

    private static String cut(String s, int max) {
        s = clean(s);
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    private static String actions(List<Action> list) {
        StringBuilder sb = new StringBuilder();
        for (Action a : list) {
            if (sb.length() > 0) sb.append(" ¦ ");
            sb.append(cut(a.toString(), 160));
        }
        return sb.toString();
    }

    /** בקשה אחת: שורת פלט עם מה שהמוח החזיר ומה השתנה בטלפון. */
    private static String run(Brain brain, PhoneEnv env, String[] head, String text) {
        Snap before = new Snap(env);
        long t0 = System.nanoTime();
        Reply r;
        String exc = null;
        try {
            r = brain.handle(text);
        } catch (Throwable e) {
            r = null;
            exc = e.toString();
        }
        long micros = (System.nanoTime() - t0) / 1000;
        StringBuilder sb = new StringBuilder();
        for (String h : head) sb.append(clean(h)).append('\t');
        sb.append(clean(text)).append('\t').append(clean(Txt.normalize(text))).append('\t');
        if (r == null) {
            sb.append("\t\t\tEXC\t\t").append(cut(exc, 300)).append("\t\t\t\t").append(micros).append('\t');
            return sb.toString();
        }
        sb.append(clean(r.title)).append('\t').append(clean(r.icon)).append('\t').append(cut(r.hero, 40)).append('\t')
                .append(r.error ? "1" : "").append('\t').append(r.ask ? "1" : "").append('\t')
                .append(cut(r.text, 160)).append('\t').append(actions(r.actions)).append('\t').append(actions(r.choices)).append('\t')
                .append(clean(before.diff(env))).append('\t').append(micros).append('\t').append(clean(brain.via));
        return sb.toString();
    }

    private static List<String[]> tsv(InputStream in) throws IOException {
        List<String[]> rows = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = br.readLine()) != null; ) {
                if (line.isEmpty() || line.startsWith("#")) continue;
                rows.add(line.split("\t", -1));
            }
        }
        return rows;
    }

    private static PrintWriter out(String name) throws IOException {
        OUT.mkdirs();
        PrintWriter w = new PrintWriter(new OutputStreamWriter(new FileOutputStream(new File(OUT, name)), StandardCharsets.UTF_8));
        w.println(HEADER);
        return w;
    }

    /** כל בקשה בטלפון ובמוח חדשים, כדי שבקשה אחת לא תשפיע על הבאה. */
    private static int single(String src, List<String[]> rows, int idCol, int partCol, int expectCol, int textCol) throws IOException {
        int n = 0;
        try (PrintWriter w = out("out-" + src + ".tsv")) {
            for (String[] row : rows) {
                if (row.length <= textCol) continue;
                PhoneEnv env = new PhoneEnv();
                w.println(run(new Brain(env), env, new String[]{src, row[idCol], row[partCol], row[expectCol], "1"}, row[textCol]));
                n++;
            }
        }
        return n;
    }

    @Test
    public void ours() throws IOException {
        InputStream in = CorpusEval.class.getResourceAsStream("/corpus/ozer.tsv");
        if (in == null) throw new IOException("corpus/ozer.tsv חסר");
        System.out.println("מבחן העוזר - הסט שלנו: " + single("ozer", tsv(in), 0, 1, 2, 3) + " בקשות");
    }

    /** מאגר ההטיות (variants_gen.py): אותה בקשה בכל ההטיות של הפועל ובמילים נרדפות. */
    @Test
    public void variants() throws IOException {
        InputStream in = CorpusEval.class.getResourceAsStream("/corpus/variants.tsv");
        if (in == null) throw new IOException("corpus/variants.tsv חסר");
        System.out.println("מבחן העוזר - מאגר ההטיות: " + single("variants", tsv(in), 0, 1, 2, 3) + " בקשות");
    }

    @Test
    public void dialogs() throws IOException {
        InputStream in = CorpusEval.class.getResourceAsStream("/corpus/dialogs.tsv");
        if (in == null) throw new IOException("corpus/dialogs.tsv חסר");
        int n = 0;
        String scenario = null;
        PhoneEnv env = null;
        Brain brain = null;
        try (PrintWriter w = out("out-dialogs.tsv")) {
            for (String[] row : tsv(in)) { // scenario, turn, expect, text
                if (!row[0].equals(scenario)) {
                    scenario = row[0];
                    env = new PhoneEnv();
                    brain = new Brain(env);
                }
                w.println(run(brain, env, new String[]{"dialogs", row[0], "test", row[2], row[1]}, row[3]));
                env.advance(1);
                n++;
            }
        }
        System.out.println("מבחן העוזר - שיחות: " + n + " תורות");
    }

    /** בקשות מורכבות: הבקשה כולה - במוח חדש; החלקים שלה (gold, split) - ברצף על אותו מוח, כמו שיחה. */
    @Test
    public void compound() throws IOException {
        InputStream in = CorpusEval.class.getResourceAsStream("/corpus/compound.tsv");
        if (in == null) throw new IOException("corpus/compound.tsv חסר");
        int n = 0;
        String key = null;
        PhoneEnv env = null;
        Brain brain = null;
        try (PrintWriter w = out("out-compound.tsv")) {
            for (String[] row : tsv(in)) { // group, kind, turn, expect, text
                if (row.length < 5) continue;
                String k = row[1].startsWith("full") ? row[0] + "/full/" + n : row[0] + "/" + row[1];
                if (!k.equals(key)) {
                    key = k;
                    env = new PhoneEnv();
                    brain = new Brain(env);
                }
                w.println(run(brain, env, new String[]{"compound", row[0], row[1], row[3], row[2]}, row[4]));
                env.advance(1);
                n++;
            }
        }
        System.out.println("מבחן העוזר - בקשות מורכבות: " + n + " שורות");
    }

    @Test
    public void massive() throws IOException {
        String dir = System.getProperty("massive.dir", "");
        File f = new File(dir, "he-IL.tsv");
        if (dir.isEmpty() || !f.isFile()) {
            System.out.println("מבחן העוזר - MASSIVE לא הורד (MASSIVE_DIR), מדלג");
            return;
        }
        List<String[]> rows;
        try (InputStream in = new FileInputStream(f)) {
            rows = tsv(in); // id, partition, intent, utt, annot_utt
        }
        System.out.println("מבחן העוזר - MASSIVE he-IL: " + single("massive", rows, 0, 1, 2, 3) + " בקשות");
    }
}
