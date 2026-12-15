package il.ozer.assistant.voice;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

import il.ozer.assistant.sys.Diag;
import il.ozer.assistant.sys.Logs;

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

    /**
     * ספק הזיהוי שנבחר במכשיר ("קלט קולי", {@code voice_recognition_service}), כשהוא אפליקציה שהותקנה -
     * לא של המערכת ולא העוזר עצמו (למשל ספק הכתבה עברי אופליין). אליו מתחברים ישירות: הזיהוי "על המכשיר"
     * של אנדרואיד 12+ עוקף את הבחירה הזו. רק הספק שנבחר, ולא סתם ספק מותקן: ספק שלא נבחר לא מקבל
     * מהמערכת גישה למיקרופון כשהוא ברקע. null - אין כזה (ואז כמו קודם: "על המכשיר", אחרת ברירת המחדל).
     */
    public static ComponentName provider(Context c) {
        try {
            String s = Settings.Secure.getString(c.getContentResolver(), "voice_recognition_service");
            ComponentName cn = s == null || s.isEmpty() ? null : ComponentName.unflattenFromString(s);
            if (cn == null || cn.getPackageName().equals(c.getPackageName())) return null;
            Intent i = new Intent(RecognitionService.SERVICE_INTERFACE).setComponent(cn);
            ResolveInfo r = c.getPackageManager().resolveService(i, 0);
            if (r == null || r.serviceInfo == null || r.serviceInfo.applicationInfo == null) return null;
            return (r.serviceInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0 ? null : cn;
        } catch (Throwable t) {
            return null;
        }
    }

    /** שם האפליקציה של הספק שנבחר (להגדרות ולהודעות), או null כשאין ספק כזה. */
    public static String providerName(Context c) {
        return name(c, provider(c));
    }

    private static String name(Context c, ComponentName cn) {
        if (cn == null) return null;
        try {
            PackageManager pm = c.getPackageManager();
            CharSequence l = pm.getApplicationLabel(pm.getApplicationInfo(cn.getPackageName(), 0));
            String s = l == null ? "" : l.toString().trim();
            return s.isEmpty() ? cn.getPackageName() : s;
        } catch (Throwable t) {
            return cn.getPackageName();
        }
    }

    @Override
    public boolean listening() {
        return active;
    }

    @Override
    public void start(Listener l, boolean beep, boolean longForm) {
        cancel();
        current = l;
        // קודם הספק שנבחר במכשיר, כשהוא אפליקציה שהותקנה; אחרת "על המכשיר" (בלי אינטרנט), ואז ברירת המחדל
        ComponentName chosen = provider(app);
        if (chosen != null) {
            try {
                sr = SpeechRecognizer.createSpeechRecognizer(app, chosen);
            } catch (Throwable t) {
                sr = null;
                chosen = null;
            }
        }
        boolean onDevice = false;
        if (sr == null && Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(app)) {
            try {
                sr = SpeechRecognizer.createOnDeviceSpeechRecognizer(app);
                onDevice = true;
            } catch (Throwable t) {
                sr = null;
            }
        }
        if (sr == null) sr = SpeechRecognizer.createSpeechRecognizer(app);
        final String who = name(app, chosen);   // בהודעות שגיאה: מי לא הצליח
        final String engine = who != null ? who : onDevice ? "זיהוי על המכשיר" : "זיהוי של המערכת";   // ליומן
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
                Logs.w(app, "זיהוי דיבור (" + engine + "): שגיאה " + error);
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    l.onFinal("");
                } else {
                    String m = message(error, who);
                    // בגרסה הקלה, בלי מודל: ההכתבה במכשיר היא הפתרון לרוב השגיאות (אין רשת, אין עברית, אין מנוע).
                    // לא כשההקשבה דרך ספק שהותקן - הוא כבר אמור לעבוד בלי אינטרנט, והתיקון אצלו
                    if (who == null && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && !Recognizer.available(app))
                        m += " · להכתבה בלי אינטרנט: הגדרות ← מודל ההכתבה";   // הודעה קצרה: עד שתי שורות
                    l.onError(m);
                }
                l.onState(State.IDLE);
                destroy();
            }

            @Override public void onResults(Bundle results) {
                if (mine != sr) return;
                active = false;
                heard(engine, results);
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

    /** כל החלופות והביטחון - ליומן האבחון. */
    private static void heard(String engine, Bundle b) {
        try {
            ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            float[] conf = b == null ? null : b.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
            Diag.heard(engine, r, conf, null);
        } catch (Throwable ignored) {
        }
    }

    private static String first(Bundle b) {
        ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return r == null || r.isEmpty() ? "" : r.get(0);
    }

    /** הודעת שגיאה; who = שם הספק שהותקן (ההודעה מתחילה בו), או null לזיהוי של המערכת. */
    private static String message(int error, String who) {
        String m;
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO: m = "בעיה בהקלטה"; break;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: m = "אין הרשאה למיקרופון"; break;
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: m = who == null ? "זיהוי הדיבור של המערכת צריך אינטרנט" : "צריך אינטרנט"; break;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: m = "זיהוי הדיבור תפוס, נסו שוב"; break;
            case 12: /* ERROR_LANGUAGE_NOT_SUPPORTED */
            case 13: /* ERROR_LANGUAGE_UNAVAILABLE */ m = who == null ? "אין זיהוי דיבור בעברית במנוע של המערכת" : "אין זיהוי דיבור בעברית"; break;
            default: m = "שגיאה בזיהוי הדיבור (" + error + ")";
        }
        return who == null ? m : who + ": " + m;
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
