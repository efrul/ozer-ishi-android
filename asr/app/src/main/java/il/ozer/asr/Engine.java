package il.ozer.asr;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.speech.SpeechRecognizer;
import android.util.Log;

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
 * המנוע המשותף לכל המערכת: מודל אחד טעון בזיכרון (תהליך אחד), והקשבה אחת בכל רגע.
 * המודל נטען פעם אחת ונשאר עד {@link #release()}; {@link KeepAliveService} מחזיק את התהליך חי כדי שלא ייזרק.
 * הקלטה 16kHz -> {@link Zipformer} (תמלול חלקי תוך כדי דיבור), סוף דיבור לפי שקט.
 * כל הקריאות ל-{@link Listener} מגיעות בתהליכון הראשי.
 */
public final class Engine {
    private static final String TAG = "AsrEngine";
    private static final int SR = 16000, BUF = 1600;      // 0.1 שנייה
    private static final int MAX_BUFFERS = 3000;           // 5 דקות
    private static final int MAX_SILENCE_START = 100;      // 10 שניות בלי דיבור - מוותרים
    private static final short[] END = new short[0];

    /** תוצאות ההקשבה. הקודים של onError הם SpeechRecognizer.ERROR_*. */
    public interface Listener {
        /** המיקרופון פתוח ומקשיב. */
        void onListening();

        void onSpeechStart();

        /** עוצמת הקול 0..1, בערך 10 פעמים בשנייה. */
        void onLevel(float level);

        void onPartial(String text);

        /** הדיבור נגמר; מפענחים את הסוף. */
        void onSpeechEnd();

        /** הטקסט הסופי (יכול להיות ריק). */
        void onFinal(String text);

        void onError(int code);
    }

    private static Engine instance;

    public static synchronized Engine get(Context c) {
        if (instance == null) instance = new Engine(c.getApplicationContext());
        return instance;
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    private Zipformer model;
    private Tokens tokens;
    private String loadError;
    private boolean loading;
    private long loadMs;
    private final List<Runnable> afterLoad = new ArrayList<>();
    private Session active;

    private Engine(Context c) {
        app = c;
    }

    /** האם המודל ארוז באפליקציה. */
    public static boolean bundled(Context c) {
        try (AssetFileDescriptor afd = c.getAssets().openFd("asr/" + Zipformer.ENCODER)) {
            return afd.getLength() > 1000000;
        } catch (IOException e) {
            return false;
        }
    }

    public boolean loaded() {
        synchronized (lock) {
            return model != null;
        }
    }

    public boolean loading() {
        synchronized (lock) {
            return loading;
        }
    }

    public String loadError() {
        synchronized (lock) {
            return loadError;
        }
    }

    /** כמה אלפיות שנייה נמשכה הטעינה האחרונה (0 אם עוד לא נטען). */
    public long loadMillis() {
        synchronized (lock) {
            return loadMs;
        }
    }

    public boolean busy() {
        synchronized (lock) {
            return active != null;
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
            loadError = null;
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
            try (InputStream in = app.getAssets().open("asr/tokens.txt")) {
                tk = new Tokens(in);
            }
            int cpus = Runtime.getRuntime().availableProcessors();
            z = new Zipformer((env, name, so) -> {
                try (AssetFileDescriptor afd = app.getAssets().openFd("asr/" + name);
                     FileInputStream fis = new FileInputStream(afd.getFileDescriptor())) {
                    MappedByteBuffer mb = fis.getChannel().map(FileChannel.MapMode.READ_ONLY,
                            afd.getStartOffset(), afd.getDeclaredLength());
                    return env.createSession(mb, so);
                }
            }, Math.max(1, Math.min(4, cpus / 2)));
            Log.i(TAG, "model loaded in " + (System.currentTimeMillis() - t0) + "ms, vocab " + z.vocabSize());
        } catch (Throwable e) {
            err = String.valueOf(e.getMessage() != null ? e.getMessage() : e);
            Log.w(TAG, "model load failed", e);
        }
        List<Runnable> run;
        synchronized (lock) {
            model = z;
            tokens = tk;
            loadError = err;
            loadMs = System.currentTimeMillis() - t0;
            loading = false;
            run = new ArrayList<>(afterLoad);
            afterLoad.clear();
        }
        for (Runnable r : run) main.post(r);
    }

    /** משחרר את המודל מהזיכרון (ההקשבה הבאה תטען אותו מחדש). */
    public void release() {
        Session s;
        Zipformer z;
        synchronized (lock) {
            s = active;
            z = model;
            model = null;
            tokens = null;
        }
        if (s != null) s.cancel();
        if (z != null) {
            new Thread(() -> {
                synchronized (z) {
                    z.close();
                }
            }, "asr-free").start();
        }
    }

    /** הקשבה אחת. stop = לסיים עכשיו ולמסור את מה שנאמר; cancel = לבטל בלי תוצאה. */
    public final class Session {
        final Listener l;
        final int endMs;                       // שקט אחרי דיבור שעוצר את ההקשבה
        final int endBuffers;                  // אותו דבר בעשיריות שנייה (גיבוי לפי עוצמת הקול)
        volatile boolean recording = true;
        volatile boolean cancelled;
        volatile boolean timedOut;
        boolean started;                       // תהליכוני ההקלטה והפענוח כבר רצים
        boolean finished;

        Session(Listener l, int endMs) {
            this.l = l;
            this.endMs = endMs;
            this.endBuffers = endMs / 100;
        }

        public void stop() {
            recording = false;
        }

        public void cancel() {
            cancelled = true;
            recording = false;
            boolean idle;
            synchronized (lock) {
                idle = !started;
            }
            if (idle) finish(this);
        }
    }

    private void finish(Session s) {
        synchronized (lock) {
            s.finished = true;
            if (active == s) active = null;
        }
    }

    private void fail(Session s, int code) {
        finish(s);
        if (!s.cancelled) main.post(() -> s.l.onError(code));
    }

    /**
     * מתחיל להקשיב. endSilenceMs = כמה שקט אחרי דיבור עוצר את ההקשבה.
     * אם המודל עוד לא נטען - נטען קודם. אם כבר מקשיבים - onError(ERROR_RECOGNIZER_BUSY).
     */
    public Session start(Listener l, int endSilenceMs) {
        final Session s = new Session(l, Math.max(500, endSilenceMs));
        synchronized (lock) {
            if (active != null) {
                s.cancelled = true;
                s.finished = true;
                main.post(() -> l.onError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY));
                return s;
            }
            active = s;
        }
        if (loaded()) {
            begin(s);
        } else {
            preload(() -> {
                if (s.cancelled) return;
                if (loaded()) begin(s);
                else fail(s, SpeechRecognizer.ERROR_CLIENT);
            });
        }
        return s;
    }

    @SuppressLint("MissingPermission")
    private void begin(Session s) {
        AudioRecord r;
        try {
            int min = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SR, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, BUF * 2 * 4));
            if (r.getState() != AudioRecord.STATE_INITIALIZED) {
                r.release();
                fail(s, SpeechRecognizer.ERROR_AUDIO);
                return;
            }
        } catch (SecurityException e) {
            fail(s, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS);
            return;
        } catch (Throwable t) {
            fail(s, SpeechRecognizer.ERROR_AUDIO);
            return;
        }
        LinkedBlockingQueue<short[]> q = new LinkedBlockingQueue<>();
        synchronized (lock) {
            s.started = true;
        }
        Thread mic = micThread(s, r, q);
        Thread dec = new Thread(() -> decode(s, q), "asr");
        dec.start();
        mic.start();
        main.post(() -> {
            if (!s.cancelled) s.l.onListening();
        });
    }

    private Thread micThread(Session s, AudioRecord r, LinkedBlockingQueue<short[]> q) {
        return new Thread(() -> {
            int count = 0, silent = 0, loud = 0;
            boolean speech = false;
            double noise = -1;
            try {
                r.startRecording();
                while (s.recording && count < MAX_BUFFERS) {
                    short[] buf = new short[BUF];
                    int n = r.read(buf, 0, buf.length);
                    if (n < 0) break;
                    if (n == 0) continue;
                    q.put(n == buf.length ? buf : Arrays.copyOf(buf, n));
                    count++;
                    double rms = rms(buf, n);
                    final float level = level(rms);
                    main.post(() -> {
                        if (!s.cancelled) s.l.onLevel(level);
                    });
                    // רעש רקע: יורד מיד לקטע השקט ביותר, ועולה לאט רק בקטעים שקטים
                    if (noise < 0) noise = Math.min(rms, 300);
                    // אחרי שהדיבור התחיל - סף נמוך יותר, כדי שמילים שקטות לא ייחשבו להפסקה
                    double thr = speech ? Math.max(150, noise * 1.8) : Math.max(200, noise * 2.5);
                    if (rms < noise) noise = rms;
                    if (rms > thr) {
                        loud++;
                        silent = 0;
                        if (loud >= 2 && !speech) {
                            speech = true;
                            main.post(() -> {
                                if (!s.cancelled) s.l.onSpeechStart();
                            });
                        }
                    } else {
                        loud = 0;
                        silent++;
                        noise = noise * 0.95 + rms * 0.05;
                    }
                    // הגיבוי לפי עוצמת הקול: רק אחרי כפול מהשקט, למקרה שהמודל "נתקע" על רעש.
                    // הסיום הרגיל מגיע מהמודל (ראו decode).
                    if (speech && silent >= 2 * s.endBuffers) break;
                    if (!speech && count >= MAX_SILENCE_START) {
                        s.timedOut = true;
                        break;
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "mic", t);
            } finally {
                s.recording = false;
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
        double sum = 0;
        for (int i = 0; i < n; i++) sum += (double) b[i] * b[i];
        return Math.sqrt(sum / n);
    }

    /** 0..1 לתצוגת עוצמת הקול (לוגריתמי: 40dB = שקט, 85dB = חזק). */
    static float level(double rms) {
        double db = 20 * Math.log10(Math.max(rms, 1));
        return (float) Math.max(0, Math.min(1, (db - 40) / 45));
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

    private void decode(Session s, LinkedBlockingQueue<short[]> q) {
        Zipformer z;
        Tokens tk;
        synchronized (lock) {
            z = model;
            tk = tokens;
        }
        if (z == null || tk == null) {
            s.recording = false;
            fail(s, SpeechRecognizer.ERROR_CLIENT);
            return;
        }
        int shown = -1;
        try {
            synchronized (z) {
                z.reset();
                while (true) {
                    short[] pcm = batch(q, q.take());
                    if (s.cancelled) {
                        while (pcm != END) pcm = q.take();   // מרוקנים עד הסוף
                        finish(s);
                        return;
                    }
                    if (pcm == END) {
                        main.post(() -> {
                            if (!s.cancelled) s.l.onSpeechEnd();
                        });
                        z.finish();
                        break;
                    }
                    z.accept(pcm, pcm.length);
                    // סוף דיבור לפי המודל: דיברו, ואז השקט (בלי טוקנים חדשים) ארוך מההגדרה.
                    // ואם לא נאמר כלום תוך MAX_SILENCE_START - מוותרים.
                    if (s.recording) {
                        if (z.tokenCount() > 0 && z.trailingBlankMs() >= s.endMs) {
                            s.recording = false;
                        } else if (z.tokenCount() == 0 && z.seconds() >= MAX_SILENCE_START / 10.0) {
                            s.timedOut = true;
                            s.recording = false;
                        }
                    }
                    if (z.tokenCount() != shown) {
                        shown = z.tokenCount();
                        final String partial = tk.text(z.tokens());
                        main.post(() -> {
                            if (!s.cancelled) s.l.onPartial(partial);
                        });
                    }
                }
                final String text = tk.text(z.tokens());
                long[] st = z.stats();
                Log.i(TAG, String.format(java.util.Locale.ROOT, "%.1fs audio, %d chunks, enc %dms, dec %dms, feat %dms",
                        z.seconds(), st[0], st[1], st[2], st[3]));
                finish(s);
                main.post(() -> {
                    if (s.cancelled) return;
                    if (s.timedOut && text.isEmpty()) s.l.onError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT);
                    else s.l.onFinal(text);
                });
            }
        } catch (InterruptedException e) {
            finish(s);
        } catch (Throwable t) {
            Log.w(TAG, "decode", t);
            fail(s, SpeechRecognizer.ERROR_CLIENT);
        }
    }
}
