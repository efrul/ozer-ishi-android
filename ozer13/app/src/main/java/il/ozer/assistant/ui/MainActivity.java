package il.ozer.assistant.ui;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.core.content.IntentCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import il.ozer.assistant.R;
import il.ozer.assistant.core.Reply;
import il.ozer.assistant.core.Tools;
import il.ozer.assistant.core.Txt;
import il.ozer.assistant.sys.Entry;
import il.ozer.assistant.sys.Prefs;
import il.ozer.assistant.sys.Recorder;
import il.ozer.assistant.sys.Updater;

/** מסך השיחה: פס עליון, רצף הבקשות והתשובות, לוח ההקשבה ושורת הבקשה. */
public final class MainActivity extends BaseActivity implements ChatAdapter.Host {
    /** מקיצורי הדרך (shortcuts.xml). */
    public static final String ACTION_LISTEN = "il.ozer.assistant.LISTEN";
    public static final String ACTION_ASK = "il.ozer.assistant.ASK";
    public static final String EXTRA_TEXT = "text";
    /** לחיצה על התראה של כלל שפעל בלי מסך ({@code Notify.rule}): EXTRA_ENTRY = הכרטיס, EXTRA_TEXT = הבקשה של הכלל. */
    public static final String ACTION_RULE = "il.ozer.assistant.RULE", EXTRA_ENTRY = "entry";

    private MaterialToolbar toolbar;
    private View appbar;
    private boolean lifted;
    private android.animation.ValueAnimator liftAnim;
    private RecyclerView list;
    private LinearLayoutManager lm;
    private ChatAdapter adapter;
    private FloatingActionButton down;
    private MenuItem speakItem;
    private int shown;
    private boolean listenOnResume;
    private long ruleEntry;
    private String ruleText;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refreshSubtitle();
            if (Recorder.recording()) handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        toolbar = findViewById(R.id.toolbar);
        appbar = findViewById(R.id.appbar);
        setSupportActionBar(toolbar);

