package il.ozer.assistant.sys;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import il.ozer.assistant.core.Action;
import il.ozer.assistant.core.Reply;

/** פריט בשיחה: בקשה של המשתמש או תשובה (כרטיס). נשמר ב-history.json. */
public final class Entry {
    public static final int USER = 0, REPLY = 1;

    public long id;
    public int kind;
    public long time;
    /** בקשה: הטקסט; תשובה: גוף הכרטיס. */
    public String text;
    public String title, hero, icon, style, speech;
    public boolean error, voice;
    /** כפתורים (רק פעולות עם תווית) ובחירות. */
    public final List<Action> actions = new ArrayList<>();
    public final List<Action> choices = new ArrayList<>();
    /** קוד ההמתנה לתשובה ממאקרו דרואיד. */
    public String waitId;

    static Entry user(long id, String text, boolean voice) {
        Entry e = new Entry();
        e.id = id;
        e.kind = USER;
        e.time = System.currentTimeMillis();
        e.text = text;
        e.voice = voice;
        return e;
    }

    static Entry reply(long id, Reply r) {
        Entry e = new Entry();
        e.id = id;
        e.kind = REPLY;
        e.time = System.currentTimeMillis();
        e.title = r.title;
        e.hero = r.hero;
        e.icon = r.icon;
        e.text = r.text;
        e.style = r.style != null ? r.style : r.error ? "error" : null;
        e.error = r.error;
        e.speech = r.speakText();
        e.waitId = r.waitId;
        for (Action a : r.actions) if (!a.auto()) e.actions.add(a);
        e.choices.addAll(r.choices);
        return e;
    }

    /** המשך לאותו כרטיס (ערך, רשימה, הכתבה, תשובה ממאקרו). */
    void append(Reply r) {
        String add = r.text == null ? "" : r.text;
        if (!add.isEmpty()) {
            String sep = r.sep != null ? r.sep : "\n\n";
            text = text == null || text.isEmpty() ? add : text + sep + add;
        }
        if (r.hero != null) hero = r.hero;
        if (r.title != null) title = r.title;
        actions.clear();
        for (Action a : r.actions) if (!a.auto()) actions.add(a);
        choices.clear();
        choices.addAll(r.choices);
    }

    public boolean isUser() {
        return kind == USER;
    }

    /** טקסט לשיתוף/העתקה. */
    public String plain() {
        StringBuilder sb = new StringBuilder();
        if (title != null) sb.append(title).append('\n');
        if (hero != null) sb.append(hero).append('\n');
        if (text != null) sb.append(text);
        return sb.toString().trim();
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id).put("k", kind).put("t", time);
        put(o, "x", text);
        put(o, "ti", title);
        put(o, "h", hero);
        put(o, "i", icon);
        put(o, "s", style);
        put(o, "sp", speech);
        if (error) o.put("e", true);
        if (voice) o.put("v", true);
        if (!actions.isEmpty()) o.put("a", actions(actions));
        if (!choices.isEmpty()) o.put("c", actions(choices));
        return o;
    }

    private static void put(JSONObject o, String k, String v) throws JSONException {
        if (v != null) o.put(k, v);
    }

    private static JSONArray actions(List<Action> l) throws JSONException {
        JSONArray a = new JSONArray();
        for (Action x : l) {
            JSONObject o = new JSONObject().put("k", x.kind);
            put(o, "l", x.label);
            put(o, "a", x.arg);
            put(o, "i", x.icon);
            a.put(o);
        }
        return a;
    }

    static Entry fromJson(JSONObject o) {
        Entry e = new Entry();
        e.id = o.optLong("id");
        e.kind = o.optInt("k");
        e.time = o.optLong("t");
        e.text = str(o, "x");
        e.title = str(o, "ti");
        e.hero = str(o, "h");
        e.icon = str(o, "i");
        e.style = str(o, "s");
        e.speech = str(o, "sp");
        e.error = o.optBoolean("e");
        e.voice = o.optBoolean("v");
        read(o.optJSONArray("a"), e.actions);
        read(o.optJSONArray("c"), e.choices);
        return e;
    }

    private static String str(JSONObject o, String k) {
        return o.has(k) && !o.isNull(k) ? o.optString(k) : null;
    }

    private static void read(JSONArray a, List<Action> out) {
        if (a == null) return;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Action x = new Action(o.optString("k"), str(o, "l"), str(o, "a"));
            x.icon = str(o, "i");
            out.add(x);
        }
    }
}
