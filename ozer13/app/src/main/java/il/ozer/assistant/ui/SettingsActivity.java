package il.ozer.assistant.ui;

import android.Manifest;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.AccessibilityDelegateCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import il.ozer.assistant.App;
import il.ozer.assistant.BuildConfig;
import il.ozer.assistant.R;
import il.ozer.assistant.core.Commands;
import il.ozer.assistant.core.Env;
import il.ozer.assistant.core.NavApps;
import il.ozer.assistant.core.Places;
import il.ozer.assistant.core.ToolBook;
import il.ozer.assistant.sys.AndroidEnv;
import il.ozer.assistant.sys.Books;
import il.ozer.assistant.sys.Core;
import il.ozer.assistant.sys.Diag;
import il.ozer.assistant.sys.Entry;
import il.ozer.assistant.sys.KeyService;
import il.ozer.assistant.sys.LlmModel;
import il.ozer.assistant.sys.Minyanim;
import il.ozer.assistant.sys.Night;
import il.ozer.assistant.sys.Prefs;
import il.ozer.assistant.sys.ReadyService;
import il.ozer.assistant.sys.TinyModel;
import il.ozer.assistant.voice.Recognizer;
import il.ozer.assistant.voice.SystemRecognizer;

/** ההגדרות: רשימה אחת בגלילה, מחולקת לאזורים. כל שורה - סמל, כותרת, מצב נוכחי, ולפעמים מתג. */
public final class SettingsActivity extends AppCompatActivity {
    /** אזור לקפוץ אליו: voice, look, quick, access, places, city, zim, safety, emergency, guard, commands, info. */
    public static final String EXTRA_SECTION = "section";

    private LinearLayout list;
    private NestedScrollView scroll;
    private Core core;
    private int look;
    private final Map<String, View> anchors = new HashMap<>();
    private final Handler main = new Handler(Looper.getMainLooper());