        list = findViewById(R.id.list);
        lm = new LinearLayoutManager(this);
        list.setLayoutManager(lm);
        adapter = new ChatAdapter(core.entries(), this);
        list.setAdapter(adapter);
        shown = core.entries().size();
        updateStack();
        down = findViewById(R.id.down);
        down.setOnClickListener(v -> scrollToEnd(true));
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                updateDown();
                updateLift();
            }
        });

        bindDock();
        applyInsets();
        if (!adapter.empty()) list.post(() -> scrollToEnd(false));
        handleIntent(getIntent());
        if (b == null) firstRun();
    }

    private void applyInsets() {
        View root = findViewById(R.id.root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            Insets bars = wi.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = wi.getInsets(WindowInsetsCompat.Type.ime());
            // הפס העליון מתחיל מתחת לשורת המצב, כדי שהגוון שלו יכסה גם אותה
            v.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, ime.bottom));
            appbar.setPadding(0, bars.top, 0, 0);
            return WindowInsetsCompat.CONSUMED;
        });
        // מסך רחב (טאבלט, מסך מתקפל): התוכן לא נמתח מקצה לקצה
        root.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            int w = r - l;
            if (w == or - ol) return;
            int max = getResources().getDimensionPixelSize(R.dimen.max_content_width);
            int pad = getResources().getDimensionPixelSize(R.dimen.screen_pad);
            int side = Math.max(0, (w - v.getPaddingLeft() - v.getPaddingRight() - max) / 2);
            list.setPaddingRelative(pad + side, list.getPaddingTop(), pad + side, list.getPaddingBottom());
            int dp = getResources().getDimensionPixelSize(R.dimen.dock_pad);
            dock.setPaddingRelative(dp + side, dock.getPaddingTop(), dp + side, dock.getPaddingBottom());
        });
    }

    private void firstRun() {
        if (!Prefs.on(this, Prefs.ONBOARDED, false)) {
            Prefs.set(this, Prefs.ONBOARDED, true);
            // תזכורות ושעונים צריכים הרשאת התראות (אנדרואיד 13+) - מבקשים פעם אחת, בפתיחה הראשונה
            if (Build.VERSION.SDK_INT >= 33) {
                askPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, null, null);
            }
        } else if (Updater.due(this)) {
            UpdateFlow.check(this, false);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent i) {
        if (i == null) return;
        String a = i.getAction();
        if (ACTION_LISTEN.equals(a)) {
            listenOnResume = true;
        } else if (ACTION_ASK.equals(a)) {
            String t = i.getStringExtra(EXTRA_TEXT);
            if (t != null && !t.trim().isEmpty()) core.ask(t, false, "קיצור דרך");
        } else if (ACTION_RULE.equals(a)) {
            // מתבצע ב-onResume, כשהמסך כבר רשום כמאזין
            ruleEntry = i.getLongExtra(EXTRA_ENTRY, 0);
            ruleText = i.getStringExtra(EXTRA_TEXT);
        } else if (Intent.ACTION_VIEW.equals(a) || Intent.ACTION_SEND.equals(a)) {
            // קובץ שנפתח או שותף עם העוזר: zip = מודל ההכתבה (לגרסה הקלה) או מודל דיקטה, אחרת JSON - כרטיסי כלים
            // או קובץ הכלים של העוזר (המוח מבחין ושואל לפני שמשהו נשמר)
            Uri u = Intent.ACTION_SEND.equals(a) ? IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri.class) : i.getData();
            if (u != null && isZip(i.getType(), u)) core.zipIsDicta(u, dicta -> {
                if (dicta) importDicta(u);
                else importModel(u);
            });
            else if (u != null) importTools(u);
        }
        // לא לחזור על אותה פעולה אחרי סיבוב מסך
        i.setAction(Intent.ACTION_MAIN);
    }

    private boolean isZip(String type, Uri u) {
        if (type == null) {
            try {
                type = getContentResolver().getType(u);
            } catch (Exception ignored) {
                // לפי הכתובת
            }
        }
        if (type != null && type.contains("zip")) return true;
        String p = u.getLastPathSegment();
        return p != null && p.toLowerCase(Locale.ROOT).endsWith(".zip");
    }

    /** מודל ההכתבה מקובץ zip: נבדק ונטען לניסיון לפני שהוא מחליף משהו, ובסוף - כרטיס עם התוצאה. */
    private void importModel(Uri u) {
        core.post(new Reply(getString(R.string.model_importing)).icon("mic"));
        core.importModel(u, err -> core.post(err == null ? new Reply(getString(R.string.model_imported)).icon("mic")
                : Reply.fail(getString(R.string.model_import_failed, err)).icon("mic")));
    }

    /** מודל דיקטה מקובץ zip: נבדק ונטען לניסיון לפני שהוא מחליף משהו, ובסוף - כרטיס עם התוצאה. */
    private void importDicta(Uri u) {
        core.post(new Reply(getString(R.string.set_dicta_importing)).icon("settings"));
        core.importTiny(u, err -> core.post(err == null ? new Reply(getString(R.string.set_dicta_done)).icon("settings")
                : Reply.fail(getString(R.string.set_dicta_failed, err)).icon("settings")));
    }

    /** קריאה ברקע (עד {@link Tools#MAX_CHARS} תווים), ואז המוח בודק את הכרטיסים ושואל אם להוסיף - שום דבר לא נשמר בלי אישור. */
    private void importTools(Uri u) {
        ContentResolver cr = getContentResolver();
        new Thread(() -> {
            String name = null, json = null;
            try (Cursor c = cr.query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst()) name = c.getString(0);
            } catch (Exception ignored) {
                // אין שם - לפי הכתובת
            }
            try (InputStream in = cr.openInputStream(u)) {
                if (in != null) {
                    ByteArrayOutputStream buf = new ByteArrayOutputStream();
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = in.read(b)) > 0 && buf.size() <= Tools.MAX_CHARS * 3) buf.write(b, 0, n);
                    if (buf.size() <= Tools.MAX_CHARS * 3) json = new String(buf.toByteArray(), StandardCharsets.UTF_8);
                }
            } catch (Exception ignored) {
                // json נשאר null
            }
            String fileName = name != null ? name : u.getLastPathSegment();
            String text = json;
            runOnUiThread(() -> {
                if (text == null) core.post(Reply.fail(getString(R.string.tools_file_unreadable)));
                else core.offerTools(fileName, text);
            });
        }, "tools-import").start();
    }

    @Override
    protected void onStart() {
        super.onStart();
        // ייתכן שהשיחה השתנתה בזמן שהמסך לא היה פעיל (חלון מהיר, תשובה ממאקרו)
        if (shown != core.entries().size()) {
            shown = core.entries().size();
            adapter.notifyDataSetChanged();
            updateStack();
            list.post(() -> scrollToEnd(false));
        } else {
            adapter.notifyDataSetChanged();
        }
        refreshSubtitle();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        core.preload();
        String ask = core.takeAskOnReturn();
        if (ruleText != null) {
            String t = ruleText;
            ruleText = null;
            core.runWaiting(ruleEntry, t, this);
        } else if (ask != null) {
            core.ask(ask, true, "אחרי חזרה למסך");
        } else if (listenOnResume) {
            listenOnResume = false;
            startListening();
        }
        if (Recorder.recording()) handler.post(tick);
        refreshSpeakItem();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    @Override
    void hideForScreen() {
        moveTaskToBack(true);
    }

    // ---------- תפריט ----------

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main, menu);
        speakItem = menu.findItem(R.id.m_speak);
        refreshSpeakItem();
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.m_speak) {
            if (core.speaking()) {
                core.stopSpeaking();
            } else {
                boolean never = "never".equals(Prefs.get(this, Prefs.SPEAK, "voice"));
                Prefs.put(this, Prefs.SPEAK, never ? "voice" : "never");
                notice(never ? R.string.speak_on : R.string.speak_off);
            }
            refreshSpeakItem();
            return true;
        }
        if (id == R.id.m_help) {
            core.ask("עזרה", false, "כפתור עזרה");
            return true;
        }
        if (id == R.id.m_clear) {
            clearChat();
            return true;
        }
        if (id == R.id.m_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        if (id == R.id.m_update) {
            UpdateFlow.check(this, true);
            return true;
        }
        if (id == R.id.m_about) {
            UpdateFlow.about(this);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void refreshSpeakItem() {
        if (speakItem == null) return;
        boolean speaking = core.speaking();
        boolean never = "never".equals(Prefs.get(this, Prefs.SPEAK, "voice"));
        speakItem.setIcon(speaking ? R.drawable.ic_stop : never ? R.drawable.ic_volume_off : R.drawable.ic_volume_up);
        speakItem.setTitle(speaking ? R.string.stop_speaking : never ? R.string.speak_off : R.string.speak_on);
    }

    private void clearChat() {
        if (core.entries().isEmpty()) return;
        List<Entry> old = core.snapshot();
        core.clear();
        Snackbar s = Snackbar.make(findViewById(R.id.root), R.string.cleared, Snackbar.LENGTH_LONG)
                .setAction(R.string.undo, v -> core.restore(old));
        s.setAnchorView(dock);
        s.show();
    }

    // ---------- מקשים ----------

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOICE_ASSIST || keyCode == KeyEvent.KEYCODE_SEARCH) {
            if (listening()) cancelListening();
            else startListening();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ---------- השיחה ----------

    @Override
    public void onHistory(int index, boolean added) {
        int size = core.entries().size();
        if (index < 0 || index >= size) {
            adapter.notifyDataSetChanged();
        } else if (added) {
            if (size == shown + 1 && shown > 0) adapter.notifyItemInserted(index);
            else adapter.notifyDataSetChanged();
        } else {
            adapter.notifyItemChanged(index);
        }
        shown = size;
        updateStack();
        if (index >= 0 && index == size - 1) reveal(index, !added);
        updateDown();
        list.post(this::updateLift);
    }

    @Override
    public void onState() {
        super.onState();
        refreshSubtitle();
        refreshSpeakItem();
        if (Recorder.recording()) {
            handler.removeCallbacks(tick);
            handler.post(tick);
        }
    }

    private void refreshSubtitle() {
        if (getSupportActionBar() != null) getSupportActionBar().setSubtitle(subtitle());
    }

    private String subtitle() {
        if (Recorder.recording()) {
            long s = (System.currentTimeMillis() - Recorder.startedAt()) / 1000;
            return "מקליט " + s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
        }
        if (core.busy()) return getString(R.string.state_thinking);
        if (core.speaking()) return getString(R.string.state_speaking);
        return core.mode();
    }

    private void updateStack() {
        // שיחה ריקה - מסך הפתיחה בראש; אחרת - התשובות צמודות לשורת הבקשה
        boolean fromEnd = !adapter.empty();
        if (lm.getStackFromEnd() != fromEnd) lm.setStackFromEnd(fromEnd);
    }

    /** כשיש תוכן מתחת לפס העליון - הוא מקבל גוון של משטח מורם, כמו פס עליון של Material 3. */
    private void updateLift() {
        boolean want = list.canScrollVertically(-1);
        if (want == lifted) return;
        lifted = want;
        int from = appbar.getBackground() instanceof android.graphics.drawable.ColorDrawable
                ? ((android.graphics.drawable.ColorDrawable) appbar.getBackground()).getColor() : 0;
        int to = want ? androidx.core.content.ContextCompat.getColor(this, R.color.topbar_lifted) : 0;
        if (liftAnim != null) liftAnim.cancel();
        liftAnim = android.animation.ValueAnimator.ofArgb(from, to);
        liftAnim.setDuration(150);
        liftAnim.addUpdateListener(a -> appbar.setBackgroundColor((int) a.getAnimatedValue()));
        liftAnim.start();
    }

    private void updateDown() {
        if (!adapter.empty() && list.canScrollVertically(1)) down.show();
        else down.hide();
    }

    private void scrollToEnd(boolean smooth) {
        int last = adapter.getItemCount() - 1;
        if (last < 0) return;
        if (smooth) list.smoothScrollToPosition(last);
        else list.scrollToPosition(last);
    }

    /** מביא לתצוגה פריט חדש: קצר - כולו; ארוך - מתחילתו (או מסופו, כשהוא המשך של כרטיס). */
    private void reveal(int pos, boolean preferEnd) {
        list.post(() -> {
            if (pos >= adapter.getItemCount()) return;
            LinearSmoothScroller s = new LinearSmoothScroller(this) {
                @Override
                public int calculateDtToFit(int viewStart, int viewEnd, int boxStart, int boxEnd, int snap) {
                    if (viewEnd - viewStart > boxEnd - boxStart) return preferEnd ? boxEnd - viewEnd : boxStart - viewStart;
                    if (viewEnd > boxEnd) return boxEnd - viewEnd;
                    if (viewStart < boxStart) return boxStart - viewStart;
                    return 0;
                }
            };
            s.setTargetPosition(pos);
            lm.startSmoothScroll(s);
        });
    }

    // ---------- פריטים ----------

    @Override
    public void bindWelcome(View v) {
        TextView greet = v.findViewById(R.id.greet);
        TextView today = v.findViewById(R.id.today);
        ChipGroup suggest = v.findViewById(R.id.suggest);
        MaterialButton more = v.findViewById(R.id.more_ideas);
        Calendar c = Calendar.getInstance();
        int h = c.get(Calendar.HOUR_OF_DAY);
        greet.setText(h < 5 ? R.string.greet_night : h < 12 ? R.string.greet_morning : h < 15 ? R.string.greet_noon
                : h < 18 ? R.string.greet_afternoon : h < 22 ? R.string.greet_evening : R.string.greet_night);
        try {
            today.setText(Txt.today(c));
        } catch (Throwable t) {
            today.setText(null);
        }
        suggest.removeAllViews();
        String[] all = getResources().getStringArray(R.array.suggestions);
        // מסך קטן - פחות הצעות; ההצעות מתחלפות כל יום
        int n = getResources().getConfiguration().screenHeightDp < 560 ? 4 : 6;
        int start = c.get(Calendar.DAY_OF_YEAR) % all.length;
        LayoutInflater inf = LayoutInflater.from(this);
        for (int i = 0; i < Math.min(n, all.length); i++) {
            String s = all[(start + i) % all.length];
            Chip ch = (Chip) inf.inflate(R.layout.chip_suggest, suggest, false);
            ch.setText(s);
            ch.setOnClickListener(x -> core.ask(s, false, "הצעה"));
            suggest.addView(ch);
        }
        more.setOnClickListener(x -> core.ask("עזרה", false, "כפתור עזרה"));
    }

    @Override
    public void onUserClick(Entry e) {
        input.setText(e.text);
        input.setSelection(input.getText().length());
        showKeyboard();
    }

    @Override
    public void onUserLongClick(Entry e) {
        Actions.copy(this, e.text);
    }
}
