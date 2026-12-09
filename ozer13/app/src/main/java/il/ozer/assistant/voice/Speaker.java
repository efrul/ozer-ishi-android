package il.ozer.assistant.voice;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * הקראה במנוע ה-TTS של המערכת, בעברית. הטקסט מחולק למשפטים (התחלה מהירה יותר וקל לעצור),
 * ובזמן ההקראה מבקשים מיקוד שמע זמני (מוזיקה מונמכת).
 */
public final class Speaker {
    public interface Done { void run(boolean completed); }

    private static final Locale HE = new Locale("he", "IL");
    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AudioManager am;
    private TextToSpeech tts;
    private boolean ready;
    private boolean hebrew;
    private int gen;
    private String pending;
    private Done pendingDone;
    private Done done;
    private float rate = 1f;
    private AudioFocusRequest focus;
    private Runnable onState;

    public Speaker(Context c) {
        app = c.getApplicationContext();
        am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        init();
    }

    private void init() {
        tts = new TextToSpeech(app, status -> main.post(() -> {
            ready = status == TextToSpeech.SUCCESS;
            if (ready) {
                int r = tts.setLanguage(HE);
                hebrew = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED;
                if (!hebrew) pickHebrewVoice();
                tts.setSpeechRate(rate);
                tts.setOnUtteranceProgressListener(progress);
                if (pending != null) {
                    String p = pending;
                    Done d = pendingDone;
                    pending = null;
                    pendingDone = null;
                    say(p, d);
                }
            }
        }));
    }

    private void pickHebrewVoice() {
        try {
            for (Voice v : tts.getVoices()) {
                String lang = v.getLocale().getLanguage();
                if (("he".equals(lang) || "iw".equals(lang)) && !v.isNetworkConnectionRequired()) {
                    tts.setVoice(v);
                    hebrew = true;
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** האם יש קול עברי במנוע (אחרי האתחול). */
    public boolean hasHebrew() {
        return !ready || hebrew;
    }

    public boolean ready() {
        return ready;
    }

    public void setRate(float r) {
        rate = r;
        if (ready) tts.setSpeechRate(r);
    }

    public void setOnStateChanged(Runnable r) {
        onState = r;
    }

    public boolean speaking() {
        return done != null;
    }

    private final UtteranceProgressListener progress = new UtteranceProgressListener() {
        @Override public void onStart(String id) { }

        @Override public void onDone(String id) {
            main.post(() -> finished(id, true));
        }

        @Override public void onError(String id) {
            main.post(() -> finished(id, false));
        }

        @Override public void onStop(String id, boolean interrupted) {
            main.post(() -> finished(id, false));
        }
    };

    private void finished(String id, boolean ok) {
        if (id == null || !id.startsWith(gen + "_")) return;
        boolean last = id.endsWith("_last");
        if (!last && ok) return;
        Done d = done;
        done = null;
        abandonFocus();
        if (onState != null) onState.run();
        if (d != null) d.run(ok);
    }

    /** מקריא (עוצר הקראה קודמת). then נקרא בסוף (גם אם נעצר). */
    public void say(String text, Done then) {
        stop();
        if (text == null || text.trim().isEmpty()) {
            if (then != null) then.run(true);
            return;
        }
        if (!ready) {
            pending = text;
            pendingDone = then;
            return;
        }
        gen++;
        done = then != null ? then : ok -> { };
        requestFocus();
        List<String> parts = sentences(text);
        Bundle b = new Bundle();
        b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC);
        for (int i = 0; i < parts.size(); i++) {
            String id = gen + "_" + i + (i == parts.size() - 1 ? "_last" : "");
            tts.speak(parts.get(i), TextToSpeech.QUEUE_ADD, b, id);
        }
        if (onState != null) onState.run();
    }

    public void stop() {
        pending = null;
        pendingDone = null;
        if (done != null) {
            Done d = done;
            done = null;
            gen++;
            if (ready) tts.stop();
            abandonFocus();
            if (onState != null) onState.run();
            d.run(false);
        }
    }

    /** חלוקה למשפטים: נקודה/שאלה/קריאה/שורה חדשה; משפט ארוך מאוד - גם בפסיק. */
    static List<String> sentences(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            cur.append(c);
            boolean end = c == '\n' || c == '.' || c == '?' || c == '!' || c == ':' || c == ';'
                    || (c == ',' && cur.length() > 160);
            // לא לחתוך מספר עשרוני או שעה
            if ((c == '.' || c == ':') && i + 1 < text.length() && Character.isDigit(text.charAt(i + 1))) end = false;
            if (end) {
                String s = cur.toString().trim();
                if (!s.isEmpty()) out.add(s);
                cur.setLength(0);
            }
        }
        String s = cur.toString().trim();
        if (!s.isEmpty()) out.add(s);
        // משפטים קצרים מאוד מצטרפים לקודם (פחות הפסקות)
        List<String> merged = new ArrayList<>();
        for (String p : out) {
            if (!merged.isEmpty() && p.length() < 12 && merged.get(merged.size() - 1).length() < 200)
                merged.set(merged.size() - 1, merged.get(merged.size() - 1) + " " + p);
            else merged.add(p);
        }
        return merged;
    }

    private void requestFocus() {
        if (am == null) return;
        try {
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .build();
            am.requestAudioFocus(focus);
        } catch (Throwable ignored) {
            focus = null;
        }
    }

    private void abandonFocus() {
        if (am != null && focus != null) {
            try {
                am.abandonAudioFocusRequest(focus);
            } catch (Throwable ignored) {
            }
            focus = null;
        }
    }

    public void shutdown() {
        stop();
        if (tts != null) tts.shutdown();
        tts = null;
        ready = false;
    }
}
