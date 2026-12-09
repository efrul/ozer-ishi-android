package il.ozer.assistant.ui;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

import il.ozer.assistant.R;
import il.ozer.assistant.sys.Entry;

/** רצף השיחה: מסך פתיחה (כשהשיחה ריקה), בועות בקשה וכרטיסי תשובה. */
final class ChatAdapter extends RecyclerView.Adapter<ChatAdapter.Holder> {
    static final int WELCOME = 0, USER = 1, REPLY = 2;

    interface Host extends ReplyBinder.Host {
        void bindWelcome(View v);

        /** לחיצה על בקשה ישנה: מחזירה אותה לשורת הכתיבה לעריכה. */
        void onUserClick(Entry e);

        void onUserLongClick(Entry e);
    }

    static final class Holder extends RecyclerView.ViewHolder {
        Holder(View v) {
            super(v);
        }
    }

    private final List<Entry> items;
    private final Host host;

    ChatAdapter(List<Entry> items, Host host) {
        this.items = items;
        this.host = host;
        setHasStableIds(true);
    }

    boolean empty() {
        return items.isEmpty();
    }

    @Override
    public int getItemCount() {
        return items.isEmpty() ? 1 : items.size();
    }

    @Override
    public int getItemViewType(int position) {
        if (items.isEmpty()) return WELCOME;
        return items.get(position).isUser() ? USER : REPLY;
    }

    @Override
    public long getItemId(int position) {
        return items.isEmpty() ? -1 : items.get(position).id;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        int layout = type == WELCOME ? R.layout.item_welcome : type == USER ? R.layout.item_user : R.layout.item_reply;
        return new Holder(inf.inflate(layout, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        int type = getItemViewType(position);
        if (type == WELCOME) {
            host.bindWelcome(h.itemView);
            return;
        }
        Entry e = items.get(position);
        if (type == USER) bindUser(h.itemView, e);
        else ReplyBinder.bind(h.itemView, e, host);
    }

    private void bindUser(View v, Entry e) {
        TextView t = v.findViewById(R.id.text);
        t.setText(e.text);
        Context c = v.getContext();
        if (e.voice) {
            // סמל מיקרופון קטן לבקשה שנאמרה בקול
            Drawable d = ContextCompat.getDrawable(c, R.drawable.ic_mic);
            if (d != null) {
                d = DrawableCompat.wrap(d.mutate());
                DrawableCompat.setTint(d, ContextCompat.getColor(c, R.color.on_bubble));
                int s = Math.round(16 * c.getResources().getDisplayMetrics().density);
                d.setBounds(0, 0, s, s);
            }
            t.setCompoundDrawablesRelative(d, null, null, null);
            t.setContentDescription(c.getString(R.string.you_said) + ": " + e.text);
        } else {
            t.setCompoundDrawablesRelative(null, null, null, null);
            t.setContentDescription(null);
        }
        t.setOnClickListener(x -> host.onUserClick(e));
        t.setOnLongClickListener(x -> {
            host.onUserLongClick(e);
            return true;
        });
    }
}
