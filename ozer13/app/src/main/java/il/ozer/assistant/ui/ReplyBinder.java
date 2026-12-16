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
import il.ozer.assistant.core.Row;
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
        LinearLayout rows = root.findViewById(R.id.rows);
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

        // כשיש שורות מסודרות, מתחתן מוצג רק הסיכום (הטקסט המלא נשאר להעתקה ולשיתוף)
        boolean hasRows = !e.rows.isEmpty();
        String text = hasRows ? (e.foot == null ? "" : e.foot) : e.text == null ? "" : e.text;
        boolean hasTitle = e.title != null && !e.title.isEmpty();
        boolean hasHero = e.hero != null && !e.hero.isEmpty();
        if (!hasTitle && !hasHero && !hasRows) {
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
            TextViewCompat.setTextAppearance(body, hasRows ? R.style.TextAppearance_Ozer_BodyMedium : R.style.TextAppearance_Ozer_BodyLarge);
            body.setText(text);
            body.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        }
        title.setTextColor(fgColor);
        body.setTextColor(hasRows ? ContextCompat.getColor(c, R.color.tone_muted) : fgColor);
        bindRows(rows, e);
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

    /** מסלול - ציר זמן (שעה, ציר עם סמל, קו ותחנות); יציאות, תחנות וקווים - רשימה עם קווים מפרידים. */
    private static void bindRows(LinearLayout box, Entry e) {
        box.removeAllViews();
        box.setVisibility(e.rows.isEmpty() ? View.GONE : View.VISIBLE);
        if (e.rows.isEmpty()) return;
        Context c = box.getContext();
        LayoutInflater inf = LayoutInflater.from(c);
        String prev = null;
        for (int i = 0; i < e.rows.size(); i++) {
            Row r = e.rows.get(i);
            View v;
            if (r.timeline()) {
                v = inf.inflate(R.layout.row_timeline, box, false);
                ((RailView) v.findViewById(R.id.rail)).set(prev, i == e.rows.size() - 1 ? null : r.kind);
                ImageView node = v.findViewById(R.id.node);
                boolean walk = Row.WALK.equals(r.kind), end = Row.END.equals(r.kind);
                node.setImageResource(walk ? R.drawable.ic_walk : end ? R.drawable.ic_flag : R.drawable.ic_bus);
                node.setBackgroundTintList(ContextCompat.getColorStateList(c,
                        walk ? R.color.rail_walk_bg : end ? R.color.tone_primary : R.color.rail_ride_bg));
                node.setImageTintList(ContextCompat.getColorStateList(c,
                        walk ? R.color.tone_muted : end ? R.color.on_tone_primary : R.color.on_rail_ride_bg));
                prev = r.kind;
            } else {
                if (i > 0) {
                    View d = new View(c);
                    d.setBackgroundColor(ContextCompat.getColor(c, R.color.tone_divider));
                    box.addView(d, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                            Math.max(1, Math.round(c.getResources().getDisplayMetrics().density))));
                }
                v = inf.inflate(R.layout.row_list, box, false);
                ImageView node = v.findViewById(R.id.node);
                boolean stop = Row.STOP.equals(r.kind);
                node.setVisibility(stop && r.badge == null ? View.VISIBLE : View.GONE);
                if (stop) node.setImageResource(R.drawable.ic_location);
                ChipGroup tags = v.findViewById(R.id.tags);
                tags.removeAllViews();
                for (String t : r.tags) {
                    TextView tv = (TextView) inf.inflate(R.layout.row_tag, tags, false);
                    tv.setText(t);
                    tags.addView(tv);
                }
                tags.setVisibility(r.tags.isEmpty() ? View.GONE : View.VISIBLE);
                set(v.findViewById(R.id.time2), r.time2);
                v.findViewById(R.id.side).setVisibility(r.time == null && r.time2 == null ? View.GONE : View.VISIBLE);
            }
            set(v.findViewById(R.id.badge), r.badge);
            set(v.findViewById(R.id.title), r.title);
            set(v.findViewById(R.id.sub), r.sub);
            TextView time = v.findViewById(R.id.time);
            // בציר הזמן העמודה נשארת גם בלי שעה, כדי שהציר יישאר ישר
            if (r.timeline()) time.setText(r.time == null ? "" : r.time);
            else set(time, r.time);
            v.setContentDescription(describe(r));
            box.addView(v);
        }
    }

    private static void set(TextView t, String s) {
        t.setText(s);
        t.setVisibility(s == null || s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** מה שקורא המסך אומר על השורה ("8:05, קו 71, לכיוון רמות, עלייה: ..."). */
    private static String describe(Row r) {
        StringBuilder sb = new StringBuilder();
        if (r.time != null) sb.append(r.time).append(", ");
        if (r.badge != null) sb.append("קו ").append(r.badge).append(", ");
        if (r.title != null) sb.append(r.title);
        if (r.sub != null) sb.append(", ").append(r.sub.replace('\n', ','));
        if (r.time2 != null) sb.append(", ").append(r.time2);
        if (!r.tags.isEmpty()) sb.append(", ").append(String.join(", ", r.tags));
        return sb.toString();
    }
}
