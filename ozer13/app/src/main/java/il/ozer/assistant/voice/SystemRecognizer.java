package il.ozer.assistant.voice;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

/** זיהוי הדיבור של המערכת (חלופה כשהמודל המובנה לא זמין, או לפי בחירה בהגדרות). רק בתהליכון הראשי. */
public final class SystemRecognizer implements Speech {
    private final Context app;
    private SpeechRecognizer sr;
    private boolean active;
    private Listener current;

    public SystemRecognizer(Context c) {
        app = c.getApplicationContext();
    }

    public static boolean available(Context c) {
        return SpeechRecognizer.isRecognitionAvailable(c);
    }

    @Override
    public boolean listening() {
        return active;
    }

    @Override
    public void start(Listener l, boolean beep, boolean longForm) {
        cancel();
        current = l;
        if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(app)) {
            try {
                sr = SpeechRecognizer.createOnDeviceSpeechRecognizer(app);
            } catch (Throwable t) {
                sr = null;
            }
        }
        if (sr == null) sr = SpeechRecognizer.createSpeechRecognizer(app);
        final SpeechRecognizer mine = sr;
        sr.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                if (beep) {
                    try {
                        ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_MUSIC, 60);
                        tg.startTone(ToneGenerator.TONE_PROP_BEEP, 120);
                        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(tg::release, 200);
                    } catch (Throwable ignored) {
                    }
                }
            }

            @Override public void onBeginningOfSpeech() { }

            @Override public void onRmsChanged(float rmsdB) {
                if (mine == sr) l.onLevel(Math.max(0f, Math.min(1f, (rmsdB + 2f) / 12f)));
            }

            @Override public void onBufferReceived(byte[] buffer) { }

            @Override public void onEndOfSpeech() {
                if (mine == sr) l.onState(State.PROCESSING);
            }

            @Override public void onError(int error) {
                if (mine != sr) return;
                active = false;
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    l.onFinal("");
                } else {
                    String m = message(error);
                    // בגרסה הקלה, בלי מודל: ההכתבה במכשיר היא הפתרון לרוב השגיאות (אין רשת, אין עברית, אין מנוע)
                    if (error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && !Recognizer.available(app))
                        m += " · להכתבה בלי אינטרנט: הגדרות ← מודל ההכתבה";   // הודעה קצרה: עד שתי שורות
                    l.onError(m);
                }
                l.onState(State.IDLE);
                destroy();
            }

            @Override public void onResults(Bundle results) {
                if (mine != sr) return;
                active = false;
                l.onFinal(first(results));
                l.onState(State.IDLE);
                destroy();
            }

            @Override public void onPartialResults(Bundle partial) {
                if (mine == sr) l.onPartial(first(partial));
            }

            @Override public void onEvent(int eventType, Bundle params) { }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL");
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, app.getPackageName());
        // אורך השקט בסוף דיבור: רק כשהוא שונה מהרגיל (לא כל מנוע מכבד את זה)
        if (longForm || Recognizer.pauseIndex(app) != 1) {
            long ms = Recognizer.endTenths(app, longForm) * 100L;
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, ms);
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, ms);
        }
        active = true;
        l.onState(State.LISTENING);
        try {
            sr.startListening(i);
        } catch (Throwable t) {
            active = false;
            l.onError("זיהוי הדיבור של המערכת לא זמין");
            l.onState(State.IDLE);
            destroy();
        }
    }

    private static String first(Bundle b) {
        ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return r == null || r.isEmpty() ? "" : r.get(0);
    }

    private static String message(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO: return "בעיה בהקלטה";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: return "אין הרשאה למיקרופון";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: return "זיהוי הדיבור של המערכת צריך אינטרנט";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: return "זיהוי הדיבור תפוס, נסו שוב";
            case 12: /* ERROR_LANGUAGE_NOT_SUPPORTED */
            case 13: /* ERROR_LANGUAGE_UNAVAILABLE */ return "אין זיהוי דיבור בעברית במנוע של המערכת";
            default: return "שגיאה בזיהוי הדיבור (" + error + ")";
        }
    }

    @Override
    public void stop() {
        if (sr != null && active) sr.stopListening();
    }

    @Override
    public void cancel() {
        if (sr != null) {
            try {
                sr.cancel();
            } catch (Throwable ignored) {
            }
        }
        if (active && current != null) current.onState(State.IDLE);
        active = false;
        destroy();
    }

    private void destroy() {
        if (sr != null) {
            SpeechRecognizer s = sr;
            sr = null;
            try {
                s.destroy();
            } catch (Throwable ignored) {
            }
        }
    }
}
