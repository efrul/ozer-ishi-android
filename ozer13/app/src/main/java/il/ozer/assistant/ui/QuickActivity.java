package il.ozer.assistant.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.List;

import il.ozer.assistant.R;
import il.ozer.assistant.core.ScreenHints;
import il.ozer.assistant.sys.Entry;
import il.ozer.assistant.sys.KeyService;

/**
 * החלון המהיר מעל כל אפליקציה (עוזר ברירת המחדל, אריח, וידג׳ט, מקש העוצמה, אוזניות, ההתראה הקבועה):
 * כרטיס צף בתחתית עם התשובה האחרונה, ומעליו הצעות לפי המסך שמאחור (הקראה, מספרי טלפון).
 * לחיצה מחוץ לכרטיס סוגרת; פתיחת אפליקציה אחרת סוגרת.
 */
public final class QuickActivity extends BaseActivity {
    public static final String ACTION_LISTEN = "il.ozer.assistant.QUICK_LISTEN";
    public static final String ACTION_TYPE = "il.ozer.assistant.QUICK_TYPE";
    public static final String ACTION_ASK = "il.ozer.assistant.QUICK_ASK";
    public static final String EXTRA_TEXT = "text";

    private View sheet, column, contextScroll;
    private ChipGroup contextChips;
    private MaterialButton tts;
    private LinearLayout items;
    private TextView hint;
    private MaxScroll scroll;
    /** מוצגות רק בקשות ותשובות מהפתיחה הזו של החלון. */
    private long sinceId;
    private boolean listenOnResume;
    /** התשובה שבכרטיס (לכפתור ההקראה). */
    private Entry shown;

