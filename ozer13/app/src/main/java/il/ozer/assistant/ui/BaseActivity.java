package il.ozer.assistant.ui;

import android.Manifest;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import android.transition.TransitionManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

import il.ozer.assistant.App;
import il.ozer.assistant.R;
import il.ozer.assistant.core.Action;
import il.ozer.assistant.core.Reply;
import il.ozer.assistant.sys.Core;
import il.ozer.assistant.sys.Entry;
import il.ozer.assistant.sys.Logs;
import il.ozer.assistant.sys.Prefs;
import il.ozer.assistant.sys.Recorder;
import il.ozer.assistant.voice.Speech;

/**
 * מה שמשותף למסך השיחה ולחלון המהיר: שורת הבקשה, ההקשבה, ביצוע הפעולות האוטומטיות של תשובה,
 * בקשת הרשאות וצילום.
 */
abstract class BaseActivity extends AppCompatActivity implements Core.Listener, Speech.Listener, ReplyBinder.Host {
    Core core;
    EditText input;
    MaterialButton send, mic;
    /** listenPanel - מה שמוצג בגלולה של שורת הבקשה בזמן הקשבה (במקום שדה הכתיבה). */
    View dock, inputBox, listenPanel, listenCancel;
    LevelView level;
    TextView partial;
    boolean resumed;
    /** ממתינים לתוצאה ממסך אחר (מצלמה) - החלון המהיר לא נסגר בינתיים. */
    boolean awaitingResult;

    private Speech speech;
    private boolean listening;
    private int look;

