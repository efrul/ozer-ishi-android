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

import java.util.List;

import il.ozer.assistant.R;
import il.ozer.assistant.sys.Entry;

/**
 * החלון המהיר מעל כל אפליקציה (עוזר ברירת המחדל, אריח, וידג׳ט, מקש העוצמה, ההתראה הקבועה):
 * גיליון בתחתית עם התשובה האחרונה. לחיצה מחוץ לגיליון סוגרת; פתיחת אפליקציה אחרת סוגרת.
 */
public final class QuickActivity extends BaseActivity {
    public static final String ACTION_LISTEN = "il.ozer.assistant.QUICK_LISTEN";
    public static final String ACTION_TYPE = "il.ozer.assistant.QUICK_TYPE";
    public static final String ACTION_ASK = "il.ozer.assistant.QUICK_ASK";
    public static final String EXTRA_TEXT = "text";

    private View sheet;
    private LinearLayout items;
    private TextView hint;
    private MaxScroll scroll;
    /** מוצגות רק בקשות ותשובות מהפתיחה הזו של החלון. */
    private long sinceId;
    private boolean listenOnResume;

    @Override
    protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_quick);
        View root = findViewById(R.id.root);
        sheet = findViewById(R.id.sheet);
        items = findViewById(R.id.quick_items);
        hint = findViewById(R.id.quick_hint);
        scroll = findViewById(R.id.scroll);
        root.setOnClickListener(v -> finish());
        findViewById(R.id.close).setOnClickListener(v -> finish());
        findViewById(R.id.open_full).setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        });
        bindDock();

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            Insets bars = wi.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = wi.getInsets(WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, 0);
            sheet.setPadding(sheet.getPaddingLeft(), sheet.getPaddingTop(), sheet.getPaddingRight(), Math.max(bars.bottom, ime.bottom));
            // כשהמקלדת פתוחה - פחות מקום לתשובה
            int h = v.getHeight() > 0 ? v.getHeight() : getResources().getDisplayMetrics().heightPixels;
            scroll.setMax((int) ((h - bars.top - Math.max(bars.bottom, ime.bottom)) * 0.5f));
            return WindowInsetsCompat.CONSUMED;
        });
        // מסך רחב: הגיליון ברוחב קריא, במרכז
        root.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> {
            int max = getResources().getDimensionPixelSize(R.dimen.max_content_width);
            int w = r - l - v.getPaddingLeft() - v.getPaddingRight();
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) sheet.getLayoutParams();
            int want = w > max ? max : ViewGroup.LayoutParams.MATCH_PARENT;
            if (lp.width != want) {
                lp.width = want;
                sheet.setLayoutParams(lp);
            }
        });

        List<Entry> all = core.entries();
        sinceId = all.isEmpty() ? 0 : all.get(all.size() - 1).id;
        handle(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        List<Entry> all = core.entries();
        sinceId = all.isEmpty() ? 0 : all.get(all.size() - 1).id;
        rebuild();
        handle(intent);
    }

    private void handle(Intent i) {
        String a = i == null ? null : i.getAction();
        if (ACTION_TYPE.equals(a)) {
            showKeyboard();
        } else if (ACTION_ASK.equals(a)) {
            String t = i.getStringExtra(EXTRA_TEXT);
            if (t != null && !t.trim().isEmpty()) core.ask(t, false);
        } else {
            // הקשבה: מהמקש, מהאריח, מהוידג׳ט, ומ"עוזר ברירת המחדל" (ASSIST / VOICE_COMMAND)
            listenOnResume = true;
        }
    }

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
    public void onHistory(int index, boolean added) {
        rebuild();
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
