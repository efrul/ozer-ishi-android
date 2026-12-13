package il.ozer.asr;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;

/** מסך ההגדרה: מצב המודל וההרשאות, בחירת ספק הזיהוי של המערכת, ובדיקה מקצה לקצה דרך השירות. */
public class MainActivity extends AppCompatActivity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView model, mic, def, battery, result;
    private MaterialButton test;
    private MaterialButton silenceButton;
    private SpeechRecognizer recognizer;
    private boolean testing;

    private final ActivityResultLauncher<String[]> perms =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), r -> refresh());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (v, insets) -> {
            Insets i = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        model = findViewById(R.id.status_model);
        mic = findViewById(R.id.status_mic);
        def = findViewById(R.id.status_default);
        battery = findViewById(R.id.status_battery);
        result = findViewById(R.id.test_result);
        test = findViewById(R.id.btn_test);

        findViewById(R.id.btn_perms).setOnClickListener(v -> perms.launch(permissionList()));
        findViewById(R.id.btn_default).setOnClickListener(v -> openVoiceInputSettings());
        findViewById(R.id.btn_root).setOnClickListener(v -> setupWithRoot());
        findViewById(R.id.btn_set_default).setOnClickListener(v -> setAsDefault());
        findViewById(R.id.btn_battery).setOnClickListener(v -> askBattery());
        test.setOnClickListener(v -> toggleTest());

        MaterialSwitch pause = findViewById(R.id.switch_pause);
        pause.setChecked(Cfg.pauseMusic(this));
        pause.setOnCheckedChangeListener((v, on) -> Cfg.setPauseMusic(this, on));
        MaterialSwitch vad = findViewById(R.id.switch_vad);
        vad.setChecked(Cfg.vad(this));
        vad.setOnCheckedChangeListener((v, on) -> Cfg.setVad(this, on));
        silenceButton = findViewById(R.id.btn_silence);
        silenceButton.setOnClickListener(v -> chooseSilence());
        showSilence();
        MaterialSwitch near = findViewById(R.id.switch_near);
        near.setChecked(Cfg.nearOnly(this));
        near.setOnCheckedChangeListener((v, on) -> Cfg.setNearOnly(this, on));

        MaterialSwitch keep = findViewById(R.id.switch_keep);
        keep.setChecked(Cfg.keep(this));
        keep.setOnCheckedChangeListener((v, on) -> {
            Cfg.setKeep(this, on);
            if (on) {
                KeepAliveService.start(this);
            } else {
                KeepAliveService.stop(this);
            }
            refresh();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!Engine.bundled(this)) {
            model.setText(R.string.model_missing);
        } else {
            KeepAliveService.start(this);
            Engine.get(this).preload(this::refresh);
        }
        refresh();
        // המודל נטען ברקע - מרעננים עד שמסתיים
        main.postDelayed(poll, 1000);
    }

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            refresh();
            if (Engine.get(MainActivity.this).loading()) main.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onPause() {
        main.removeCallbacks(poll);
        stopTest();
        super.onPause();
    }

    private String[] permissionList() {
        if (Build.VERSION.SDK_INT >= 33) {
            return new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS};
        }
        return new String[]{Manifest.permission.RECORD_AUDIO};
    }

    private void refresh() {
        Engine e = Engine.get(this);
        if (!Engine.bundled(this)) {
            model.setText(R.string.model_missing);
        } else if (e.loaded()) {
            model.setText(getString(R.string.model_loaded, e.loadMillis()));
        } else if (e.loadError() != null) {
            model.setText(getString(R.string.model_error, e.loadError()));
        } else {
            model.setText(R.string.model_loading);
        }
        boolean micOk = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        mic.setText(micOk ? R.string.mic_ok : R.string.mic_missing);
        def.setText(isDefaultRecognizer() ? R.string.default_yes : R.string.default_no);
        PowerManager pm = getSystemService(PowerManager.class);
        battery.setText(pm.isIgnoringBatteryOptimizations(getPackageName()) ? R.string.battery_ok : R.string.battery_no);
    }

    private boolean isDefaultRecognizer() {
        return SystemProvider.isDefault(this);
    }

    /** רוט: מבקש su ומעניק הכול, בלי פקודות ידניות. חלון האישור של מנהל הרוט מופיע על המסך. */
    private void setupWithRoot() {
        Toast.makeText(this, R.string.root_running, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String err = SystemProvider.grantWithRoot(getApplicationContext());
            runOnUiThread(() -> {
                Toast.makeText(this, err == null ? getString(R.string.root_ok) : err, Toast.LENGTH_LONG).show();
                KeepAliveService.start(this);
                refresh();
            });
        }, "root-setup").start();
    }

    /**
     * מגדיר את האפליקציה כספק הזיהוי של המערכת ישירות (Settings.Secure.voice_recognition_service).
     * דורש את ההרשאה WRITE_SECURE_SETTINGS, שאפשר להעניק בלי רוט, פעם אחת, מ-ADB (ניפוי באמצעות WiFi מספיק).
     * בלי ההרשאה - מראים את הפקודה להעתקה.
     */
    private void setAsDefault() {
        if (SystemProvider.canWrite(this)) {
            Cfg.setWantDefault(this, true);
            Toast.makeText(this, SystemProvider.set(this) ? R.string.set_ok : R.string.set_fail, Toast.LENGTH_LONG).show();
            refresh();
            return;
        }
        final String cmd = "adb shell pm grant " + getPackageName() + " android.permission.WRITE_SECURE_SETTINGS";
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.adb_title)
                .setMessage(getString(R.string.adb_message, cmd))
                .setPositiveButton(R.string.adb_copy, (d, w) -> {
                    ClipboardManager cm = getSystemService(ClipboardManager.class);
                    cm.setPrimaryClip(ClipData.newPlainText("adb", cmd));
                })
                .setNegativeButton(R.string.adb_close, null)
                .show();
    }

    private void openVoiceInputSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS));
        } catch (Throwable t) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void askBattery() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    /** בדיקה דרך השירות עצמו (כמו שכל אפליקציה אחרת תקרא לו). */
    private static final int[] SILENCE_MS = {0, 1000, 1500, 2500};

    private void showSilence() {
        String[] names = silenceNames();
        int i = 0;
        for (int k = 0; k < SILENCE_MS.length; k++) {
            if (SILENCE_MS[k] == Cfg.silence(this)) i = k;
        }
        silenceButton.setText(getString(R.string.silence_button, names[i]));
    }

    private String[] silenceNames() {
        return new String[]{getString(R.string.silence_app), getString(R.string.silence_short),
                getString(R.string.silence_normal), getString(R.string.silence_long)};
    }

    private void chooseSilence() {
        int checked = 0;
        for (int k = 0; k < SILENCE_MS.length; k++) {
            if (SILENCE_MS[k] == Cfg.silence(this)) checked = k;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.silence_title)
                .setSingleChoiceItems(silenceNames(), checked, (d, which) -> {
                    Cfg.setSilence(this, SILENCE_MS[which]);
                    showSilence();
                    d.dismiss();
                })
                .show();
    }

    private void toggleTest() {
        if (testing) {
            if (recognizer != null) recognizer.stopListening();
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            perms.launch(permissionList());
            return;
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this, new ComponentName(this, OzerRecognitionService.class));
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle p) {
                result.setText(R.string.test_speak);
            }

            @Override
            public void onBeginningOfSpeech() {
            }

            @Override
            public void onRmsChanged(float rmsdB) {
            }

            @Override
            public void onBufferReceived(byte[] buffer) {
            }

            @Override
            public void onEndOfSpeech() {
            }

            @Override
            public void onError(int error) {
                result.setText(getString(R.string.test_error, error));
                endTest();
            }

            @Override
            public void onResults(Bundle r) {
                result.setText(first(r));
                endTest();
            }

            @Override
            public void onPartialResults(Bundle r) {
                result.setText(first(r));
            }

            @Override
            public void onEvent(int type, Bundle p) {
            }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        testing = true;
        test.setText(R.string.test_stop);
        result.setText("");
        recognizer.startListening(i);
    }

    private static String first(Bundle r) {
        ArrayList<String> list = r == null ? null : r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return list == null || list.isEmpty() ? "" : list.get(0);
    }

    private void endTest() {
        testing = false;
        test.setText(R.string.test_start);
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
    }

    private void stopTest() {
        if (recognizer != null) recognizer.cancel();
        if (testing) endTest();
    }
}
