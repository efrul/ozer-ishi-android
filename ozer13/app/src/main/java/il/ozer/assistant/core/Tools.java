package il.ozer.assistant.core;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * כרטיסי כלים: יכולת חדשה בלי לשנות קוד ובלי לאמן מודל. כרטיס = JSON עם שם, דוגמאות עם מקומות לפרטים
 * ("תזמין מונית ל{מקום}"), סוגי הפרטים, ואיך מפעילים (Intent, broadcast, כתובת, מאקרו של MacroDroid, בקשה לעוזר).
 * מקורות: קבצים שהמשתמש ייבא (נשמרים ב-{@link #FILE}) ואפליקציות שמפרסמות כרטיסים ({@link Env#appTools}).
 * אפליקציה אחרת יכולה להפעיל רק את עצמה (Intent או broadcast עם החבילה שלה) - לא מאקרו, לא בקשה ולא כתובת.
 * הפורמט המלא - ב-README ("כלים").
 */
public final class Tools {
    private Tools() {
    }

    /** הקבצים שיובאו: מערך JSON של {"name": שם הקובץ, "json": התוכן}. */
    public static final String FILE = "tools.json";
    public static final int MAX_FILES = 30, MAX_TOOLS = 60, MAX_EXAMPLES = 20, MAX_CHARS = 200000;
    public static final String TEXT = "text", NUMBER = "number", CONTACT = "contact", MINUTES = "minutes";
    static final String[] RUNS = {"intent", "broadcast", "view", "macro", "say"};

    public static final class Tool {
        public String id, name, desc = "";
        /** "file:<שם>" או שם חבילה. */
        public String source;
        public boolean app;
        public final List<String> examples = new ArrayList<>();
        /** שם פרט -> סוג. */
        public final Map<String, String> params = new LinkedHashMap<>();
        public final Set<String> required = new LinkedHashSet<>();
        /** intent / broadcast / view / macro / say, או null = רק תשובה. */
        public String run, target;
        /** טקסט למאקרו (עם פרטים). */
        public String text = "";
        public boolean confirm, waitReply;
        public String reply;
        final List<List<Tok>> patterns = new ArrayList<>();

        public String example() {
            return examples.isEmpty() ? name : examples.get(0).replace("[", "").replace("]", "");
        }

        /** דוגמה בלי פרטים, שאפשר לנסות כמו שהיא (לכפתור "נסה"), או null. */
        public String sample() {
            for (String e : examples) if (e.indexOf('{') < 0) return e.replaceAll("\\[[^\\]]*\\]\\s*", "").trim();
            return null;
        }
    }

    static final class Tok {
        final String lit, slot, prefix;
        final boolean opt;

        Tok(String lit, String slot, String prefix, boolean opt) {
            this.lit = lit;
            this.slot = slot;
            this.prefix = prefix;
            this.opt = opt;
        }
    }

    /** התאמה: הכלי, ערכי הפרטים כפי שנאמרו, והמילים המילוליות שהותאמו (לבחירה בין כלים). */
    public static final class Match {
        public final Tool tool;
        public final Map<String, String> values;
        final int literals, score;

        Match(Tool tool, Map<String, String> values, int literals, int score) {
            this.tool = tool;
            this.values = values;
            this.literals = literals;
            this.score = score;
        }
    }

    /** ציון לערך של פרט לפי הסוג: שלילי = לא תקין (למשל "number" שאינו מספר), גבוה = התאמה טובה (איש קשר). */
    public interface Scorer {
        int score(String type, String value);
    }

    // ---------- פענוח ----------

    private static final Pattern SLOT = Pattern.compile("\\{([\\p{L}\\p{N}_]{1,24})\\}");
    private static final Pattern MARK = Pattern.compile("^(\\S*?)§(\\d+)§$");

    /** כל הכרטיסים בקובץ אחד. errors מקבל הודעות על כרטיסים שנדחו (שאר הכרטיסים נטענים). */
    public static List<Tool> parse(String source, boolean app, String json, List<String> errors) {
        List<Tool> out = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) {
            errors.add("הקובץ ריק, או שלא הצלחתי לקרוא אותו");
            return out;
        }
        if (json.length() > MAX_CHARS) {
            errors.add("הקובץ גדול מדי בשביל קובץ כלים - כנראה זה קובץ אחר (למשל גיבוי או יומן)");
            return out;
        }
        Object root;
        try {
            root = Json.parse(json);
        } catch (IllegalArgumentException e) {
            errors.add("JSON לא תקין: " + e.getMessage());
            return out;
        }
        List<Object> cards = new ArrayList<>();
        if (root instanceof List) cards.addAll((List<?>) root);
        else if (root instanceof Map && ((Map<?, ?>) root).get("tools") instanceof List) cards.addAll((List<?>) ((Map<?, ?>) root).get("tools"));
        else if (root instanceof Map) cards.add(root);
        for (Object c : cards) {
            if (out.size() >= MAX_TOOLS) {
                errors.add("יותר מ-" + MAX_TOOLS + " כלים בקובץ אחד");
                break;
            }
            if (!(c instanceof Map)) {
                errors.add("כרטיס שאינו אובייקט");
                continue;
            }
            try {
                out.add(card(source, app, (Map<?, ?>) c));
            } catch (IllegalArgumentException e) {
                Object n = ((Map<?, ?>) c).get("name");
                errors.add((n instanceof String ? "\"" + n + "\": " : "") + e.getMessage());
            }
        }
        if (cards.isEmpty()) errors.add("לא נמצאו כרטיסים: צריך שדה tools עם רשימת כלים");
        return out;
    }

    private static String str(Map<?, ?> m, String k, int max) {
        Object v = m.get(k);
        if (v == null) return null;
        if (!(v instanceof String)) throw new IllegalArgumentException("\"" + k + "\" צריך להיות טקסט");
        String s = ((String) v).trim();
        if (s.length() > max) throw new IllegalArgumentException("\"" + k + "\" ארוך מדי");
        return s;
    }

    private static Tool card(String source, boolean app, Map<?, ?> m) {
        Tool t = new Tool();
        t.source = source;
        t.app = app;
        t.name = str(m, "name", 60);
        if (t.name == null || t.name.isEmpty()) throw new IllegalArgumentException("חסר \"name\"");
        String id = str(m, "id", 60);
        t.id = id == null || id.isEmpty() ? t.name : id;
        String d = str(m, "description", 300);
        if (d != null) t.desc = d;

        Object ps = m.get("params");
        if (ps instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) ps).entrySet()) {
                String name = String.valueOf(e.getKey());
                if (!name.matches("[\\p{L}\\p{N}_]{1,24}")) throw new IllegalArgumentException("שם פרט לא תקין: " + name);
                Object v = e.getValue();
                String type = TEXT;
                boolean req = false;
                if (v instanceof String) type = (String) v;
                else if (v instanceof Map) {
                    Object ty = ((Map<?, ?>) v).get("type");
                    if (ty instanceof String) type = (String) ty;
                    req = Boolean.TRUE.equals(((Map<?, ?>) v).get("required"));
                }
                if (!type.equals(TEXT) && !type.equals(NUMBER) && !type.equals(CONTACT) && !type.equals(MINUTES)) {
                    throw new IllegalArgumentException("סוג לא מוכר לפרט " + name + ": " + type + " (text, number, contact, minutes)");
                }
                t.params.put(name, type);
                if (req) t.required.add(name);
            }
        } else if (ps != null) {
            throw new IllegalArgumentException("\"params\" צריך להיות אובייקט");
        }

        Object ex = m.get("examples");
        if (!(ex instanceof List) || ((List<?>) ex).isEmpty()) throw new IllegalArgumentException("חסרות דוגמאות (\"examples\")");
        for (Object e : (List<?>) ex) {
            if (!(e instanceof String) || ((String) e).trim().isEmpty() || ((String) e).length() > 150) {
                throw new IllegalArgumentException("דוגמה לא תקינה");
            }
            if (t.examples.size() >= MAX_EXAMPLES) break;
            String s = ((String) e).trim();
            t.examples.add(s);
            t.patterns.add(compile(s, t));
        }

        Object run = m.get("run");
        if (run instanceof Map) {
            Map<?, ?> r = (Map<?, ?>) run;
            for (String k : RUNS) {
                if (r.get(k) == null) continue;
                if (t.run != null) throw new IllegalArgumentException("\"run\" עם יותר מדרך הפעלה אחת");
                t.run = k;
                t.target = str(r, k, 2000);
            }
            String txt = str(r, "text", 500);
            if (txt != null) t.text = txt;
            if (t.run == null && !r.isEmpty()) throw new IllegalArgumentException("\"run\" לא מוכר (intent, broadcast, view, macro, say)");
        } else if (run != null) {
            throw new IllegalArgumentException("\"run\" צריך להיות אובייקט");
        }
        Object conf = m.get("confirm");
        t.confirm = Boolean.TRUE.equals(conf) || "always".equals(conf);
        Object rep = m.get("reply");
        if ("wait".equals(rep)) t.waitReply = true;
        else if (rep != null) t.reply = str(m, "reply", 300);
        if (t.run == null && t.reply == null) throw new IllegalArgumentException("אין \"run\" ואין \"reply\" - הכלי לא עושה כלום");
        if (t.waitReply && !"macro".equals(t.run)) throw new IllegalArgumentException("\"reply\": \"wait\" רק עם מאקרו");
        check(t);
        return t;
    }

    /** מה מותר: אפליקציה - רק את עצמה; Intent/broadcast בפורמט intent:; broadcast רק לחבילה מסוימת. */
    private static void check(Tool t) {
        for (String s : placeholders(t.target)) need(t, s);
        for (String s : placeholders(t.text)) need(t, s);
        for (String s : placeholders(t.reply)) need(t, s);
        if (t.run == null) return;
        if (t.target == null || t.target.isEmpty()) throw new IllegalArgumentException("\"run\" ריק");
        boolean intentLike = t.run.equals("intent") || t.run.equals("broadcast");
        if (intentLike && !t.target.startsWith("intent:")) throw new IllegalArgumentException("Intent צריך להתחיל ב-intent: (הפורמט של Intent.toUri)");
        if (t.app) {
            if (!intentLike) throw new IllegalArgumentException("אפליקציה יכולה להפעיל רק את עצמה (intent או broadcast)");
            if (!t.target.contains(";package=" + t.source + ";") && !t.target.contains(";component=" + t.source + "/")) {
                throw new IllegalArgumentException("ה-Intent חייב להיות לחבילה " + t.source);
            }
        } else if (t.run.equals("broadcast") && !t.target.contains(";package=") && !t.target.contains(";component=")) {
            throw new IllegalArgumentException("broadcast צריך חבילה (package=...;)");
        }
        if (t.run.equals("view") && t.target.toLowerCase(java.util.Locale.ROOT).startsWith("javascript:")) {
            throw new IllegalArgumentException("כתובת לא מותרת");
        }
    }

    private static void need(Tool t, String ph) {
        String base = ph.contains(".") ? ph.substring(0, ph.indexOf('.')) : ph;
        if (!t.params.containsKey(base)) throw new IllegalArgumentException("{" + ph + "} - אין פרט כזה בדוגמאות או ב-params");
    }

    private static final Pattern PH = Pattern.compile("\\{([\\p{L}\\p{N}_]{1,24})(\\.(name|number))?\\}");

    static List<String> placeholders(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        Matcher m = PH.matcher(s);
        while (m.find()) out.add(m.group(1) + (m.group(2) == null ? "" : m.group(2)));
        return out;
    }

    /** דוגמה -> רצף מילים ופרטים. מנורמלת כמו הבקשות ({@link Txt#normalize}); [מילה] = לא חובה. */
    static List<Tok> compile(String example, Tool t) {
        List<String> slots = new ArrayList<>();
        Matcher m = SLOT.matcher(example);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String name = m.group(1);
            if (!t.params.containsKey(name)) t.params.put(name, TEXT);
            slots.add(name);
            m.appendReplacement(sb, "§" + (slots.size() - 1) + "§");
        }
        m.appendTail(sb);
        if (sb.indexOf("{") >= 0 || sb.indexOf("}") >= 0) throw new IllegalArgumentException("סוגריים מסולסלים לא תקינים: " + example);
        List<Tok> toks = new ArrayList<>();
        for (String w : Txt.normalize(sb.toString()).split(" ")) {
            if (w.isEmpty()) continue;
            boolean opt = w.length() > 2 && w.startsWith("[") && w.endsWith("]");
            if (opt) w = w.substring(1, w.length() - 1);
            Matcher s = MARK.matcher(w);
            if (s.find()) {
                if (opt) throw new IllegalArgumentException("פרט לא יכול להיות בסוגריים מרובעים: " + example);
                toks.add(new Tok(null, slots.get(Integer.parseInt(s.group(2))), s.group(1), false));
            } else if (w.contains("§")) {
                throw new IllegalArgumentException("פרט חייב להיות בסוף מילה: " + example);
            } else {
                toks.add(new Tok(HebText.fold(w), null, null, opt));
            }
        }
        boolean lit = false;
        for (Tok k : toks) lit |= k.lit != null && !k.opt;
        if (!lit) throw new IllegalArgumentException("בדוגמה חייבת להיות לפחות מילה קבועה אחת: " + example);
        return toks;
    }

    // ---------- התאמה ----------

    /**
     * ההתאמה הטובה ביותר מכל הכלים: הכי הרבה מילים קבועות, אחר כך ציון הפרטים ({@link Scorer}), ואחר כך הסדר
     * (קבצים לפני אפליקציות). בתוך דוגמה - כל החלוקות האפשריות של המילים לפרטים, הקצרות קודם.
     */
    public static Match match(List<Tool> tools, String t, Scorer sc) {
        String[] w = t.split(" ");
        Match best = null;
        for (Tool tool : tools) {
            for (List<Tok> p : tool.patterns) {
                List<String[]> found = new ArrayList<>();
                walk(p, 0, w, 0, new String[p.size()], found);
                for (String[] vals : found) {
                    int lits = 0, score = 0;
                    boolean ok = true;
                    Map<String, String> values = new LinkedHashMap<>();
                    for (int i = 0; i < p.size() && ok; i++) {
                        Tok k = p.get(i);
                        if (k.slot == null) {
                            if (vals[i] != null) lits++;
                            continue;
                        }
                        values.put(k.slot, vals[i]);
                        String type = tool.params.get(k.slot);
                        int s = TEXT.equals(type) ? 0 : sc.score(type, vals[i]);
                        if (s < 0) ok = false;
                        else score += s;
                    }
                    if (!ok) continue;
                    if (best == null || lits > best.literals || (lits == best.literals && score > best.score)) {
                        best = new Match(tool, values, lits, score);
                    }
                }
            }
        }
        return best;
    }

    private static void walk(List<Tok> p, int ti, String[] w, int wi, String[] vals, List<String[]> out) {
        if (out.size() >= 8) return;
        if (ti == p.size()) {
            if (wi == w.length) out.add(vals.clone());
            return;
        }
        Tok k = p.get(ti);
        if (k.lit != null) {
            if (wi < w.length && HebText.fold(w[wi]).equals(k.lit)) {
                vals[ti] = w[wi];
                walk(p, ti + 1, w, wi + 1, vals, out);
                vals[ti] = null;
            }
            if (k.opt) walk(p, ti + 1, w, wi, vals, out);
            return;
        }
        if (wi >= w.length) return;
        String first = w[wi];
        String pre = k.prefix;
        if (!pre.isEmpty()) {
            String bare = pre.endsWith("-") ? pre.substring(0, pre.length() - 1) : pre;
            if (first.startsWith(pre)) first = first.substring(pre.length());
            else if (first.startsWith(bare)) first = first.substring(bare.length());
            else return;
            if (first.startsWith("-")) first = first.substring(1);
            if (first.isEmpty()) return;
        }
        StringBuilder v = new StringBuilder(first);
        for (int end = wi + 1; end <= w.length && end - wi <= 10; end++) {
            if (end > wi + 1) v.append(' ').append(w[end - 1]);
            vals[ti] = v.toString();
            walk(p, ti + 1, w, end, vals, out);
        }
        vals[ti] = null;
    }

    /** כל המילים הקבועות בדוגמאות - כדי שתיקון השגיאות לא "יתקן" אותן ({@link Brain#knownNames}). */
    public static Set<String> words(List<Tool> tools) {
        Set<String> out = new LinkedHashSet<>();
        for (Tool t : tools) {
            for (List<Tok> p : t.patterns) for (Tok k : p) if (k.lit != null) out.add(k.lit);
        }
        return out;
    }

    // ---------- תבניות ----------

    /** מילוי {פרט}, {פרט.name}, {פרט.number}. encode = קידוד לכתובת/Intent (UTF-8, %XX). */
    public static String fill(String template, Map<String, String> v, boolean encode) {
        if (template == null) return null;
        Matcher m = PH.matcher(template);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String key = m.group(1) + (m.group(2) == null ? "" : m.group(2));
            String val = v.get(key);
            if (val == null) val = v.get(m.group(1));
            if (val == null) val = "";
            m.appendReplacement(sb, Matcher.quoteReplacement(encode ? encode(val) : val));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** כמו encodeURIComponent: רק A-Z a-z 0-9 - _ . ~ נשארים; כך ערך לא יכול לשבור את ה-Intent (; = #). */
    static String encode(String s) {
        StringBuilder b = new StringBuilder();
        for (byte x : s.getBytes(StandardCharsets.UTF_8)) {
            int c = x & 0xff;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.' || c == '~') {
                b.append((char) c);
            } else {
                b.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16))).append(Character.toUpperCase(Character.forDigit(c & 15, 16)));
            }
        }
        return b.toString();
    }

    // ---------- שמירה ----------

    /** הקבצים שיובאו: {שם, תוכן}. */
    public static List<String[]> files(Env env) {
        List<String[]> out = new ArrayList<>();
        String s = env.read(FILE);
        if (s == null || s.trim().isEmpty()) return out;
        try {
            Object root = Json.parse(s);
            if (!(root instanceof List)) return out;
            for (Object o : (List<?>) root) {
                if (!(o instanceof Map)) continue;
                Object n = ((Map<?, ?>) o).get("name"), j = ((Map<?, ?>) o).get("json");
                if (n instanceof String && j instanceof String) out.add(new String[]{(String) n, (String) j});
            }
        } catch (IllegalArgumentException e) {
            env.log("tools.json פגום: " + e.getMessage());
        }
        return out;
    }

    static void saveFiles(Env env, List<String[]> files) {
        StringBuilder sb = new StringBuilder("[\n");
        for (int i = 0; i < files.size(); i++) {
            sb.append("{\"name\":").append(Json.quote(files.get(i)[0])).append(",\"json\":").append(Json.quote(files.get(i)[1])).append('}');
            sb.append(i + 1 < files.size() ? ",\n" : "\n");
        }
        env.write(FILE, sb.append(']').toString());
    }

    /** הוספה או החלפה של קובץ באותו שם. false = כבר יש יותר מדי קבצים. */
    public static boolean addFile(Env env, String name, String json) {
        List<String[]> l = files(env);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i)[0].equals(name)) {
                l.set(i, new String[]{name, json});
                saveFiles(env, l);
                return true;
            }
        }
        if (l.size() >= MAX_FILES) return false;
        l.add(new String[]{name, json});
        saveFiles(env, l);
        return true;
    }

    /** מחיקת הקובץ שממנו הגיע הכלי (source = "file:<שם>"). */
    public static boolean removeFile(Env env, String source) {
        List<String[]> l = files(env);
        for (int i = 0; i < l.size(); i++) {
            if (("file:" + l.get(i)[0]).equals(source)) {
                l.remove(i);
                saveFiles(env, l);
                return true;
            }
        }
        return false;
    }
}