    private Runnable afterPerms;
    private long permAskedAt;
    private final ActivityResultLauncher<String[]> perms =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), r -> {
                Runnable a = afterPerms;
                afterPerms = null;
                rebuild();
                if (a != null) a.run();
            });
    private final ActivityResultLauncher<String[]> pickZim =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::zimPicked);
    private final ActivityResultLauncher<String[]> pickModel =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::modelPicked);
    private final ActivityResultLauncher<String[]> pickLlm =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::llmPicked);
    private final ActivityResultLauncher<String[]> pickDicta =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::dictaPicked);
    private final ActivityResultLauncher<String[]> pickTools =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::toolsPicked);
    private final ActivityResultLauncher<Intent> pickContact =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), this::contactPicked);
    private final ActivityResultLauncher<Intent> pickShortcut =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), this::shortcutPicked);

    interface Pick {
        void on(int which);
    }

    interface Text {
        void on(String value);
    }

    interface Toggle {
        void set(boolean on);
    }

    @Override
    protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        App.rtl(this);
        setContentView(R.layout.activity_settings);
        core = Core.get(this);
        look = App.look;
        MaterialToolbar tb = findViewById(R.id.toolbar);
        tb.setNavigationOnClickListener(v -> finish());
        list = findViewById(R.id.list);
        scroll = findViewById(R.id.scroll);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (v, wi) -> {
            Insets bars = wi.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, 0);
            list.setPadding(0, 0, 0, bars.bottom + Math.round(24 * getResources().getDisplayMetrics().density));
            return WindowInsetsCompat.CONSUMED;
        });
        rebuild();
        String jump = getIntent().getStringExtra(EXTRA_SECTION);
        if (b == null && jump != null && !jump.isEmpty()) scroll.post(() -> jump(jump));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (look != App.look) {
            recreate();
            return;
        }
        // אחרי חזרה ממסך מערכת (נגישות, התראות, הרשאות) - המצב מתעדכן
        rebuild();
    }

    private void jump(String key) {
        View v = anchors.get(key);
        if (v == null) return;
        scroll.smoothScrollTo(0, Math.max(0, v.getTop() - Math.round(8 * getResources().getDisplayMetrics().density)));
        v.requestFocus();
    }

    private void notice(String text) {
        Snackbar.make(list, text, Snackbar.LENGTH_LONG).show();
    }

    // ---------- בניית הרשימה ----------

    private void rebuild() {
        int y = scroll.getScrollY();
        list.removeAllViews();
        anchors.clear();
        voice();
        looks();
        quick();
        access();
        places();
        safety();
        commands();
        info();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private View header(int title, String key) {
        TextView t = (TextView) LayoutInflater.from(this).inflate(R.layout.row_header, list, false);
        t.setText(title);
        list.addView(t);
        if (key != null) anchors.put(key, t);
        return t;
    }

    private View row(int icon, CharSequence title, CharSequence summary, View.OnClickListener click) {
        View v = LayoutInflater.from(this).inflate(R.layout.row_setting, list, false);
        ImageView i = v.findViewById(R.id.icon);
        if (icon != 0) i.setImageResource(icon);
        else i.setVisibility(View.INVISIBLE);
        ((TextView) v.findViewById(R.id.title)).setText(title);
        TextView s = v.findViewById(R.id.summary);
        if (summary != null && summary.length() > 0) {
            s.setText(summary);
            s.setVisibility(View.VISIBLE);
        }
        if (click != null) {
            v.setOnClickListener(click);
        } else {
            v.setClickable(false);
            v.setFocusable(false);
        }
        list.addView(v);
        return v;
    }

    private View row(int icon, int title, CharSequence summary, View.OnClickListener click) {
        return row(icon, getString(title), summary, click);
    }

    private View toggle(int icon, int title, CharSequence summary, boolean on, Toggle t) {
        View v = row(icon, getString(title), summary, null);
        MaterialSwitch sw = v.findViewById(R.id.toggle);
        sw.setVisibility(View.VISIBLE);
        sw.setChecked(on);
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(x -> {
            boolean now = !sw.isChecked();
            sw.setChecked(now);
            t.set(now);
        });
        // לקורא המסך: השורה כולה היא מתג
        ViewCompat.setAccessibilityDelegate(v, new AccessibilityDelegateCompat() {
            @Override
            public void onInitializeAccessibilityNodeInfo(@NonNull View host, @NonNull AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(sw.isChecked());
            }
        });
        return v;
    }

    private String sum(int res) {
        return getString(res);
    }

    // ---------- קול ודיבור ----------

    private void voice() {
        header(R.string.sec_voice, "voice");
        String[] modes = getResources().getStringArray(R.array.speak_modes);
        String[] modeKeys = {"always", "voice", "never"};
        int mi = indexOf(modeKeys, Prefs.get(this, Prefs.SPEAK, "voice"), 1);
        row(R.drawable.ic_volume_up, R.string.set_speak, modes[mi], v -> choose(getString(R.string.set_speak), modes, mi, w -> {
            Prefs.put(this, Prefs.SPEAK, modeKeys[w]);
            rebuild();
        }));
        String[] rates = getResources().getStringArray(R.array.rates);
        String[] rateVals = {"0.8", "1", "1.3"};
        float rate = parse(Prefs.get(this, Prefs.RATE, "1"), 1f);
        int ri = rate < 0.9f ? 0 : rate > 1.15f ? 2 : 1;
        row(R.drawable.ic_tune, R.string.set_rate, rates[ri], v -> choose(getString(R.string.set_rate), rates, ri, w -> {
            Prefs.put(this, Prefs.RATE, rateVals[w]);
            core.speak(getString(R.string.set_rate) + ": " + rates[w], false);
            rebuild();
        }));
        row(R.drawable.ic_hearing, R.string.set_tts, sum(R.string.set_tts_sum), v -> Actions.openSettings(this, "tts"));
        toggle(R.drawable.ic_keyboard_voice, R.string.set_follow, sum(R.string.set_follow_sum), Prefs.on(this, Prefs.FOLLOW, true),
                on -> Prefs.set(this, Prefs.FOLLOW, on));
        toggle(R.drawable.ic_waves, R.string.set_beep, null, Prefs.on(this, Prefs.BEEP, true), on -> Prefs.set(this, Prefs.BEEP, on));
        String[] engines = getResources().getStringArray(R.array.engines);
        // ספק זיהוי שהותקן ונבחר במכשיר: "של המערכת" מקשיב דרכו - שיראו את שמו
        String provider = SystemRecognizer.providerName(this);
        if (provider != null) engines[1] = getString(R.string.set_engine_provider, provider);
        boolean model = Recognizer.available(this);
        int engine = Prefs.num(this, Prefs.ENGINE, 0);
        if (engine == 0 && !model) engine = 1;
        int ei = engine;
        row(R.drawable.ic_mic, R.string.set_engine, engines[ei], v -> choose(getString(R.string.set_engine), engines, ei, w -> {
            if (w == 0 && !model) {
                explainModel();
                return;
            }
            Prefs.put(this, Prefs.ENGINE, String.valueOf(w));
            rebuild();
        }));
        modelRow();
        understandRows();
        String[] pauses = getResources().getStringArray(R.array.pauses);
        int pi = Recognizer.pauseIndex(this);
        row(R.drawable.ic_timer, R.string.set_pause, pauses[pi], v -> choose(getString(R.string.set_pause), pauses, pi, w -> {
            Prefs.put(this, Prefs.PAUSE, String.valueOf(w));
            rebuild();
        }));
        toggle(R.drawable.ic_call, R.string.set_auto_call, sum(R.string.set_auto_call_sum), "1".equals(Prefs.get(this, "auto_call", "0")),
                on -> Prefs.put(this, "auto_call", on ? "1" : "0"));
    }

    /** מודל ההכתבה: ארוז (גרסה מלאה), יובא מקובץ (אפשר להחליף או למחוק), או חסר (גרסה קלה - ייבוא מקובץ). */
    private void modelRow() {
        boolean imported = Recognizer.imported(this), bundled = Recognizer.bundled(this);
        String state = sum(core.importingModel() ? R.string.set_model_importing
                : imported ? R.string.set_model_imported : bundled ? R.string.set_model_bundled : R.string.set_model_missing);
        anchors.put("model", row(R.drawable.ic_storage, R.string.set_model, state, v -> {
            if (core.importingModel()) {
                notice(getString(R.string.set_model_importing));
            } else if (imported) {
                String[] items = {getString(R.string.set_model_replace), getString(R.string.set_model_delete)};
                choose(getString(R.string.set_model), items, -1, w -> {
                    if (w == 0) chooseModelFile();
                    else confirm(getString(R.string.set_model_delete_q), () -> {
                        core.deleteModel();
                        rebuild();
                        notice(getString(R.string.set_model_deleted));
                    });
                });
            } else if (bundled) {
                notice(getString(R.string.set_model_bundled_help));
            } else {
                explainModel();
            }
        }));
    }

    /**
     * מודלי ההבנה - דיקטה ו-Gemma, שניהם קבצים נפרדים שמייבאים (לא ארוזים): איזה מהם בשימוש, הקובץ של כל אחד, הסדר
     * מול הכללים ("קודם כללים ואז מודל" או "ישר מודל"), וקובץ הכלים של העוזר.
     */
    private void understandRows() {
        boolean tinyHas = TinyModel.available(this), llmHas = LlmModel.available(this);
        boolean tinyOn = tinyHas && Prefs.on(this, Prefs.TINY, true), llmOn = llmHas && Prefs.on(this, Prefs.LLM, true);
        // הסדר במערך: בלי מודל, דיקטה, Gemma, שניהם - סיבית 1 לדיקטה וסיבית 2 ל-Gemma
        String[] models = getResources().getStringArray(R.array.understand_models);
        int mi = (tinyOn ? 1 : 0) + (llmOn ? 2 : 0);
        anchors.put("understand", row(R.drawable.ic_tune, R.string.set_understand, models[mi],
                v -> choose(getString(R.string.set_understand), models, mi, w -> {
                    boolean wantTiny = (w & 1) != 0, wantLlm = (w & 2) != 0;
                    Prefs.set(this, Prefs.TINY, wantTiny);
                    Prefs.set(this, Prefs.LLM, wantLlm);
                    TinyModel.install(this);
                    if (wantTiny) TinyModel.preload();
                    if (wantLlm) LlmModel.preload(this);
                    else LlmModel.release();
                    rebuild();
                    // מודל שנבחר והקובץ שלו עוד לא יובא: ההסבר והייבוא (אחרי הייבוא הוא נכנס לשימוש)
                    if (wantTiny && !tinyHas) explainDicta();
                    else if (wantLlm && !llmHas) explainLlm();
                })));
        dictaRow(tinyHas);
        llmRow(llmHas);
        String[] orders = getResources().getStringArray(R.array.understand_orders);
        int oi = Prefs.on(this, Prefs.ORDER, false) ? 1 : 0;
        row(R.drawable.ic_tune, R.string.set_order, tinyOn || llmOn ? orders[oi] : getString(R.string.set_order_none, orders[oi]),
                v -> choose(getString(R.string.set_order), orders, oi, w -> {
                    Prefs.set(this, Prefs.ORDER, w == 1);
                    rebuild();
                    if (w == 1) notice(getString(R.string.set_order_first_note));
                }));
        toolsRow();
    }

    /** קובץ מודל דיקטה (zip מדף הגרסאות): ייבוא, החלפה ומחיקה. */
    private void dictaRow(boolean has) {
        String state = sum(core.importingTiny() ? R.string.set_dicta_importing : has ? R.string.set_llm_imported : R.string.set_llm_missing);
        anchors.put("tiny", row(R.drawable.ic_storage, R.string.set_dicta, state, v -> {
            if (core.importingTiny()) {
                notice(getString(R.string.set_dicta_importing));
            } else if (has) {
                String[] items = {getString(R.string.set_model_replace), getString(R.string.set_model_delete)};
                choose(getString(R.string.set_dicta), items, -1, w -> {
                    if (w == 0) chooseDictaFile();
                    else confirm(getString(R.string.set_dicta_delete_q), () -> {
                        TinyModel.delete(this);
                        rebuild();
                        notice(getString(R.string.set_model_deleted));
                    });
                });
            } else {
                explainDicta();
            }
        }));
    }

    private void explainDicta() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.set_dicta)
                .setMessage(R.string.set_dicta_help)
                .setPositiveButton(R.string.set_model_pick, (d, w) -> chooseDictaFile())
                .setNeutralButton(R.string.set_model_page, (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + BuildConfig.UPDATE_REPO + "/releases/latest"));
                    if (!Actions.tryStart(this, i)) notice(getString(R.string.no_app_for_action));
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void chooseDictaFile() {
        try {
            pickDicta.launch(new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        } catch (Throwable t) {
            notice(getString(R.string.no_app_for_action));
        }
    }

    private void dictaPicked(Uri uri) {
        if (uri == null) return;
        core.importTiny(uri, err -> {
            if (isDestroyed()) return;
            rebuild();
            notice(err == null ? getString(R.string.set_dicta_done) : getString(R.string.set_dicta_failed, err));
        });
        rebuild();
        notice(getString(R.string.set_dicta_importing));
    }

    /** קובץ מודל Gemma (.litertlm, לא ארוז): ייבוא, החלפה ומחיקה. */
    private void llmRow(boolean has) {
        String state = sum(core.importingLlm() ? R.string.set_llm_importing : has ? R.string.set_llm_imported : R.string.set_llm_missing);
        anchors.put("llm", row(R.drawable.ic_storage, R.string.set_llm, state, v -> {
            if (core.importingLlm()) {
                notice(getString(R.string.set_llm_importing));
            } else if (has) {
                String[] items = {getString(R.string.set_model_replace), getString(R.string.set_model_delete)};
                choose(getString(R.string.set_llm), items, -1, w -> {
                    if (w == 0) chooseLlmFile();
                    else confirm(getString(R.string.set_llm_delete_q), () -> {
                        LlmModel.delete(this);
                        rebuild();
                        notice(getString(R.string.set_model_deleted));
                    });
                });
            } else {
                explainLlm();
            }
        }));
    }

    private void explainLlm() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.set_llm)
                .setMessage(R.string.set_llm_help)
                .setPositiveButton(R.string.set_model_pick, (d, w) -> chooseLlmFile())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** קובץ הכלים של העוזר ({@link ToolBook}): מה בשימוש, ייבוא קובץ מעודכן (באישור) וחזרה לכלים המובנים. */
    private void toolsRow() {
        ToolBook book = ToolBook.current();
        boolean imported = ToolBook.imported();
        String state = getString(imported ? R.string.set_tools_imported : R.string.set_tools_builtin, book.name, book.version);
        anchors.put("tools", row(R.drawable.ic_wand, R.string.set_tools, state, v -> {
            String[] items = imported
                    ? new String[]{getString(R.string.set_tools_import), getString(R.string.set_tools_reset), getString(R.string.set_tools_about)}
                    : new String[]{getString(R.string.set_tools_import), getString(R.string.set_tools_about)};
            choose(getString(R.string.set_tools), items, -1, w -> {
                if (w == 0) {
                    try {
                        pickTools.launch(new String[]{"application/json", "text/plain", "application/octet-stream"});
                    } catch (Throwable t) {
                        notice(getString(R.string.no_app_for_action));
                    }
                } else if (w == items.length - 1) {
                    new MaterialAlertDialogBuilder(this).setTitle(R.string.set_tools).setMessage(R.string.set_tools_help)
                            .setPositiveButton(R.string.ok, null).show();
                } else {
                    confirm(getString(R.string.set_tools_reset_q), () -> {
                        core.setToolBook(null);
                        rebuild();
                        notice(getString(R.string.set_tools_reset_done));
                    });
                }
            });
        }));
    }

    /** קובץ כלים שנבחר: קריאה ברקע, בדיקה, ושאלה עם מה שישתנה - שום דבר לא מוחלף בלי אישור. */
    private void toolsPicked(Uri uri) {
        if (uri == null) return;
        new Thread(() -> {
            String json = null;
            try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                if (in != null) {
                    java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = in.read(b)) > 0 && buf.size() <= ToolBook.MAX_CHARS * 3) buf.write(b, 0, n);
                    if (buf.size() <= ToolBook.MAX_CHARS * 3) json = new String(buf.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
                }
            } catch (Exception ignored) {
                // json נשאר null
            }
            String text = json;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                ToolBook book;
                try {
                    if (text == null) throw new IllegalArgumentException(getString(R.string.tools_file_unreadable));
                    book = ToolBook.candidate(text);
                } catch (RuntimeException e) {
                    new MaterialAlertDialogBuilder(this).setTitle(R.string.set_tools_bad)
                            .setMessage(e instanceof IllegalArgumentException ? e.getMessage() : String.valueOf(e))
                            .setPositiveButton(R.string.ok, null).show();
                    return;
                }
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.set_tools_replace_q)
                        .setMessage(book.summary(ToolBook.current()))
                        .setPositiveButton(R.string.set_tools_replace_yes, (d, w) -> {
                            core.setToolBook(book);
                            rebuild();
                            notice(getString(R.string.set_tools_replaced));
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show();
            });
        }, "tools-book-import").start();
    }

    private void chooseLlmFile() {
        try {
            pickLlm.launch(new String[]{"application/octet-stream", "*/*"});
        } catch (Throwable t) {
            notice(getString(R.string.no_app_for_action));
        }
    }

    private void llmPicked(Uri uri) {
        if (uri == null) return;
        core.importLlm(uri, err -> {
            if (isDestroyed()) return;
            rebuild();
            notice(err == null ? getString(R.string.set_llm_done) : getString(R.string.set_llm_failed, err));
        });
        rebuild();
        notice(getString(R.string.set_llm_importing));
    }

    /** בגרסה הקלה: מה זה המודל, מאיפה מורידים אותו, ובחירת הקובץ. */
    private void explainModel() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.set_model)
                .setMessage(R.string.set_model_help)
                .setPositiveButton(R.string.set_model_pick, (d, w) -> chooseModelFile())
                .setNeutralButton(R.string.set_model_page, (d, w) -> {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + BuildConfig.UPDATE_REPO + "/releases/latest"));
                    if (!Actions.tryStart(this, i)) notice(getString(R.string.no_app_for_action));
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void chooseModelFile() {
        try {
            pickModel.launch(new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
        } catch (Throwable t) {
            notice(getString(R.string.no_app_for_action));
        }
    }

    private void modelPicked(Uri uri) {
        if (uri == null) return;
        core.importModel(uri, err -> {
            if (isDestroyed()) return;
            rebuild();
            notice(err == null ? getString(R.string.model_imported) : getString(R.string.model_import_failed, err));
        });
        rebuild();
        notice(getString(R.string.set_model_importing));
    }

    // ---------- מראה ----------

    private void looks() {
        header(R.string.sec_look, "look");
        String[] themes = getResources().getStringArray(R.array.themes);
        int ti = Math.max(0, Math.min(2, Prefs.num(this, Prefs.THEME, 0)));
        row(R.drawable.ic_moon, R.string.set_theme, themes[ti], v -> choose(getString(R.string.set_theme), themes, ti, w -> {
            Prefs.put(this, Prefs.THEME, String.valueOf(w));
            // AppCompat בונה מחדש את כל המסכים הפתוחים
            App.applyTheme(getApplication());
        }));
        if (DynamicColors.isDynamicColorAvailable()) {
            toggle(R.drawable.ic_palette, R.string.set_dynamic, sum(R.string.set_dynamic_sum), Prefs.on(this, Prefs.DYNAMIC, true), on -> {
                Prefs.set(this, Prefs.DYNAMIC, on);
                App.look++;
                recreate();
            });
        }
        toggle(R.drawable.ic_brightness, R.string.set_awake, sum(R.string.set_awake_sum), Prefs.on(this, Prefs.AWAKE, false),
                on -> Prefs.set(this, Prefs.AWAKE, on));
    }

    // ---------- הפעלה מהירה ----------

    private void quick() {
        header(R.string.sec_quick, "quick");
        boolean held = false;
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                RoleManager rm = getSystemService(RoleManager.class);
                held = rm != null && rm.isRoleHeld(RoleManager.ROLE_ASSISTANT);
            } catch (Throwable ignored) {
            }
        }
        row(R.drawable.ic_spark, R.string.set_assistant, (held ? sum(R.string.on) + " · " : "") + sum(R.string.set_assistant_sum),
                v -> new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.set_assistant)
                        .setMessage(R.string.set_assistant_help)
                        .setPositiveButton(R.string.set_continue, (d, w) -> Actions.openSettings(this, "assistant"))
                        .setNegativeButton(R.string.cancel, null)
                        .show());
        if (KeyService.running()) {
            toggle(R.drawable.ic_accessibility, R.string.set_keys, sum(R.string.set_keys_sum), Prefs.on(this, Prefs.KEYS, true),
                    on -> Prefs.set(this, Prefs.KEYS, on));
            String[] keys = getResources().getStringArray(R.array.keys);
            int ki = "down".equals(Prefs.get(this, Prefs.KEY, "up")) ? 1 : 0;
            row(0, R.string.set_key, keys[ki], v -> choose(getString(R.string.set_key), keys, ki, w -> {
                Prefs.put(this, Prefs.KEY, w == 1 ? "down" : "up");
                rebuild();
            }));
        } else {
            row(R.drawable.ic_accessibility, R.string.set_keys, sum(R.string.set_keys_off), v -> restrictedThen("accessibility"));
        }
        row(R.drawable.ic_apps, R.string.set_tile, sum(R.string.set_tile_sum), v -> Actions.pin(this, "tile", this::notice));
        row(R.drawable.ic_home, R.string.set_widget, sum(R.string.set_widget_sum), v -> Actions.pin(this, "widget", this::notice));
        toggle(R.drawable.ic_bolt, R.string.set_ready, sum(R.string.set_ready_sum), Prefs.on(this, Prefs.READY, false), on -> {
            Prefs.set(this, Prefs.READY, on);
            if (on) {
                ReadyService.start(this);
                if (Build.VERSION.SDK_INT >= 33) ask(new String[]{Manifest.permission.POST_NOTIFICATIONS}, null);
            } else {
                ReadyService.stop(this);
            }
        });
    }

    /** אנדרואיד 13+: לאפליקציה שהותקנה מקובץ, נגישות וגישה להתראות חסומות עד שמאשרים "הגדרות מוגבלות". */
    private void restrictedThen(String key) {
        if (Build.VERSION.SDK_INT < 33) {
            Actions.openSettings(this, key);
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.set_restricted_title)
                .setMessage(R.string.set_restricted)
                .setPositiveButton(R.string.set_continue, (d, w) -> Actions.openSettings(this, key))
                .setNeutralButton(R.string.perm_open_settings, (d, w) -> Actions.openSettings(this, "app"))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ---------- גישה והרשאות ----------

    private void access() {
        header(R.string.sec_access, "access");
        boolean notif = NotificationManagerCompat.getEnabledListenerPackages(this).contains(getPackageName());
        row(R.drawable.ic_notifications, R.string.set_notif_access, (notif ? sum(R.string.granted) : sum(R.string.not_granted))
                + " · " + sum(R.string.set_notif_access_sum), v -> {
            if (notif) Actions.openSettings(this, "notif_access");
            else restrictedThen("notif_access");
        });
        NotificationManager nm = getSystemService(NotificationManager.class);
        boolean dnd = nm != null && nm.isNotificationPolicyAccessGranted();
        row(R.drawable.ic_dnd, R.string.set_dnd_access, sum(dnd ? R.string.granted : R.string.not_granted),
                v -> Actions.openSettings(this, "dnd_access"));
        row(R.drawable.ic_brightness, R.string.set_write_settings, sum(Settings.System.canWrite(this) ? R.string.granted : R.string.not_granted),
                v -> Actions.openSettings(this, "write_settings"));
        perm(R.drawable.ic_contacts, R.string.perm_g_contacts, Env.CONTACTS);
        perm(R.drawable.ic_call, R.string.perm_g_phone, Env.PHONE);
        perm(R.drawable.ic_history, R.string.perm_g_calllog, Env.CALLLOG);
        perm(R.drawable.ic_sms, R.string.perm_g_sms, Env.SMS);
        perm(R.drawable.ic_calendar, R.string.perm_g_calendar, Env.CALENDAR);
        perm(R.drawable.ic_location, R.string.perm_g_location, Env.LOCATION);
        perm(R.drawable.ic_mic, R.string.perm_g_mic, Env.MIC);
        if (Build.VERSION.SDK_INT >= 33) perm(R.drawable.ic_notifications, R.string.perm_g_notify, Env.NOTIFY);
    }

    private void perm(int icon, int title, String key) {
        boolean g = AndroidEnv.granted(this, key);
        row(icon, title, sum(g ? R.string.granted : R.string.set_tap_to_grant), v -> {
            if (g) {
                Actions.openSettings(this, "app");
                return;
            }
            ask(AndroidEnv.permissions(key), () -> {
                // בלי חלון בכלל = ההרשאה נחסמה לצמיתות: לפרטי האפליקציה
                if (!AndroidEnv.granted(this, key) && SystemClock.elapsedRealtime() - permAskedAt < 400) {
                    notice(getString(R.string.perm_denied_forever));
                    Actions.openSettings(this, "app");
                }
            });
        });
    }

    private void ask(String[] p, Runnable then) {
        if (p.length == 0) return;
        afterPerms = then;
        permAskedAt = SystemClock.elapsedRealtime();
        perms.launch(p);
    }

    // ---------- מקום וזמנים ----------

    private void places() {
        header(R.string.sec_places, "places");
        int city = Math.max(0, Math.min(Places.count() - 1, Prefs.num(this, "city", 0)));
        anchors.put("city", row(R.drawable.ic_location, R.string.set_city, Places.city(city), v -> chooseCity(city)));
        String[] candles = Places.candleOptions();
        int ci = Math.max(0, Math.min(candles.length - 1, Prefs.num(this, "candles", 0)));
        row(R.drawable.ic_sun, R.string.set_candles, candles[ci], v -> choose(getString(R.string.set_candles), candles, ci, w -> {
            Prefs.put(this, "candles", String.valueOf(w));
            rebuild();
        }));
        String home = Prefs.get(this, "home_address", "");
        row(R.drawable.ic_navigation, R.string.set_home, home.isEmpty() ? sum(R.string.set_home_none) : home,
                v -> input(getString(R.string.set_home), getString(R.string.set_home_hint), home, s -> {
                    Prefs.put(this, "home_address", s.isEmpty() ? null : s);
                    rebuild();
                }));
        // אפליקציית הניווט: הרשימה נבנית ממה שמותקן (כל מי שמקבל יעד)
        List<Env.App> navs = AndroidEnv.navApps(this);
        if (!navs.isEmpty()) {
            String cur = Prefs.get(this, NavApps.PREF, "");
            String[] labels = new String[navs.size() + 1];
            labels[0] = getString(R.string.set_nav_auto);
            int sel = 0;
            for (int i = 0; i < navs.size(); i++) {
                labels[i + 1] = navs.get(i).label;
                if (navs.get(i).pkg.equals(cur)) sel = i + 1;
            }
            int si = sel;
            row(R.drawable.ic_navigation, R.string.set_nav_app, labels[si], v -> choose(getString(R.string.set_nav_app), labels, si, w -> {
                Prefs.put(this, NavApps.PREF, w == 0 ? null : navs.get(w - 1).pkg);
                rebuild();
            }));
        }

        View first = null;
        for (Uri u : Books.uris(this)) {
            String name = Books.name(this, u);
            View r = row(R.drawable.ic_book, name, getString(R.string.set_zim), v -> confirm(getString(R.string.set_zim_remove_q, name), () -> {
                Books.remove(this, u);
                Books.closeAll();
                rebuild();
            }));
            if (first == null) first = r;
        }
        View add = row(R.drawable.ic_add, R.string.set_zim_add, sum(R.string.set_zim_help), v -> {
            try {
                pickZim.launch(new String[]{"*/*"});
            } catch (Throwable t) {
                notice(getString(R.string.no_app_for_action));
            }
        });
        anchors.put("zim", first != null ? first : add);

        boolean minyan = installed(Minyanim.PKG);
        row(R.drawable.ic_schedule, R.string.set_minyan, sum(minyan ? R.string.set_minyan_sum : R.string.set_minyan_missing), v -> {
            Intent i = minyan ? Minyanim.open(this, -1) : null;
            if (i == null || !Actions.tryStart(this, i)) notice(getString(R.string.set_minyan_missing));
        });
    }

    private void chooseCity(int current) {
        String[] cities = Places.cities();
        String[] items = new String[cities.length + 1];
        items[0] = getString(R.string.set_city_here);
        System.arraycopy(cities, 0, items, 1, cities.length);
        choose(getString(R.string.set_city), items, current + 1, w -> {
            if (w > 0) {
                Prefs.put(this, "city", String.valueOf(w - 1));
                rebuild();
                return;
            }
            ask(AndroidEnv.permissions(Env.LOCATION), () -> {
                double[] l = core.env.lastLocation();
                if (l == null) {
                    notice("המיקום עוד לא ידוע. אפשר לומר לעוזר \"איפה אני\", או לבחור עיר מהרשימה.");
                    return;
                }
                int idx = (int) Places.nearest(l[0], l[1])[0];
                Prefs.put(this, "city", String.valueOf(idx));
                rebuild();
                notice(getString(R.string.set_city_found, Places.city(idx)));
            });
        });
    }

    private void zimPicked(Uri uri) {
        if (uri == null) return;
        notice(getString(R.string.set_zim_checking));
        new Thread(() -> {
            String err = Books.add(getApplicationContext(), uri);
            main.post(() -> {
                if (isFinishing()) return;
                Books.closeAll();
                rebuild();
                notice(err == null ? getString(R.string.set_zim_added) : err);
            });
        }, "zim").start();
    }

    // ---------- בטיחות ----------

    private void safety() {
        header(R.string.sec_safety, "safety");
        String em = Prefs.get(this, "emergency", "");
        String shown = em.isEmpty() ? sum(R.string.set_emergency_none) : em.startsWith("|") ? em.substring(1) : em.replace("|", " · ");
        anchors.put("emergency", row(R.drawable.ic_emergency, R.string.set_emergency, shown, v -> {
            String[] items = {getString(R.string.set_emergency_pick), getString(R.string.set_emergency_type), getString(R.string.set_emergency_clear)};
            choose(getString(R.string.set_emergency), items, -1, w -> {
                if (w == 0) {
                    try {
                        pickContact.launch(new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI));
                    } catch (Throwable t) {
                        notice(getString(R.string.no_app_for_action));
                    }
                } else if (w == 1) {
                    input(getString(R.string.set_emergency), "050-0000000", "", s -> {
                        if (s.replaceAll("[^0-9]", "").length() < 3) return;
                        Prefs.put(this, "emergency", "|" + s);
                        rebuild();
                    });
                } else {
                    Prefs.put(this, "emergency", null);
                    rebuild();
                }
            });
        }));

        boolean guard = Prefs.on(this, Prefs.GUARD, false);
        anchors.put("guard", toggle(R.drawable.ic_shield, R.string.set_guard, sum(R.string.set_guard_sum), guard, on -> {
            Prefs.set(this, Prefs.GUARD, on);
            if (on) {
                // SMS עם מילת קוד; מספר המתקשר (אנדרואיד 9+) - רק עם הרשאת מצב טלפון ויומן שיחות
                ask(new String[]{Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG}, null);
            } else {
                rebuild();
            }
        }));
        if (guard) {
            String code = Prefs.get(this, Prefs.GUARD_CODE, "");
            row(R.drawable.ic_lock, R.string.set_guard_code, code.isEmpty() ? "—" : code,
                    v -> input(getString(R.string.set_guard_code), getString(R.string.set_guard_code), code, s -> {
                        Prefs.put(this, Prefs.GUARD_CODE, s.isEmpty() ? null : s);
                        rebuild();
                    }));
            toggle(R.drawable.ic_call, R.string.set_guard_calls, null, Prefs.on(this, Prefs.GUARD_CALLS, true),
                    on -> Prefs.set(this, Prefs.GUARD_CALLS, on));
        }

        boolean night = Prefs.on(this, "night", false);
        int from = Prefs.num(this, "night_from", 23 * 60), to = Prefs.num(this, "night_to", 7 * 60);
        toggle(R.drawable.ic_moon, R.string.set_night, sum(R.string.set_night_sum) + " · " + hm(to) + "–" + hm(from), night, on -> {
            Prefs.set(this, "night", on);
            Night.apply(this);
            rebuild();
        });
        if (night) {
            row(R.drawable.ic_schedule, R.string.set_night_from, hm(from), v -> time(R.string.set_night_from, from, m -> {
                Prefs.put(this, "night_from", String.valueOf(m));
                Night.apply(this);
                rebuild();
            }));
            row(R.drawable.ic_schedule, R.string.set_night_to, hm(to), v -> time(R.string.set_night_to, to, m -> {
                Prefs.put(this, "night_to", String.valueOf(m));
                Night.apply(this);
                rebuild();
            }));
        }
    }

    private void contactPicked(ActivityResult r) {
        if (r.getResultCode() != RESULT_OK || r.getData() == null || r.getData().getData() == null) return;
        String[] cols = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER};
        try (Cursor c = getContentResolver().query(r.getData().getData(), cols, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String name = c.getString(0), num = c.getString(1);
                if (num != null) {
                    Prefs.put(this, "emergency", (name == null ? "" : name.replace("|", " ")) + "|" + num);
                    rebuild();
                }
            }
        } catch (Throwable t) {
            notice(getString(R.string.action_failed));
        }
    }

    // ---------- הפקודות שלי ----------

    private void commands() {
        header(R.string.sec_commands, "commands");
        List<Commands.Cmd> cmds = Commands.load(core.env);
        if (cmds.isEmpty()) row(R.drawable.ic_info, getString(R.string.cmd_empty), null, null);
        for (Commands.Cmd c : cmds) {
            String names = c.names.isEmpty() ? getString(R.string.cmd_no_name) : String.join(" / ", c.names);
            row(R.drawable.ic_wand, names, c.what(), v -> commandMenu(c));
        }
        row(R.drawable.ic_add, R.string.set_command_add, sum(R.string.set_commands_sum), v -> addCommand());
        row(R.drawable.ic_help, R.string.set_macro, sum(R.string.set_macro_sum), v -> new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.set_macro)
                .setMessage(R.string.macro_help)
                .setPositiveButton(R.string.ok, null)
                .show());
    }

    private void commandMenu(Commands.Cmd c) {
        String[] items = {getString(R.string.rename), getString(R.string.add_name), getString(R.string.say_name), getString(R.string.delete)};
        choose(c.names.isEmpty() ? c.label : c.names.get(0), items, -1, w -> {
            if (w == 0) {
                String cur = c.names.isEmpty() ? "" : c.names.get(0);
                input(getString(R.string.rename), getString(R.string.cmd_name_hint), cur, s -> {
                    if (s.isEmpty() || s.equals(cur)) return;
                    String problem = Commands.nameProblem(Commands.load(core.env), null, s);
                    if (problem != null) {
                        notice(problem);
                        return;
                    }
                    Commands.Cmd fresh = Commands.byId(Commands.load(core.env), c.id);
                    if (fresh == null) return;
                    if (fresh.names.isEmpty()) fresh.names.add(Commands.clean(s));
                    else fresh.names.set(0, Commands.clean(s));
                    Commands.put(core.env, fresh);
                    rebuild();
                });
            } else if (w == 1) {
                input(getString(R.string.add_name), getString(R.string.cmd_name_hint), "", s -> {
                    if (s.isEmpty()) return;
                    String problem = Commands.nameProblem(Commands.load(core.env), c, s);
                    if (problem != null) {
                        notice(problem);
                        return;
                    }
                    Commands.addName(core.env, c.id, s);
                    rebuild();
                });
            } else if (w == 2) {
                // מתן שם בקול: המשפט הבא שנאמר במסך השיחה נשמר כשם, בדיוק כמו שההכתבה שמעה אותו
                core.askOnReturn(Commands.nameRequest(Commands.load(core.env), c));
                android.widget.Toast.makeText(this, R.string.set_say_name_help, android.widget.Toast.LENGTH_LONG).show();
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
                finish();
            } else {
                confirm(getString(R.string.delete) + ": " + c.what() + "?", () -> {
                    Commands.remove(core.env, c.id);
                    rebuild();
                });
            }
        });
    }

    private void addCommand() {
        String[] types = getResources().getStringArray(R.array.cmd_types);
        choose(getString(R.string.cmd_type_title), types, -1, w -> {
            if (w == 0) pickApp();
            else if (w == 1) pickShortcutApp();
            else if (w == 2) input(getString(R.string.cmd_macro_title), getString(R.string.set_macro), "", macro -> {
                if (macro.isEmpty()) return;
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.cmd_macro_reply_q)
                        .setPositiveButton(R.string.yes, (d, x) -> nameNew(cmd(Commands.MACRO, macro, macro, Commands.REST | Commands.REPLY), macro))
                        .setNegativeButton(R.string.no, (d, x) -> nameNew(cmd(Commands.MACRO, macro, macro, Commands.REST), macro))
                        .show();
            });
            else input(getString(R.string.cmd_request_title), getString(R.string.cmd_request_hint), "", req -> {
                if (!req.isEmpty()) nameNew(cmd(Commands.REQUEST, req, req, 0), "");
            });
        });
    }

    private static Commands.Cmd cmd(int type, String target, String label, int flags) {
        Commands.Cmd c = new Commands.Cmd();
        c.type = type;
        c.target = target;
        c.label = label;
        c.flags = flags;
        return c;
    }

    private void pickApp() {
        List<Env.App> apps = new ArrayList<>(core.env.apps());
        if (apps.isEmpty()) {
            notice(getString(R.string.set_no_commands_app));
            return;
        }
        Collections.sort(apps, (a, b) -> a.label.compareToIgnoreCase(b.label));
        String[] labels = new String[apps.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = apps.get(i).label;
        choose(getString(R.string.cmd_type_title), labels, -1, w -> {
            Env.App a = apps.get(w);
            nameNew(cmd(Commands.APP, a.pkg, a.label, 0), a.label);
        });
    }

    private void pickShortcutApp() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> l = pm.queryIntentActivities(new Intent(Intent.ACTION_CREATE_SHORTCUT), 0);
        List<ResolveInfo> ok = new ArrayList<>();
        for (ResolveInfo r : l) if (r.activityInfo != null && !getPackageName().equals(r.activityInfo.packageName)) ok.add(r);
        if (ok.isEmpty()) {
            notice(getString(R.string.set_no_shortcuts));
            return;
        }
        String[] labels = new String[ok.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = String.valueOf(ok.get(i).loadLabel(pm));
        choose(getString(R.string.cmd_type_title), labels, -1, w -> {
            ResolveInfo r = ok.get(w);
            Intent i = new Intent(Intent.ACTION_CREATE_SHORTCUT)
                    .setComponent(new ComponentName(r.activityInfo.packageName, r.activityInfo.name));
            try {
                pickShortcut.launch(i);
            } catch (Throwable t) {
                notice(getString(R.string.set_shortcut_failed));
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void shortcutPicked(ActivityResult r) {
        Intent data = r.getData();
        if (r.getResultCode() != RESULT_OK || data == null) return;
        Intent target = data.getParcelableExtra(Intent.EXTRA_SHORTCUT_INTENT);
        String name = data.getStringExtra(Intent.EXTRA_SHORTCUT_NAME);
        String uri = safeShortcut(target);
        if (uri == null) {
            notice(getString(R.string.set_shortcut_failed));
            return;
        }
        String label = name == null || name.trim().isEmpty() ? getString(R.string.app_name) : name.trim();
        nameNew(cmd(Commands.SHORTCUT, uri, Commands.clean(label), 0), label);
    }

    /** קיצור דרך שמותר לשמור: בלי הרשאות לקבצים, בלי selector, ולא מסך של העוזר עצמו. */
    private String safeShortcut(Intent i) {
        if (i == null) return null;
        i.setSelector(null);
        i.setClipData(null);
        i.setFlags(i.getFlags() & ~(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION));
        ComponentName cn = i.getComponent();
        String pkg = cn != null ? cn.getPackageName() : i.getPackage();
        if (getPackageName().equals(pkg)) return null;
        return i.toUri(Intent.URI_INTENT_SCHEME);
    }

    /** שם לפקודה חדשה; שם תפוס או שמור - מבקשים שוב. */
    private void nameNew(Commands.Cmd c, String suggest) {
        input(getString(R.string.cmd_name_title), getString(R.string.cmd_name_hint), suggest, s -> {
            if (s.isEmpty()) return;
            String problem = Commands.nameProblem(Commands.load(core.env), null, s);
            if (problem != null) {
                notice(problem);
                nameNew(c, s);
                return;
            }
            c.names.clear();
            c.names.add(Commands.clean(s));
            if (Commands.add(core.env, c) == null) {
                notice("אפשר לשמור עד " + Commands.MAX_COMMANDS + " פקודות.");
                return;
            }
            rebuild();
            notice(getString(R.string.cmd_saved, Commands.clean(s)));
        });
    }

    // ---------- מידע ----------

    private void info() {
        header(R.string.sec_info, "info");
        row(R.drawable.ic_update, R.string.set_update, getString(R.string.set_version, BuildConfig.VERSION_NAME),
                v -> UpdateFlow.check(this, true));
        toggle(R.drawable.ic_refresh, R.string.set_update_auto, null, Prefs.on(this, Prefs.UPDATE_AUTO, true),
                on -> Prefs.set(this, Prefs.UPDATE_AUTO, on));
        row(R.drawable.ic_share, R.string.set_log, sum(R.string.set_log_sum), v -> exportLog());
        row(R.drawable.ic_delete, R.string.set_history, null, v -> confirm(getString(R.string.set_history_q), () -> {
            core.clear();
            Diag.clear(this);
            notice(getString(R.string.cleared));
        }));
        row(R.drawable.ic_info, R.string.set_about, null, v -> UpdateFlow.about(this));
    }

    /** "ייצוא יומן": קובץ טקסט אחד עם כל מה שצריך לבירור תקלה ({@link Diag#export}), ושיתוף שלו. */
    private void exportLog() {
        notice(getString(R.string.set_log_making));
        List<Entry> history = core.snapshot();
        new Thread(() -> {
            File f = Diag.export(getApplicationContext(), history);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (f == null) {
                    notice(getString(R.string.set_log_failed));
                    return;
                }
                Uri u = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
                Intent send = new Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_STREAM, u)
                        .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.set_log_subject, BuildConfig.VERSION_NAME))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                send.setClipData(ClipData.newRawUri(f.getName(), u));
                try {
                    startActivity(Intent.createChooser(send, getString(R.string.set_log_share)));
                } catch (ActivityNotFoundException e) {
                    notice(getString(R.string.no_app_for_action));
                }
            });
        }, "log-export").start();
    }

    // ---------- דיאלוגים ----------

    private void choose(CharSequence title, String[] items, int checked, Pick p) {
        MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(this).setTitle(title);
        if (checked >= 0) {
            b.setSingleChoiceItems(items, checked, (d, w) -> {
                d.dismiss();
                p.on(w);
            });
        } else {
            b.setItems(items, (d, w) -> p.on(w));
        }
        b.setNegativeButton(R.string.cancel, null).show();
    }

    private void input(CharSequence title, CharSequence hint, String value, Text t) {
        View v = LayoutInflater.from(this).inflate(R.layout.dialog_input, list, false);
        TextInputLayout field = v.findViewById(R.id.field);
        TextInputEditText edit = v.findViewById(R.id.value);
        field.setHint(hint);
        if (value != null) {
            edit.setText(value);
            edit.setSelection(value.length());
        }
        AlertDialog d = new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setView(v)
                .setPositiveButton(R.string.save, (x, w) -> t.on(edit.getText() == null ? "" : edit.getText().toString().trim()))
                .setNegativeButton(R.string.cancel, null)
                .create();
        edit.setOnEditorActionListener((tv, id, ev) -> {
            if (id == EditorInfo.IME_ACTION_DONE) {
                d.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
                return true;
            }
            return false;
        });
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.setOnShowListener(x -> edit.requestFocus());
        d.show();
    }

    private void confirm(CharSequence message, Runnable yes) {
        new MaterialAlertDialogBuilder(this)
                .setMessage(message)
                .setPositiveButton(R.string.ok, (d, w) -> yes.run())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void time(int title, int minutes, Pick p) {
        MaterialTimePicker tp = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H)
                .setHour(minutes / 60)
                .setMinute(minutes % 60)
                .setTitleText(title)
                .build();
        tp.addOnPositiveButtonClickListener(v -> p.on(tp.getHour() * 60 + tp.getMinute()));
        tp.show(getSupportFragmentManager(), "time");
    }

    // ---------- עזרים ----------

    private static int indexOf(String[] a, String v, int def) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(v)) return i;
        return def;
    }

    private static float parse(String s, float def) {
        try {
            return Float.parseFloat(s);
        } catch (Exception e) {
            return def;
        }
    }

    private static String hm(int minutes) {
        return String.format(Locale.ROOT, "%d:%02d", (minutes / 60) % 24, minutes % 60);
    }

    private boolean installed(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