    @Override
    protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_quick);
        View root = findViewById(R.id.root);
        column = findViewById(R.id.column);
        sheet = findViewById(R.id.sheet);
        items = findViewById(R.id.quick_items);
        hint = findViewById(R.id.quick_hint);
        scroll = findViewById(R.id.scroll);
        contextScroll = findViewById(R.id.context_scroll);
        contextChips = findViewById(R.id.context_chips);
        tts = findViewById(R.id.quick_tts);
        root.setOnClickListener(v -> finish());
        findViewById(R.id.close).setOnClickListener(v -> finish());
        findViewById(R.id.open_full).setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        });
        tts.setOnClickListener(v -> {
            if (core.speaking()) core.stopSpeaking();
            else if (shown != null) core.speak(shown.speech != null && !shown.speech.isEmpty() ? shown.speech : shown.plain(), false);
        });
        bindDock();

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            Insets bars = wi.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = wi.getInsets(WindowInsetsCompat.Type.ime());
            int bottom = Math.max(bars.bottom, ime.bottom);
            // הכרטיס צף: כל השוליים על המיכל, והכרטיס עצמו לא נמתח מתחת לפס הניווט
            v.setPadding(bars.left, bars.top, bars.right, bottom);
            // כשהמקלדת פתוחה - פחות מקום לתשובה
            int h = v.getHeight() > 0 ? v.getHeight() : getResources().getDisplayMetrics().heightPixels;
            scroll.setMax((int) ((h - bars.top - bottom) * 0.5f));
            return WindowInsetsCompat.CONSUMED;
        });
        // מסך רחב: הכרטיס ברוחב קריא, במרכז
        root.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            int max = getResources().getDimensionPixelSize(R.dimen.quick_max_width);
            int w = r - l - v.getPaddingLeft() - v.getPaddingRight();
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) column.getLayoutParams();
            int want = w > max + lp.getMarginStart() + lp.getMarginEnd() ? max : ViewGroup.LayoutParams.MATCH_PARENT;
            if (lp.width != want) {
                lp.width = want;
                column.setLayoutParams(lp);
            }
        });

        List<Entry> all = core.entries();
        sinceId = all.isEmpty() ? 0 : all.get(all.size() - 1).id;
        loadScreenHints();
        handle(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        List<Entry> all = core.entries();
        sinceId = all.isEmpty() ? 0 : all.get(all.size() - 1).id;
        rebuild();
        loadScreenHints();
        handle(intent);
    }

    private void handle(Intent i) {
        String a = i == null ? null : i.getAction();
        if (ACTION_TYPE.equals(a)) {
            showKeyboard();
        } else if (ACTION_ASK.equals(a)) {
            String t = i.getStringExtra(EXTRA_TEXT);
            if (t != null && !t.trim().isEmpty()) core.ask(t, false, "קיצור דרך");
        } else {
            // הקשבה: מהמקש, מהאריח, מהוידג׳ט, מהאוזניות ומ"עוזר ברירת המחדל" (ASSIST / VOICE_COMMAND)
            listenOnResume = true;
        }
    }

    // ---------- הצעות לפי המסך ----------

    /** הטקסט שעל המסך שמאחור נקרא ברקע (דרך קיצורי הנגישות, אם הופעלו) - ולא יוצא מהמכשיר. */
    private void loadScreenHints() {
        new Thread(() -> {
            String txt;
            try {
                txt = KeyService.screenText();
            } catch (Throwable t) {
                txt = null;
            }
            List<ScreenHints.Hint> hints = ScreenHints.of(txt);
            runOnUiThread(() -> showHints(hints));
        }, "screen-hints").start();
    }

    private void showHints(List<ScreenHints.Hint> hints) {
        if (isFinishing() || isDestroyed()) return;
        contextChips.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(this);
        for (ScreenHints.Hint h : hints) {
            Chip c = (Chip) inf.inflate(R.layout.chip_context, contextChips, false);
            c.setText(h.label);
            c.setChipIconResource(Icons.of(h.icon));
            c.setOnClickListener(v -> {
                if (listening()) cancelListening();
                core.ask(h.request, false, "צ'יפ של המסך");
            });
            contextChips.addView(c);
        }
        // ההצעות שייכות למסך שמאחור - אחרי הבקשה הראשונה הן יורדות
        contextScroll.setVisibility(hints.isEmpty() || hasRequest() ? View.GONE : View.VISIBLE);
    }

    private boolean hasRequest() {
        List<Entry> all = core.entries();
        return !all.isEmpty() && all.get(all.size() - 1).id > sinceId;
    }

    // ---------- מחזור חיים ----------

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        if (listenOnResume) {
            listenOnResume = false;
            startListening();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        // חלון מהיר לא נשאר ברקע (אלא אם מחכים למצלמה)
        if (!isChangingConfigurations() && !awaitingResult && !isFinishing()) finish();
    }

    @Override
    void hideForScreen() {
        finish();
    }

    @Override
    void launched() {
        finish();
    }

    @Override
    View anchor() {
        return sheet;
    }

    @Override
    void listenShown(boolean on) {
        // "אפשר לדבר, או להקיש כאן" - בזמן הקשבה הגלולה כבר מראה את זה
        hint.setVisibility(on ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onHistory(int index, boolean added) {
        rebuild();
    }

    @Override
    public void onState() {
        super.onState();
        refreshTts();
    }

    /** כפתור ההקראה בכותרת: הקראת התשובה שבכרטיס, ובזמן הקראה - עצירה. */
    private void refreshTts() {
        if (tts == null) return;
        boolean speaking = core.speaking();
        tts.setVisibility(shown != null || speaking ? View.VISIBLE : View.GONE);
        tts.setIconResource(speaking ? R.drawable.ic_stop : R.drawable.ic_volume_up);
        tts.setContentDescription(getString(speaking ? R.string.stop_speaking : R.string.say_again));
    }

    /** הבקשה האחרונה (שורה קטנה) והתשובה שלה (כרטיס). */
    private void rebuild() {
        List<Entry> all = core.entries();
        Entry reply = null, request = null;
        for (int i = all.size() - 1; i >= 0; i--) {
            Entry e = all.get(i);
            if (e.id <= sinceId) break;
            if (!e.isUser() && reply == null) reply = e;
            else if (e.isUser() && reply != null) {
                request = e;
                break;
            } else if (e.isUser() && reply == null) {
                request = e;
                break;
            }
        }
        shown = reply;
        refreshTts();
        // אחרי תשובה - שורת הבקשה מזמינה להמשיך
        input.setHint(reply != null ? R.string.hint_follow : R.string.hint_input);
        if (request != null || reply != null) contextScroll.setVisibility(View.GONE);
        items.removeAllViews();
        if (request == null && reply == null) {
            items.addView(hint);
            return;
        }
        LayoutInflater inf = LayoutInflater.from(this);
        if (request != null) {
            TextView t = new TextView(this);
            TextViewCompat.setTextAppearance(t, R.style.TextAppearance_Ozer_BodyMedium);
            t.setTextColor(ContextCompat.getColor(this, R.color.tone_muted));
            t.setTextDirection(View.TEXT_DIRECTION_ANY_RTL);
            t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            t.setText("״" + request.text + "״");
            t.setMaxLines(2);
            int pad = Math.round(4 * getResources().getDisplayMetrics().density);
            t.setPadding(0, pad, 0, 0);
            items.addView(t);
        }
        if (reply != null) {
            View card = inf.inflate(R.layout.item_reply, items, false);
            ReplyBinder.bind(card, reply, this);
            items.addView(card);
        }
        scroll.post(() -> scroll.scrollTo(0, 0));
    }
}
