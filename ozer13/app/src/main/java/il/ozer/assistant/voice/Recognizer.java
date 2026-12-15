package il.ozer.assistant.voice;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import il.ozer.assistant.sys.Diag;
import il.ozer.assistant.sys.Prefs;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * הכתבה במכשיר: מיקרופון 16kHz -> {@link Zipformer}. סוף הדיבור מזוהה לבד לפי שקט.
 * המודל נטען פעם אחת (בתהליכון רקע) ונשאר בזיכרון עד {@link #release()}.
 * כל הקריאות ל-Listener מגיעות בתהליכון הראשי.
 */
public final class Recognizer implements Speech {
    private static final String TAG = "OzerAsr";
    private static final int SR = 16000, BUF = 1600;          // 0.1 שנייה
    private static final int MAX_SILENCE_START = 70;           // 7 שניות בלי דיבור - מוותרים
    private static final int MAX_BUFFERS = 600;                // דקה
    private static final int MAX_BUFFERS_LONG = 3000;          // הכתבה ארוכה: 5 דקות
    private static final short[] END = new short[0];

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    private Zipformer model;
    private Tokens tokens;
    private String loadError;
    private boolean loading;
    /** אחרי {@link #release()} המופע לא בשימוש: מודל שהטעינה שלו מסתיימת אחר כך - משתחרר מיד. */
    private boolean released;
    private final List<Runnable> afterLoad = new ArrayList<>();

    private volatile boolean recording;
    private volatile boolean cancelled;
    private volatile int session;
    private Thread decodeThread;

    public Recognizer(Context context) {
        app = context.getApplicationContext();
    }

    /** האם המודל ארוז באפליקציה (בגרסה המלאה; בגרסה הקלה - לא). */
    public static boolean bundled(Context c) {
        try (AssetFileDescriptor afd = c.getAssets().openFd("asr/" + Zipformer.ENCODER)) {
            return afd.getLength() > 1000000;
        } catch (IOException e) {
            return false;
        }
    }

    /** תיקיית המודל שיובא מקובץ. כשהוא שם, הוא קודם לארוז. */
    private static File importedDir(Context c) {
        return new File(c.getFilesDir(), "asr");
    }

    /** האם יובא מודל מקובץ ({@link #importModel}). */
    public static boolean imported(Context c) {
        return ModelFiles.complete(importedDir(c));
    }

    /** האם יש מודל הכתבה במכשיר: ארוז או מיובא. */
    public static boolean available(Context c) {
        return imported(c) || bundled(c);
    }

    /** מקור לקובצי המודל מתיקייה (ממופים לזיכרון, כמו מתוך ה-APK). */
    private static Zipformer.Source files(File dir) {
        return (env, name, so) -> {
            try (FileInputStream fis = new FileInputStream(new File(dir, name))) {
                FileChannel ch = fis.getChannel();
                return env.createSession(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size()), so);
            }
        };
    }

    /**
     * ייבוא המודל מקובץ zip (ozer13-asr-model.zip מדף הגרסאות): חילוץ לתיקייה זמנית, טעינת ניסיון,
     * ורק אז החלפת המודל הקודם - כך שקובץ לא תקין לא פוגע במה שכבר עובד. ברקע בלבד; את המודל הטעון
     * בזיכרון צריך לשחרר קודם ({@link #release()}). null = הצליח; אחרת - הסבר למשתמש.
     */
    public static synchronized String importModel(Context c, InputStream zip) {
        File base = c.getFilesDir(), tmp = new File(base, "asr-new"), old = new File(base, "asr-old"), dir = importedDir(c);
        ModelFiles.delete(tmp);
        ModelFiles.delete(old);
        if (base.getUsableSpace() < (120L << 20)) return "אין מספיק מקום פנוי במכשיר (צריך כ-120MB)";
        String err;
        try {
            err = ModelFiles.extract(zip, tmp);
            if (err == null) {
                try (InputStream in = new FileInputStream(new File(tmp, ModelFiles.TOKENS))) {
                    new Tokens(in);
                }
                new Zipformer(files(tmp), 1).close();
            }
        } catch (Throwable e) {
            Log.w(TAG, "model import failed", e);
            err = "הקובץ פגום או שהוא לא מודל ההכתבה (" + (e.getMessage() != null ? e.getMessage() : e) + ")";
        }
        if (err == null && dir.exists() && !dir.renameTo(old)) err = "לא הצלחתי להחליף את המודל הקודם";
        if (err == null && !tmp.renameTo(dir)) {
            //noinspection ResultOfMethodCallIgnored
            old.renameTo(dir);
            err = "לא הצלחתי לשמור את המודל";
        }
        ModelFiles.delete(tmp);
        ModelFiles.delete(old);
        return err;
    }

    /** מחיקת המודל שיובא (את הטעון בזיכרון צריך לשחרר קודם). */
    public static void deleteImported(Context c) {
        ModelFiles.delete(importedDir(c));
    }

    public boolean loaded() {
        synchronized (lock) {
            return model != null;
        }
    }

    public String loadError() {
        synchronized (lock) {
            return loadError;
        }
    }

    /** טוען את המודל ברקע (אם עוד לא נטען). then - בתהליכון הראשי, גם אם הטעינה נכשלה. */
    public void preload(Runnable then) {
        synchronized (lock) {
            if (model != null) {
                if (then != null) main.post(then);
                return;
            }
            if (then != null) afterLoad.add(then);
            if (loading) return;
            loading = true;
        }
        Thread t = new Thread(this::loadNow, "asr-load");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    private void loadNow() {
        long t0 = System.currentTimeMillis();
        Zipformer z = null;
        Tokens tk = null;
        String err = null;
        try {
            // מודל שיובא מקובץ קודם לארוז (בגרסה הקלה רק הוא קיים)
            File dir = importedDir(app);
            boolean fromFile = ModelFiles.complete(dir);
            try (InputStream in = fromFile ? new FileInputStream(new File(dir, ModelFiles.TOKENS))
                    : app.getAssets().open("asr/" + ModelFiles.TOKENS)) {
                tk = new Tokens(in);
            }
            int cpus = Runtime.getRuntime().availableProcessors();
            z = new Zipformer(fromFile ? files(dir) : (env, name, so) -> {
                try (AssetFileDescriptor afd = app.getAssets().openFd("asr/" + name);
                     FileInputStream fis = new FileInputStream(afd.getFileDescriptor())) {
                    MappedByteBuffer mb = fis.getChannel().map(FileChannel.MapMode.READ_ONLY,
                            afd.getStartOffset(), afd.getDeclaredLength());
                    return env.createSession(mb, so);
                }
            }, Math.max(1, Math.min(4, cpus / 2)));
            Log.i(TAG, "model loaded " + (fromFile ? "from file" : "from apk") + " in "
                    + (System.currentTimeMillis() - t0) + "ms, vocab " + z.vocabSize());
        } catch (Throwable e) {
            err = String.valueOf(e.getMessage() != null ? e.getMessage() : e);
            Log.w(TAG, "model load failed", e);
        }
        List<Runnable> run;
        Zipformer drop = null;
        synchronized (lock) {
            if (released && z != null) {
                drop = z;
                z = null;
                err = "released";
            }
            model = z;
            tokens = tk;
            loadError = err;
            loading = false;
            run = new ArrayList<>(afterLoad);
            afterLoad.clear();
        }
        if (drop != null) drop.close();
        for (Runnable r : run) main.post(r);
    }

    @Override
    public boolean listening() {
        return recording;
    }

    /**
     * מתחיל להקשיב. longForm = הכתבה ארוכה (שקט ארוך יותר לפני עצירה).
     * אם המודל עוד לא נטען - נטען קודם (המצב LOADING).
     */
    @Override
    public void start(Listener l, boolean beep, boolean longForm) {
        if (recording) return;
        final int my = ++session;
        cancelled = false;
        if (!loaded()) {
            l.onState(State.LOADING);
            preload(() -> {
                if (my != session || cancelled) return;
                if (!loaded()) {
                    l.onError("מנוע ההכתבה לא נטען: " + loadError());
                    l.onState(State.IDLE);
                    return;
                }
                begin(l, beep, longForm, my);
            });
            return;
        }
        begin(l, beep, longForm, my);
    }

    @SuppressLint("MissingPermission")
    private void begin(Listener l, boolean beep, boolean longForm, int my) {
        AudioRecord r;
        try {
            int min = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SR, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, BUF * 2 * 4));
            if (r.getState() != AudioRecord.STATE_INITIALIZED) {
                r.release();
                l.onError("המיקרופון לא זמין");
                l.onState(State.IDLE);
                return;
            }
        } catch (Throwable t) {
            l.onError("אין גישה למיקרופון");
            l.onState(State.IDLE);
            return;
        }
        recording = true;
        LinkedBlockingQueue<short[]> q = new LinkedBlockingQueue<>();
        Thread mic = micThread(r, q, l, beep, longForm, my);
        decodeThread = new Thread(() -> decode(q, l, my), "asr");
        decodeThread.start();
        mic.start();
        l.onState(State.LISTENING);
    }

    /** עצירה - מה שנאמר עד עכשיו מפוענח ונשלח כתוצאה סופית. */
    @Override
    public void stop() {
        recording = false;
    }

    /** ביטול בלי תוצאה. */
    @Override
    public void cancel() {
        cancelled = true;
        session++;
        recording = false;
    }

    /** שקט בסוף דיבור לפי ההגדרה, בעשיריות שנייה: קצר כשנייה, רגיל שנייה וחצי, ארוך שתיים וחצי. */
    private static final int[] PAUSES = {9, 15, 25};

    public static int pauseIndex(Context c) {
        return Math.max(0, Math.min(PAUSES.length - 1, Prefs.num(c, Prefs.PAUSE, 1)));
    }

    /** כמה עשיריות שנייה של שקט אחרי דיבור עוצרות את ההקשבה; בהכתבה ארוכה - פי שניים. */
    public static int endTenths(Context c, boolean longForm) {
        int t = PAUSES[pauseIndex(c)];
        return longForm ? 2 * t : t;
    }

    private Thread micThread(AudioRecord r, LinkedBlockingQueue<short[]> q, Listener l,
                             boolean beep, boolean longForm, int my) {
        return new Thread(() -> {
            int count = 0, silent = 0, loud = 0;
            boolean speech = false;
            final int end = endTenths(app, longForm);    // עשיריות שנייה של שקט אחרי דיבור
            final int max = longForm ? MAX_BUFFERS_LONG : MAX_BUFFERS;
            double noise = -1;
            try {
                if (beep) beep();
                r.startRecording();
                while (recording && count < max) {
                    short[] buf = new short[BUF];
                    int n = r.read(buf, 0, buf.length);
                    if (n < 0) break;
                    if (n == 0) continue;
                    q.put(n == buf.length ? buf : Arrays.copyOf(buf, n));
                    count++;
                    double rms = rms(buf, n);
                    final float level = level(rms);
                    if (my == session) main.post(() -> l.onLevel(level));
                    // רעש רקע: יורד מיד לקטע השקט ביותר, ועולה לאט רק בקטעים שקטים
                    if (noise < 0) noise = Math.min(rms, 300);
                    // אחרי שהדיבור התחיל - סף נמוך יותר, כדי שמילים שקטות לא ייחשבו להפסקה
                    double thr = speech ? Math.max(150, noise * 1.8) : Math.max(200, noise * 2.5);
                    if (rms < noise) noise = rms;
                    if (rms > thr) {
                        loud++;
                        silent = 0;
                        if (loud >= 2) speech = true;
                    } else {
                        loud = 0;
                        silent++;
                        noise = noise * 0.95 + rms * 0.05;
                    }
                    if (speech && silent >= end) break;
                    if (!speech && count >= (longForm ? 2 * MAX_SILENCE_START : MAX_SILENCE_START)) break;
                }
            } catch (Throwable t) {
                Log.w(TAG, "mic", t);
            } finally {
                recording = false;
                try {
                    r.stop();
                } catch (Throwable ignored) {
                }
                r.release();
                try {
                    q.put(END);
                } catch (InterruptedException ignored) {
                }
            }
        }, "mic");
    }

    private static double rms(short[] b, int n) {
        double s = 0;
        for (int i = 0; i < n; i++) s += (double) b[i] * b[i];
        return Math.sqrt(s / n);
    }

    /** 0..1 לתצוגת עוצמת הקול (לוגריתמי: 40dB = שקט, 85dB = חזק). */
    static float level(double rms) {
        double db = 20 * Math.log10(Math.max(rms, 1));
        return (float) Math.max(0, Math.min(1, (db - 40) / 45));
    }

    private static void beep() {
        try {
            ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_MUSIC, 60);
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 120);
            Thread.sleep(150);
            tg.release();
        } catch (Throwable ignored) {
        }
    }

    /** מאחד קטעים שהצטברו בתור (עד 2 שניות) לקריאה אחת. END נשאר בתור לסיבוב הבא. */
    private static short[] batch(LinkedBlockingQueue<short[]> q, short[] first) {
        if (first == END) return first;
        short[] next = q.peek();
        if (next == null || next == END) return first;
        List<short[]> parts = new ArrayList<>();
        parts.add(first);
        int total = first.length;
        while (total < SR * 2 && (next = q.peek()) != null && next != END) {
            q.poll();
            parts.add(next);
            total += next.length;
        }
        short[] out = new short[total];
        int pos = 0;
        for (short[] p : parts) {
            System.arraycopy(p, 0, out, pos, p.length);
            pos += p.length;
        }
        return out;
    }

    private void decode(LinkedBlockingQueue<short[]> q, Listener l, int my) {
        Zipformer z;
        Tokens tk;
        synchronized (lock) {
            z = model;
            tk = tokens;
        }
        if (z == null) return;
        int shown = -1;
        try {
            synchronized (z) {
                z.reset();
                while (true) {
                    short[] pcm = batch(q, q.take());
                    if (cancelled || my != session) {
                        while (pcm != END) pcm = q.take();   // מרוקנים עד הסוף
                        return;
                    }
                    if (pcm == END) {
                        main.post(() -> {
                            if (my == session) l.onState(State.PROCESSING);
                        });
                        z.finish();
                        break;
                    }
                    z.accept(pcm, pcm.length);
                    if (z.tokenCount() != shown) {
                        shown = z.tokenCount();
                        final String partial = tk.text(z.tokens());
                        main.post(() -> {
                            if (my == session && !cancelled) l.onPartial(partial);
                        });
                    }
                }
                final String text = tk.text(z.tokens());
                long[] st = z.stats();
                String stats = String.format(java.util.Locale.ROOT, "%.1fs audio, %d chunks, enc %dms, dec %dms, feat %dms",
                        z.seconds(), st[0], st[1], st[2], st[3]);
                Log.i(TAG, stats);
                Diag.heard("הכתבה מובנית", java.util.Collections.singletonList(text), null, stats);
                main.post(() -> {
                    if (my != session || cancelled) return;
                    l.onFinal(text);
                    l.onState(State.IDLE);
                });
            }
        } catch (InterruptedException e) {
            // יציאה
        } catch (Throwable t) {
            Log.w(TAG, "decode", t);
            il.ozer.assistant.sys.Logs.w(app, "הכתבה מובנית: " + t);
            final String msg = String.valueOf(t.getMessage());
            main.post(() -> {
                if (my != session) return;
                l.onError("שגיאה בזיהוי הדיבור: " + msg);
                l.onState(State.IDLE);
            });
        }
    }

    /** משחרר את המודל (למשל כשהאפליקציה ברקע זמן רב). */
    public void release() {
        cancel();
        Zipformer z;
        synchronized (lock) {
            z = model;
            model = null;
            released = true;
        }
        if (z != null) {
            new Thread(() -> {
                synchronized (z) {
                    z.close();
                }
            }, "asr-free").start();
        }
    }
}
