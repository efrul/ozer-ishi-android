package il.ozer.asr;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.RemoteException;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;

import java.util.ArrayList;

/**
 * ספק זיהוי הדיבור של המערכת (android.speech.RecognitionService): כל אפליקציה שמבקשת זיהוי דיבור
 * דרך SpeechRecognizer מקבלת את המודל העברי האופליין, בלי מודל משלה. הזיהוי הוא תמיד בעברית.
 * המודל כבר טעון ({@link KeepAliveService}), ולכן ההקשבה מתחילה מיד.
 */
public class OzerRecognitionService extends RecognitionService {
    private static final String TAG = "AsrService";
    private Engine.Session session;

    @Override
    public void onCreate() {
        super.onCreate();
        KeepAliveService.start(this);
        Engine.get(this).preload(null);
    }

    @Override
    protected void onStartListening(Intent intent, Callback callback) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            send(callback, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS);
            return;
        }
        if (session != null) {
            send(callback, SpeechRecognizer.ERROR_RECOGNIZER_BUSY);
            return;
        }
        final boolean partials = intent != null && intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        int silence = intent == null ? 1500 : intent.getIntExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500);
        session = Engine.get(this).start(new Engine.Listener() {
            @Override
            public void onListening() {
                try {
                    callback.readyForSpeech(new Bundle());
                } catch (RemoteException e) {
                    Log.w(TAG, "readyForSpeech", e);
                }
            }

            @Override
            public void onSpeechStart() {
                try {
                    callback.beginningOfSpeech();
                } catch (RemoteException e) {
                    Log.w(TAG, "beginningOfSpeech", e);
                }
            }

            @Override
            public void onLevel(float level) {
                try {
                    callback.rmsChanged(-2f + 12f * level);   // טווח dB שהאפליקציות מכירות
                } catch (RemoteException ignored) {
                }
            }

            @Override
            public void onPartial(String text) {
                if (!partials || text.isEmpty()) return;
                try {
                    callback.partialResults(bundle(text));
                } catch (RemoteException e) {
                    Log.w(TAG, "partialResults", e);
                }
            }

            @Override
            public void onSpeechEnd() {
                try {
                    callback.endOfSpeech();
                } catch (RemoteException e) {
                    Log.w(TAG, "endOfSpeech", e);
                }
            }

            @Override
            public void onFinal(String text) {
                session = null;
                if (text.isEmpty()) {
                    send(callback, SpeechRecognizer.ERROR_NO_MATCH);
                    return;
                }
                try {
                    callback.results(bundle(text));
                } catch (RemoteException e) {
                    Log.w(TAG, "results", e);
                }
            }

            @Override
            public void onError(int code) {
                session = null;
                send(callback, code);
            }
        }, silence);
    }

    @Override
    protected void onStopListening(Callback callback) {
        if (session != null) session.stop();
    }

    @Override
    protected void onCancel(Callback callback) {
        if (session != null) session.cancel();
        session = null;
    }

    @Override
    public void onDestroy() {
        if (session != null) session.cancel();
        session = null;
        super.onDestroy();
    }

    private static Bundle bundle(String text) {
        ArrayList<String> list = new ArrayList<>();
        list.add(text);
        Bundle b = new Bundle();
        b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, list);
        return b;
    }

    private static void send(Callback callback, int code) {
        try {
            callback.error(code);
        } catch (RemoteException e) {
            Log.w(TAG, "error", e);
        }
    }
}