    private String[] permAsked;
    private Runnable permGranted, permDenied;
    private final ActivityResultLauncher<String[]> permLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), this::onPerms);

    private Uri photoUri;
    private String photoKind;
    private final ActivityResultLauncher<Intent> cameraLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), this::onCamera);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        App.rtl(this);
        core = Core.get(this);
        look = App.look;
        if (b != null) {
            String u = b.getString("photo");
            photoUri = u != null ? Uri.parse(u) : null;
            photoKind = b.getString("photoKind");
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (photoUri != null) out.putString("photo", photoUri.toString());
        if (photoKind != null) out.putString("photoKind", photoKind);
    }

    @Override
    protected void onStart() {
        super.onStart();
        core.addListener(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (look != App.look) {
            // ערכת הנושא או הצבעים השתנו בהגדרות
            recreate();
            return;
        }
        resumed = true;
        if (Prefs.on(this, Prefs.AWAKE, false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        refreshMic();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        if (listening) cancelListening();
    }

    @Override
    protected void onStop() {
        super.onStop();
        core.removeListener(this);
    }

    /** לפני פעולת מערכת (חזרה, בית, צילום מסך) - העוזר מפנה את המסך. */
    abstract void hideForScreen();

    /** אחרי שנפתחה אפליקציה אחרת (חיוג, ניווט, אפליקציה) - החלון המהיר נסגר. */
    void launched() {
    }

    /** מעל מה להציג הודעות קצרות. */
    View anchor() {
        return dock;
    }

    // ---------- שורת הבקשה ----------

    void bindDock() {
        dock = findViewById(R.id.dock);
        input = findViewById(R.id.input);
        send = findViewById(R.id.send);
        mic = findViewById(R.id.mic);
        inputBox = findViewById(R.id.input_box);
        listenPanel = findViewById(R.id.listen);
        level = findViewById(R.id.level);
        partial = findViewById(R.id.partial);
        listenCancel = findViewById(R.id.listen_cancel);

        // שורות נגללות כמו בהודעה, אבל במקלדת מופיע "שליחה" במקום "שורה חדשה"
        input.setHorizontallyScrolling(false);
        input.setMaxLines(4);
        input.setRawInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                send.setVisibility(s.toString().trim().isEmpty() ? View.GONE : View.VISIBLE);
            }
        });
        input.setOnEditorActionListener((v, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_SEND || id == EditorInfo.IME_ACTION_DONE
                    || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER && ev.getAction() == KeyEvent.ACTION_DOWN)) {
                submitTyped();
                return true;
            }
            return false;
        });
        input.setOnKeyListener((v, code, ev) -> {
            if ((code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) && !ev.isShiftPressed()) {
                if (ev.getAction() == KeyEvent.ACTION_UP) submitTyped();
                return true;
            }
            return false;
        });
        send.setOnClickListener(v -> submitTyped());
        mic.setOnClickListener(v -> micClicked());
        // מעבר מדיבור להקלדה: הכפתור בגלולה, או נגיעה במה שנשמע
        listenCancel.setOnClickListener(v -> typeInstead());
        listenPanel.setOnClickListener(v -> typeInstead());
    }

    /** הפסקת ההקשבה (מה שנשמע לא נשלח) ופתיחת המקלדת באותה שורה. */
    void typeInstead() {
        cancelListening();
        showKeyboard();
    }

    void submitTyped() {
        String t = input.getText().toString().trim();
        if (t.isEmpty()) return;
        input.setText("");
        hideKeyboard();
        core.ask(t, false);
    }

    void hideKeyboard() {
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
    }

    void showKeyboard() {
        input.requestFocus();
        input.post(() -> {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void micClicked() {
        if (Recorder.recording()) {
            Actions.stopRecording(this);
            return;
        }
        if (listening && speech != null) {
            speech.stop();
            return;
        }
        startListening();
    }

    // ---------- הקשבה ----------

    void startListening() {
        if (!resumed || isFinishing()) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            askPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, this::startListening, () -> {
                Reply r = Reply.fail(getString(R.string.perm_mic) + " " + getString(R.string.perm_denied_forever)).icon("mic");
                r.act(Action.SETTINGS, getString(R.string.perm_open_settings), "app", "settings");
                core.post(r);
            });
            return;
        }
        core.stopSpeaking();
        Speech s = core.speech();
        if (s.listening()) return;
        speech = s;
        listening = true;
        hideKeyboard();
        partial.setText("");
        showListen(true);
        partial.setHint(R.string.state_listening);
        String mode = core.mode();
        boolean longForm = mode != null && mode.contains("הכתבה");
        s.start(this, Prefs.on(this, Prefs.BEEP, true), longForm);
        refreshMic();
    }

    void cancelListening() {
        if (speech != null) speech.cancel();
        listening = false;
        showListen(false);
        level.setActive(false, false);
        refreshMic();
    }

    boolean listening() {
        return listening;
    }

    /** הגלולה של שורת הבקשה עוברת בין הקלדה להקשבה - שורה אחת, בלי לוח נפרד. */
    private void showListen(boolean on) {
        int v = on ? View.VISIBLE : View.GONE;
        if (listenPanel.getVisibility() == v) return;
        View root = findViewById(R.id.root);
        if (root instanceof ViewGroup) TransitionManager.beginDelayedTransition((ViewGroup) root);
        listenPanel.setVisibility(v);
        input.setVisibility(on ? View.GONE : View.VISIBLE);
        send.setVisibility(!on && !input.getText().toString().trim().isEmpty() ? View.VISIBLE : View.GONE);
        inputBox.setBackgroundResource(on ? R.drawable.dock_listen_bg : R.drawable.dock_bg);
        listenShown(on);
    }

    /** ההקשבה התחילה או נגמרה (החלון המהיר מסתיר בזמנה את ההסבר, שהגלולה כבר אומרת). */
    void listenShown(boolean on) {
    }

    void refreshMic() {
        if (mic == null) return;
        boolean stop = listening || Recorder.recording();
        mic.setIconResource(stop ? R.drawable.ic_stop : R.drawable.ic_mic);
        mic.setContentDescription(getString(stop ? R.string.mic_stop : R.string.mic_start));
    }

    @Override
    public void onState(Speech.State s) {
        switch (s) {
            case LOADING:
                showListen(true);
                partial.setHint(R.string.state_loading);
                level.setActive(false, true);
                break;
            case LISTENING:
                showListen(true);
                partial.setHint(R.string.state_listening);
                level.setActive(true, false);
                break;
            case PROCESSING:
                partial.setHint(R.string.state_thinking);
                level.setActive(false, true);
                break;
            default:
                listening = false;
                showListen(false);
                level.setActive(false, false);
                break;
        }
        refreshMic();
    }

    @Override
    public void onLevel(float l) {
        level.setLevel(l);
    }

    @Override
    public void onPartial(String text) {
        partial.setText(text);
    }

    @Override
    public void onFinal(String text) {
        partial.setText("");
        String t = text == null ? "" : text.trim();
        if (!t.isEmpty()) {
            core.ask(t, true);
        } else {
            Logs.w(this, "הקשבה: לא נשמע כלום");
            notice(getString(R.string.heard_nothing));
        }
    }

    @Override
    public void onError(String message) {
        Logs.w(this, "הקשבה: " + message);
        notice(message);
    }

    // ---------- הבינה ----------

    @Override
    public void onReply(Reply r, Entry e, boolean voice) {
        for (Action a : r.actions) if (a.auto()) Actions.run(this, a, e, voice);
        refreshMic();
    }

    @Override
    public void onListenAgain() {
        if (resumed && !listening) startListening();
    }

    @Override
    public void onAction(Action a, Entry e) {
        Actions.run(this, a, e, false);
    }

    @Override
    public void onMore(View anchor, Entry e) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(Menu.NONE, 1, 0, R.string.copy).setIcon(R.drawable.ic_copy);
        m.add(Menu.NONE, 2, 1, R.string.share).setIcon(R.drawable.ic_share);
        m.add(Menu.NONE, 3, 2, R.string.say_again).setIcon(R.drawable.ic_volume_up);
        m.add(Menu.NONE, 4, 3, R.string.remove_from_chat).setIcon(R.drawable.ic_delete);
        pm.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == 1) Actions.copy(this, e.plain());
            else if (id == 2) Actions.share(this, e.plain());
            else if (id == 3) core.speak(e.speech != null && !e.speech.isEmpty() ? e.speech : e.plain(), false);
            else if (id == 4) core.remove(e);
            return true;
        });
        pm.show();
    }

    @Override
    public void onState() {
        refreshMic();
    }

    @Override
    public void onSilent(String say) {
        if (isFinishing()) return;
        View host = findViewById(R.id.root);
        if (host == null) return;
        Snackbar s = Snackbar.make(host, R.string.volume_muted, 7000);
        s.setAction(R.string.volume_raise, v -> {
            AudioManager am = getSystemService(AudioManager.class);
            try {
                if (am != null) {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
                    int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    if (am.getStreamVolume(AudioManager.STREAM_MUSIC) < max / 2)
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(1, max / 2), AudioManager.FLAG_SHOW_UI);
                }
            } catch (Throwable t) {
                Logs.w(this, "הגברת עוצמה: " + t);
            }
            core.speak(say, false);
        });
        View a = anchor();
        if (a != null && a.isShown()) s.setAnchorView(a);
        s.show();
    }

    // ---------- הודעות ----------

    void notice(String text) {
        if (text == null || text.isEmpty() || isFinishing()) return;
        View host = findViewById(R.id.root);
        if (host == null) return;
        Snackbar s = Snackbar.make(host, text, Snackbar.LENGTH_LONG);
        View a = anchor();
        if (a != null && a.isShown()) s.setAnchorView(a);
        s.show();
    }

    void notice(int res) {
        notice(getString(res));
    }

    // ---------- הרשאות ----------

    /** granted רץ אם ההרשאה הראשונה אושרה (במיקום - מדויק או משוער). */
    void askPermissions(String[] perms, Runnable granted, Runnable denied) {
        if (ok(perms)) {
            if (granted != null) granted.run();
            return;
        }
        permAsked = perms;
        permGranted = granted;
        permDenied = denied;
        try {
            permLauncher.launch(perms);
        } catch (Throwable t) {
            Logs.w(this, "הרשאות: " + t);
            permAsked = null;
            if (denied != null) denied.run();
        }
    }

    private boolean ok(String[] perms) {
        if (perms.length == 0) return true;
        boolean location = false;
        for (String p : perms) {
            boolean g = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED;
            if (p.contains("LOCATION") && g) location = true;
        }
        return location || ContextCompat.checkSelfPermission(this, perms[0]) == PackageManager.PERMISSION_GRANTED;
    }

    private void onPerms(Map<String, Boolean> res) {
        String[] asked = permAsked;
        Runnable yes = permGranted, no = permDenied;
        permAsked = null;
        permGranted = permDenied = null;
        if (asked == null) return;
        if (ok(asked)) {
            if (yes != null) yes.run();
        } else if (no != null) {
            no.run();
        }
    }

    // ---------- מצלמה ----------

    /** photo / selfie / video: צילום לקובץ בגלריה (Pictures/עוזר); open: פתיחת אפליקציית המצלמה. */
    void camera(String kind) {
        if ("open".equals(kind)) {
            Actions.start(this, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), true);
            return;
        }
        boolean video = "video".equals(kind);
        Intent i = new Intent(video ? MediaStore.ACTION_VIDEO_CAPTURE : MediaStore.ACTION_IMAGE_CAPTURE);
        if ("selfie".equals(kind)) {
            // אין דרך רשמית לבקש מצלמה קדמית; אלה המפתחות שאפליקציות המצלמה הנפוצות מכירות
            i.putExtra("android.intent.extras.CAMERA_FACING", 1);
            i.putExtra("android.intent.extras.LENS_FACING_FRONT", 1);
            i.putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
        }
        Uri out = newMedia(video);
        if (out != null) {
            i.putExtra(MediaStore.EXTRA_OUTPUT, out);
            i.setClipData(ClipData.newRawUri("", out));
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        photoUri = out;
        photoKind = kind;
        try {
            awaitingResult = true;
            cameraLauncher.launch(i);
        } catch (Throwable t) {
            awaitingResult = false;
            dropMedia(out);
            photoUri = null;
            notice(R.string.no_app_for_action);
        }
    }

    private Uri newMedia(boolean video) {
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(new Date());
        String name = (video ? "VID_" : "IMG_") + stamp + (video ? ".mp4" : ".jpg");
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, video ? "video/mp4" : "image/jpeg");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        (video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES) + "/עוזר");
                Uri coll = video ? MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        : MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                return getContentResolver().insert(coll, v);
            }
            File dir = new File(getExternalFilesDir("media"), video ? "videos" : "photos");
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            return FileProvider.getUriForFile(this, getPackageName() + ".files", new File(dir, name));
        } catch (Throwable t) {
            Logs.w(this, "קובץ לצילום: " + t);
            return null;
        }
    }

    private void dropMedia(Uri u) {
        if (u == null) return;
        try {
            if ("media".equals(u.getAuthority())) getContentResolver().delete(u, null, null);
        } catch (Throwable ignored) {
        }
    }

    private void onCamera(ActivityResult res) {
        awaitingResult = false;
        Uri u = photoUri;
        String kind = photoKind;
        photoUri = null;
        photoKind = null;
        if (res.getResultCode() != RESULT_OK) {
            dropMedia(u);
            return;
        }
        boolean video = "video".equals(kind);
        if (u == null && res.getData() != null) u = res.getData().getData();
        Reply r = new Reply(video ? "הסרטון נשמר" : "התמונה נשמרה").icon("camera");
        r.text = video ? "בגלריה, בתיקייה \"עוזר\"." : "בגלריה, בתיקייה \"עוזר\". אפשר לומר \"הראה את התמונה האחרונה\".";
        r.speech = "";
        r.append = true;
        r.sep = "\n";
        if (u != null) {
            if (!video) Prefs.put(this, Prefs.LAST_PHOTO, u.toString());
            r.act(Action.VIEW, "הצגה", u.toString(), video ? "play" : "camera");
        }
        core.post(r);
    }
}
