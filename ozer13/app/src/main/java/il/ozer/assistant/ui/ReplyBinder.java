package il.ozer.assistant.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import il.ozer.assistant.R;
import il.ozer.assistant.core.Action;
import il.ozer.assistant.sys.Entry;

/** ממלא כרטיס תשובה (item_reply) - במסך השיחה ובחלון המהיר. */
final class ReplyBinder {
    interface Host {
        /** לחיצה על כפתור פעולה או על בחירה. */
        void onAction(Action a, Entry e);

        /** תפריט הכרטיס (העתקה, שיתוף, הקראה, הסרה). */
        void onMore(View anchor, Entry e);
    }

    private ReplyBinder() {
    }

    static void bind(View root, Entry e, Host host) {
        Context c = root.getContext();
        MaterialCardView card = root.findViewById(R.id.card);
        ImageView icon = root.findViewById(R.id.icon);
        TextView title = root.findViewById(R.id.title);
        TextView hero = root.findViewById(R.id.hero);
        TextView body = root.findViewById(R.id.body);
        View more = root.findViewById(R.id.more);
        LinearLayout choices = root.findViewById(R.id.choices);
        ChipGroup chips = root.findViewById(R.id.chips);

        int bg, fg;
        boolean plain = false;
        if ("error".equals(e.style) || (e.style == null && e.error)) {
            bg = R.color.card_error;
            fg = R.color.on_card_error;
        } else if ("accent".equals(e.style)) {
            bg = R.color.card_accent;
            fg = R.color.on_card_accent;
        } else {
            bg = R.color.card_plain;
            fg = R.color.on_card_plain;
            plain = true;
        }
        card.setCardBackgroundColor(ContextCompat.getColorStateList(c, bg));
        int fgColor = ContextCompat.getColor(c, fg);
        icon.setImageResource(Icons.of(e.icon != null ? e.icon : e.error ? "error" : null));

        String text = e.text == null ? "" : e.text;
        boolean hasTitle = e.title != null && !e.title.isEmpty();
        boolean hasHero = e.hero != null && !e.hero.isEmpty();
        if (!hasTitle && !hasHero) {
            // בלי כותרת: הטקסט עולה לשורת הסמל - חוסך שורה שלמה במסך קטן
            TextViewCompat.setTextAppearance(title, R.style.TextAppearance_Ozer_BodyLarge);
            title.setText(text);
            title.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
            hero.setVisibility(View.GONE);
            body.setVisibility(View.GONE);
        } else {
            TextViewCompat.setTextAppearance(title, R.style.TextAppearance_Ozer_TitleMedium);
            title.setText(e.title);
            title.setVisibility(hasTitle ? View.VISIBLE : View.GONE);
            // ערך ארוך ("מסכת ערכין, דף כ\"ב") בגופן קטן יותר, כדי שלא יתפרש על כמה שורות במסך קטן
            TextViewCompat.setTextAppearance(hero, hasHero && e.hero.length() > 12
                    ? R.style.TextAppearance_Ozer_HeadlineSmall : R.style.TextAppearance_Ozer_HeadlineMedium);
            hero.setText(e.hero);
            hero.setVisibility(hasHero ? View.VISIBLE : View.GONE);
            body.setText(text);
            body.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        }
        title.setTextColor(fgColor);
        body.setTextColor(fgColor);
        hero.setTextColor(plain ? ContextCompat.getColor(c, R.color.tone_primary) : fgColor);

        LayoutInflater inf = LayoutInflater.from(c);
        choices.removeAllViews();
        for (Action a : e.choices) {
            MaterialButton b = (MaterialButton) inf.inflate(R.layout.choice_button, choices, false);
            b.setText(a.label);
            int ic = Icons.forAction(a);
            if (ic != 0) b.setIconResource(ic);
            b.setOnClickListener(v -> host.onAction(a, e));
            choices.addView(b);
        }
        choices.setVisibility(e.choices.isEmpty() ? View.GONE : View.VISIBLE);

        chips.removeAllViews();
        for (Action a : e.actions) {
            Chip ch = (Chip) inf.inflate(R.layout.chip_action, chips, false);
            ch.setText(a.label);
            int ic = Icons.forAction(a);
            if (ic != 0) {
                ch.setChipIconResource(ic);
                ch.setChipIconVisible(true);
            } else {
                ch.setChipIconVisible(false);
            }
            ch.setOnClickListener(v -> host.onAction(a, e));
            chips.addView(ch);
        }
        chips.setVisibility(e.actions.isEmpty() ? View.GONE : View.VISIBLE);

        more.setOnClickListener(v -> host.onMore(v, e));
        card.setOnClickListener(v -> host.onMore(more, e));
        card.setOnLongClickListener(v -> {
            host.onMore(more, e);
            return true;
        });
    }
}
