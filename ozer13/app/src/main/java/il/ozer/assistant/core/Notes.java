package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** פתקים (notes.txt: "זמן\tטקסט", החדש בסוף) ורשימת קניות (shopping.txt: פריט בשורה). */
public final class Notes {
    private Notes() {
    }

    public static final class Note {
        public final long time;
        public final String text;

        Note(long time, String text) {
            this.time = time;
            this.text = text;
        }
    }

    /** החדש קודם. */
    public static synchronized List<Note> all(Env env) {
        List<Note> out = new ArrayList<>();
        String s = env.read("notes.txt");
        if (s == null) return out;
        for (String line : s.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            try {
                out.add(0, new Note(Long.parseLong(line.substring(0, tab)), line.substring(tab + 1).trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static synchronized void add(Env env, String text) {
        String s = env.read("notes.txt");
        String line = env.now().getTimeInMillis() + "\t" + text.replace('\n', ' ').replace('\t', ' ').trim() + "\n";
        env.write("notes.txt", (s == null ? "" : s) + line);
    }

    public static synchronized void clear(Env env) {
        String s = env.read("notes.txt");
        if (s != null && !s.isEmpty()) env.write("notes.bak.txt", s);
        env.write("notes.txt", "");
    }

    public static synchronized boolean removeLast(Env env) {
        String s = env.read("notes.txt");
        if (s == null || s.trim().isEmpty()) return false;
        String t = s.endsWith("\n") ? s.substring(0, s.length() - 1) : s;
        int nl = t.lastIndexOf('\n');
        env.write("notes.txt", nl < 0 ? "" : t.substring(0, nl + 1));
        return true;
    }

    public static List<Note> search(Env env, String query) {
        List<Note> hits = new ArrayList<>();
        String[] words = query.trim().split("\\s+");
        for (Note n : all(env)) {
            boolean ok = true;
            String folded = HebText.fold(n.text);
            for (String w : words) {
                String fw = HebText.fold(w);
                String core = fw.length() > 2 && "הולבש".indexOf(fw.charAt(0)) >= 0 ? fw.substring(1) : fw;
                if (!folded.contains(fw) && !folded.contains(core)) {
                    ok = false;
                    break;
                }
            }
            if (ok) hits.add(n);
        }
        return hits;
    }

    public static String when(Note n, Calendar now) {
        return Txt.ago(n.time, now);
    }

    // ---------- רשימת קניות ----------

    public static synchronized List<String> shopping(Env env) {
        List<String> out = new ArrayList<>();
        String s = env.read("shopping.txt");
        if (s == null) return out;
        for (String line : s.split("\n")) if (!line.trim().isEmpty()) out.add(line.trim());
        return out;
    }

    static void saveShopping(Env env, List<String> items) {
        env.write("shopping.txt", Txt.join(items, "\n") + (items.isEmpty() ? "" : "\n"));
    }

    /** מוסיף פריטים שעוד לא ברשימה; מחזיר את מה שנוסף. */
    public static synchronized List<String> addShopping(Env env, List<String> items) {
        List<String> all = shopping(env), added = new ArrayList<>();
        for (String i : items) {
            boolean dup = false;
            for (String a : all) if (HebText.fold(a).equals(HebText.fold(i))) dup = true;
            if (!dup && !i.trim().isEmpty()) {
                all.add(i.trim());
                added.add(i.trim());
            }
        }
        saveShopping(env, all);
        return added;
    }

    /** מסיר פריט (התאמה מקורבת); מחזיר את מה שהוסר או null. */
    public static synchronized String removeShopping(Env env, String item) {
        List<String> all = shopping(env);
        String q = HebText.fold(item.trim());
        String hit = null;
        for (String a : all) if (HebText.fold(a).equals(q)) hit = a;
        if (hit == null) for (String a : all) if (HebText.fold(a).contains(q) || q.contains(HebText.fold(a))) hit = a;
        if (hit == null && q.length() > 2 && q.charAt(0) == 'ה') return removeShopping(env, item.trim().substring(1));
        if (hit != null) {
            all.remove(hit);
            saveShopping(env, all);
        }
        return hit;
    }

    public static synchronized void replaceShopping(Env env, List<String> items) {
        List<String> old = shopping(env);
        if (!old.isEmpty()) env.write("shopping.bak.txt", Txt.join(old, "\n") + "\n");
        saveShopping(env, items);
    }

    /** "שני לחם, תבנית ביצים וגבינה" -> [שני לחם, תבנית ביצים, גבינה]. */
    public static List<String> split(String s) {
        List<String> out = new ArrayList<>();
        String t = " " + s.replace(",", " , ") + " ";
        // "ו" בתחילת מילה מפרידה פריטים, אבל רק כשיש כבר יותר ממילה (לא "ורדים")
        for (String part : t.split("\\s+,\\s+|\\s+וגם\\s+")) {
            String p = part.trim();
            if (p.isEmpty()) continue;
            String[] w = p.split("\\s+");
            StringBuilder cur = new StringBuilder();
            for (String x : w) {
                if (cur.length() > 0 && x.length() > 2 && x.charAt(0) == 'ו' && !x.startsWith("וו")) {
                    out.add(cur.toString().trim());
                    cur.setLength(0);
                    x = x.substring(1);
                }
                if (cur.length() > 0) cur.append(' ');
                cur.append(x);
            }
            if (cur.length() > 0) out.add(cur.toString().trim());
        }
        List<String> clean = new ArrayList<>();
        for (String o : out) {
            String c = o.replaceAll("^(את|גם)\\s+", "").trim();
            if (!c.isEmpty()) clean.add(c);
        }
        return clean;
    }
}
