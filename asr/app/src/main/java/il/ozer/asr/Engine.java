package il.ozer.asr;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.NoiseSuppressor;
import android.os.Handler;
import android.os.Looper;
import android.speech.SpeechRecognizer;
import android.util.Log;

import com.k2fsa.sherpa.onnx.EndpointConfig;
import com.k2fsa.sherpa.onnx.EndpointRule;
import com.k2fsa.sherpa.onnx.OnlineModelConfig;
import com.k2fsa.sherpa.onnx.OnlineRecognizer;
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OnlineStream;
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig;
import com.k2fsa.sherpa.onnx.SileroVadModelConfig;
import com.k2fsa.sherpa.onnx.Vad;
import com.k2fsa.sherpa.onnx.VadModelConfig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * המנוע המשותף לכל המערכת: מודל אחד טעון בזיכרון (תהליך אחד), והקשבה אחת בכל רגע.
 * הזיהוי עצמו הוא sherpa-onnx (OnlineRecognizer, zipformer זורם של ivrit.ai): הקלטה 16kHz -> תמלול חלקי תוך כדי דיבור.
 * המודל נטען פעם אחת ונשאר עד {@link #release()}; {@link KeepAliveService} מחזיק את התהליך חי כדי שלא ייזרק.
 *
 * סוף דיבור: sherpa מזהה הפסקות (כלל 2, קצר) וחותכת את הדיבור לקטעים; ההקשבה נגמרת רק אחרי {@code endSilenceMs}
 * בלי מילה חדשה, ולכן אפשר להפסיק באמצע משפט בלי שההקשבה תיסגר, וההפסקה הארוכה שמבקשת האפליקציה מכובדת.
 * כל הקריאות ל-{@link Listener} מגיעות בתהליכון הראשי.
 */
public final class Engine {
    private static final String TAG = "AsrEngine";
    private static final int SR = 16000, BUF = 1600;      // 0.1 שנייה
    private static final int MAX_BUFFERS = 3000;           // 5 דקות
    private static final int MAX_NO_SPEECH_SEC = 10;       // 10 שניות בלי מילה - מוותרים
    private static final float SEGMENT_SILENCE = 0.6f;     // שניות: חיתוך לקטעים (לא סוף ההקשבה)
    private static final int VAD_WINDOW = 512;            // חלון של Silero ב-16kHz
    private static final float VAD_THRESHOLD = 0.4f;       // מתחת ל-0.5 כדי לא לפספס דיבור שקט
    private static final int VAD_EXTRA_MS = 300;           // חסד לפני שעוצרים רק לפי Silero
    private static final String DIR = "asr/";
    private static final short[] END = new short[0];

    /** תוצאות ההקשבה. הקודים של onError הם SpeechRecognizer.ERROR_*. */
    public interface Listener {
        /** המיקרופון פתוח ומקשיב. */
        void onListening();

        /** המילה הראשונה זוהתה. */
        void onSpeechStart();

        /** עוצמת הקול 0..1, בערך 10 פעמים בשנייה. */
        void onLevel(float level);

        void onPartial(String text);

        /** ההקלטה הסתיימה; מסיימים לפענח את הסוף. */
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
    private OnlineRecognizer recognizer;
    private Vad vad;                       // null אם Silero לא נטען (ממשיכים בלעדיו)
    private String loadError;
    private boolean loading;
    private long loadMs;
    private final List<Runnable> afterLoad = new ArrayList<>();
    private Session active;
    private AudioFocusRequest focus;

    private Engine(Context c) {
        app = c;
    }

    /** האם המודל ארוז באפליקציה. */
    public static boolean bundled(Context c) {
        try (AssetFileDescriptor afd = c.getAssets().openFd(DIR + "encoder.int8.onnx")) {
            return afd.getLength() > 1000000;
        } catch (IOException e) {
            return false;
        }
    }

    public boolean loaded() {
        synchronized (lock) {
            return recognizer != null;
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
            if (recognizer != null) {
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
        OnlineRecognizer r = null;
        Vad v = null;
        String err = null;
        try {
            OnlineTransducerModelConfig transducer = new OnlineTransducerModelConfig();
            transducer.setEncoder(DIR + "encoder.int8.onnx");
            transducer.setDecoder(DIR + "decoder.int8.onnx");
            transducer.setJoiner(DIR + "joiner.int8.onnx");
            OnlineModelConfig model = new OnlineModelConfig();
            model.setTransducer(transducer);
            model.setTokens(DIR + "tokens.txt");
            model.setNumThreads(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)));
            model.setProvider("cpu");
            // כלל 1 (שקט בלי דיבור) רחוק - את ההמתנה לדיבור מנהלים בעצמנו; כלל 3 חותך קטע ארוך מדי
            EndpointConfig endpoint = new EndpointConfig(
                    new EndpointRule(false, 60.0f, 0.0f),
                    new EndpointRule(true, SEGMENT_SILENCE, 0.0f),
                    new EndpointRule(false, 0.0f, 20.0f));
            OnlineRecognizerConfig config = new OnlineRecognizerConfig();
            config.setModelConfig(model);
            config.setEndpointConfig(endpoint);
            config.setEnableEndpoint(true);
            config.setDecodingMethod("greedy_search");
            r = new OnlineRecognizer(app.getAssets(), config);
            try {
                SileroVadModelConfig silero = new SileroVadModelConfig();
                silero.setModel(DIR + "silero_vad.onnx");
                silero.setWindowSize(VAD_WINDOW);
                VadModelConfig vc = new VadModelConfig();
                vc.setSileroVadModelConfig(silero);
                vc.setSampleRate(SR);
                vc.setNumThreads(1);
                vc.setProvider("cpu");
                v = new Vad(app.getAssets(), vc);
            } catch (Throwable e) {
                Log.w(TAG, "vad load failed - continuing without it", e);
            }
            Log.i(TAG, "model loaded in " + (System.currentTimeMillis() - t0) + "ms");
        } catch (Throwable e) {
            err = String.valueOf(e.getMessage() != null ? e.getMessage() : e);
            Log.w(TAG, "model load failed", e);
        }
        List<Runnable> run;
        synchronized (lock) {
            recognizer = r;
            vad = v;
            loadError = err;
            loadMs = System.currentTimeMillis() - t0;
            loading = false;
            run = new ArrayList<>(afterLoad);
            afterLoad.clear();
        }
        for (Runnable x : run) main.post(x);
    }

    /** משחרר את המודל מהזיכרון (ההקשבה הבאה תטען אותו מחדש). */
    public void release() {
        Session s;
        OnlineRecognizer r;
        Vad v;
        synchronized (lock) {
            s = active;
            r = recognizer;
            v = vad;
            recognizer = null;
            vad = null;
        }
        if (s != null) s.cancel();
        if (r != null) {
            new Thread(() -> {
                synchronized (r) {
                    r.release();
                    if (v != null) v.release();
                }
            }, "asr-free").start();
        }
    }

    /** הקשבה אחת. stop = לסיים עכשיו ולמסור את מה שנאמר; cancel = לבטל בלי תוצאה. */
    public final class Session {
        final Listener l;
        final int endMs;                       // שקט אחרי הטקסט האחרון שעוצר את ההקשבה
        volatile boolean recording = true;
        volatile boolean cancelled;
        volatile boolean timedOut;
        boolean started;                       // תהליכוני ההקלטה והפענוח כבר רצים
        boolean finished;

        Session(Listener l, int endMs) {
            this.l = l;
            this.endMs = endMs;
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
        dropFocus();
        synchronized (lock) {
            s.finished = true;
            if (active == s) active = null;
        }
    }

    private void fail(Session s, int code) {
        finish(s);
        if (!s.cancelled) main.post(() -> s.l.onError(code));
    }

    // ---- הפסקת מוזיקה בזמן ההקשבה (כמו ב"עוזר אישי" של יאיר דניאל) ----

    private synchronized void takeFocus() {
        if (focus != null || !Cfg.pauseMusic(app)) return;
        try {
            AudioManager am = app.getSystemService(AudioManager.class);
            AudioFocusRequest req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setOnAudioFocusChangeListener(change -> {
                    })
                    .build();
            if (am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = req;
        } catch (Throwable t) {
            Log.w(TAG, "focus", t);
        }
    }

    private synchronized void dropFocus() {
        if (focus == null) return;
        try {
            app.getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
        } catch (Throwable t) {
            Log.w(TAG, "focus", t);
        }
        focus = null;
    }

    /**
     * מתחיל להקשיב. endSilenceMs = כמה שקט אחרי המילה האחרונה עוצר את ההקשבה.
     * אם המודל עוד לא נטען - נטען קודם. אם כבר מקשיבים - onError(ERROR_RECOGNIZER_BUSY).
     */
    public Session start(Listener l, int endSilenceMs) {
        int fixed = Cfg.silence(app);   // בחירה במסך גוברת על בקשת האפליקציה
        final Session s = new Session(l, Math.max(500, fixed > 0 ? fixed : endSilenceMs));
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
        takeFocus();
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
            int count = 0;
            double level = 0;
            boolean near = Cfg.nearOnly(app);
            NoiseSuppressor ns = null;
            if (near) {
                try {
                    if (NoiseSuppressor.isAvailable()) {
                        ns = NoiseSuppressor.create(r.getAudioSessionId());
                        if (ns != null) ns.setEnabled(true);
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "noise suppressor", t);
                }
            }
            try {
                r.startRecording();
                while (s.recording && count < MAX_BUFFERS) {
                    short[] buf = new short[BUF];
                    int n = r.read(buf, 0, buf.length);
                    if (n < 0) break;
                    if (n == 0) continue;
                    double rms = rms(buf, n);
                    // סינון דיבור רחוק (כמו ב"עוזר אישי" של יאיר דניאל): רמת הדיבור של המשתמש = שיא שדועך לאט;
                    // קטע חלש מ-30% ממנה (כ-10dB) מונמך מאוד, כך שדיבור ברקע לא נכנס לתמלול
                    if (near) {
                        level = Math.max(level * 0.995, rms);
                        if (level > 500 && rms < level * 0.3) {
                            for (int i = 0; i < n; i++) buf[i] = (short) (buf[i] / 8);
                            rms /= 8;
                        }
                    }
                    q.put(n == buf.length ? buf : Arrays.copyOf(buf, n));
                    count++;
                    final float shown = level(rms);
                    main.post(() -> {
                        if (!s.cancelled) s.l.onLevel(shown);
                    });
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
                if (ns != null) ns.release();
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

    private static String join(List<String> done, String cur) {
        StringBuilder sb = new StringBuilder();
        for (String d : done) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(d);
        }
        if (!cur.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(cur);
        }
        return sb.toString();
    }

    private void decode(Session s, LinkedBlockingQueue<short[]> q) {
        OnlineRecognizer r;
        Vad v;
        synchronized (lock) {
            r = recognizer;
            v = Cfg.vad(app) ? vad : null;
        }
        if (r == null) {
            s.recording = false;
            fail(s, SpeechRecognizer.ERROR_CLIENT);
            return;
        }
        OnlineStream st = null;
        try {
            synchronized (r) {
                st = r.createStream("");
                List<String> done = new ArrayList<>();
                String cur;
                String shown = "";
                boolean spoke = false;
                long samples = 0, lastChange = 0, lastVoice = -1;
                float[] win = new float[VAD_WINDOW];
                int winFill = 0;
                if (v != null) v.reset();
                while (true) {
                    short[] pcm = batch(q, q.take());
                    if (s.cancelled) {
                        while (pcm != END) pcm = q.take();   // מרוקנים עד הסוף
                        finish(s);
                        return;
                    }
                    if (pcm == END) break;
                    float[] f = new float[pcm.length];
                    for (int i = 0; i < f.length; i++) f[i] = pcm[i] / 32768.0f;
                    st.acceptWaveform(f, SR);
                    if (v != null) {
                        // Silero: חלונות של 512 דגימות; סימון הרגע האחרון שבו שמעו דיבור אמיתי
                        long base = samples;
                        for (int i = 0; i < f.length; i++) {
                            win[winFill++] = f[i];
                            if (winFill == VAD_WINDOW) {
                                winFill = 0;
                                if (v.compute(win) >= VAD_THRESHOLD) lastVoice = base + i + 1;
                            }
                        }
                    }
                    samples += pcm.length;
                    while (r.isReady(st)) r.decode(st);
                    cur = r.getResult(st).getText().trim();
                    if (r.isEndpoint(st)) {          // הפסקה: סוגרים קטע וממשיכים להקשיב
                        if (!cur.isEmpty()) done.add(cur);
                        r.reset(st);
                        cur = "";
                    }
                    String now = join(done, cur);
                    if (!now.equals(shown)) {
                        shown = now;
                        lastChange = samples;
                        final String partial = now;
                        if (!now.isEmpty()) {
                            if (!spoke) {
                                spoke = true;
                                main.post(() -> {
                                    if (!s.cancelled) s.l.onSpeechStart();
                                });
                            }
                            main.post(() -> {
                                if (!s.cancelled) s.l.onPartial(partial);
                            });
                        }
                    }
                    // סוף ההקשבה: דיברו, ואז עבר זמן ההפסקה בלי מילה חדשה. לא דיברו בכלל - מוותרים אחרי כמה שניות
                    if (s.recording) {
                        long endSamples = (long) s.endMs * (SR / 1000);
                        boolean textQuiet = (samples - lastChange) >= endSamples;
                        // רעש שגורם למודל לשנות את הטקסט לא מאריך את ההקשבה: Silero ראה שקט כבר זמן רב
                        boolean voiceQuiet = lastVoice >= 0
                                && (samples - lastVoice) >= endSamples + (long) VAD_EXTRA_MS * (SR / 1000);
                        if (!shown.isEmpty() && (textQuiet || voiceQuiet)) {
                            s.recording = false;
                        } else if (shown.isEmpty() && samples >= (long) MAX_NO_SPEECH_SEC * SR) {
                            s.timedOut = true;
                            s.recording = false;
                        }
                    }
                }
                dropFocus();   // המוזיקה ממשיכה כבר עכשיו, בזמן עיבוד הסוף
                main.post(() -> {
                    if (!s.cancelled) s.l.onSpeechEnd();
                });
                st.inputFinished();
                while (r.isReady(st)) r.decode(st);
                cur = r.getResult(st).getText().trim();
                if (!cur.isEmpty()) done.add(cur);
                final String text = join(done, "");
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
        } finally {
            if (st != null) st.release();
        }
    }
}
