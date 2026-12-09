// מקור: "עוזר אישי" של יאיר דניאל (github.com/YairDaniel11/ozer-ishi-android, Commands.java), עם שינויים.
package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;

/**
 * "הפקודות שלי": שמות שהמשתמש בוחר לאפליקציה, לקיצור דרך, למאקרו של מאקרו דרואיד או לבקשה לעוזר.
 * נשמרות בהגדרות (commands): שורה = id\tסוג\tדגלים\tשם|שם...\tתווית\tיעד (בריחה: \\ \t \n \r \p).
 */
public final class Commands {
    private Commands() {
    }

    public static final int APP = 0, SHORTCUT = 1, ACTIVITY = 2, MACRO = 3, REQUEST = 4;
    /** המילים שאחרי השם נשלחות הלאה (למאקרו ב-text, לבקשה - בסופה). */
    public static final int REST = 1;
    /** מאקרו שעונה. */
    public static final int REPLY = 2;
    public static final int MAX_COMMANDS = 100, MAX_NAMES = 10;

    public static final class Cmd {
        public long id;
        public int type;
        public final List<String> names = new ArrayList<>();
        /** APP: חבילה; ACTIVITY: "חבילה/מחלקה"; SHORTCUT: Intent.toUri; MACRO: שם המאקרו; REQUEST: הבקשה. */
        public String target = "";
        public String label = "";
        public int flags;

        public boolean rest() {
            return (flags & REST) != 0;
        }

        public boolean reply() {
            return (flags & REPLY) != 0;
        }

        public String name() {
            return names.isEmpty() ? label : names.get(0);
        }

        /** מה יקרה כשאומרים את השם ("אפתח את האפליקציה רדיו"). */
        public String action() {
            switch (type) {
                case MACRO: return "אפעיל במאקרו דרואיד את המאקרו \"" + label + "\"";
                case REQUEST: return "אבצע את הבקשה \"" + label + "\"";
                case SHORTCUT: return "אפעיל את קיצור הדרך \"" + label + "\"";
                default: return "אפתח את " + what();
            }
        }

        public String what() {
            switch (type) {
                case APP: return "האפליקציה " + label;
                case SHORTCUT: return "קיצור הדרך \"" + label + "\"";
                case ACTIVITY: return "המסך \"" + label + "\"";
                case MACRO: return "המאקרו \"" + label + "\"";
                default: return "הבקשה \"" + label + "\"";
            }
        }
    }

    public static final class Match {
        public final Cmd cmd;
        public final String name, rest;

        Match(Cmd c, String name, String rest) {
            cmd = c;
            this.name = name;
            this.rest = rest;
        }
    }

    // ---------- שמירה ----------

    public static synchronized List<Cmd> load(Env env) {
        return parse(env.pref("commands", ""));
    }

    public static synchronized void save(Env env, List<Cmd> l) {
        env.setPref("commands", format(l));
    }

    public static List<Cmd> parse(String s) {
        List<Cmd> out = new ArrayList<>();
        if (s == null) return out;
        for (String line : s.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 6) continue;
            try {
                Cmd c = new Cmd();
                c.id = Long.parseLong(f[0].trim());
                c.type = Integer.parseInt(f[1].trim());
                c.flags = Integer.parseInt(f[2].trim());
                if (!f[3].isEmpty()) for (String n : f[3].split("\\|", -1)) {
                    String u = unesc(n).trim();
                    if (!u.isEmpty()) c.names.add(u);
                }
                c.label = unesc(f[4]);
                c.target = unesc(f[5]);
                if (c.type < APP || c.type > REQUEST || c.target.isEmpty()) continue;
                out.add(c);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public static String format(List<Cmd> l) {
        StringBuilder sb = new StringBuilder();
        for (Cmd c : l) {
            sb.append(c.id).append('\t').append(c.type).append('\t').append(c.flags).append('\t');
            for (int i = 0; i < c.names.size(); i++) {
                if (i > 0) sb.append('|');
                sb.append(esc(c.names.get(i)));
            }
            sb.append('\t').append(esc(c.label)).append('\t').append(esc(c.target)).append('\n');
        }
        return sb.toString();
    }

    static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '\\': sb.append("\\\\"); break;
                case '\t': sb.append("\\t"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '|': sb.append("\\p"); break;
                default: sb.append(ch);
            }
        }
        return sb.toString();
    }

    static String unesc(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                sb.append(n == 't' ? '\t' : n == 'n' ? '\n' : n == 'r' ? '\r' : n == 'p' ? '|' : n);
            } else sb.append(ch);
        }
        return sb.toString();
    }

    /** "חבילה/מחלקה" -> {חבילה, מחלקה}, או null. */
    public static String[] component(String target) {
        int slash = target == null ? -1 : target.indexOf('/');
        if (slash <= 0 || slash == target.length() - 1) return null;
        return new String[]{target.substring(0, slash), target.substring(slash + 1)};
    }

    /** הבקשה שמתחילה מתן שם לפקודה (לכפתור "שם אחר"). */
    public static String nameRequest(List<Cmd> all, Cmd c) {
        if (!c.names.isEmpty()) return "הוסף שם לפקודה " + c.names.get(0);
        Cmd n = newest(all);
        return n != null && n.id == c.id ? "תן שם לפקודה החדשה" : "הוסף שם לפקודה " + c.label;
    }

    public static Cmd byId(List<Cmd> l, long id) {
        for (Cmd c : l) if (c.id == id) return c;
        return null;
    }

    public static Cmd newest(List<Cmd> l) {
        Cmd n = null;
        for (Cmd c : l) if (n == null || c.id > n.id) n = c;
        return n;
    }

    public static synchronized Cmd add(Env env, Cmd c) {
        List<Cmd> l = load(env);
        if (l.size() >= MAX_COMMANDS) return null;
        long id = 1;
        for (Cmd x : l) id = Math.max(id, x.id + 1);
        c.id = id;
        l.add(c);
        save(env, l);
        return c;
    }

    public static synchronized void put(Env env, Cmd c) {
        List<Cmd> l = load(env);
        for (int i = 0; i < l.size(); i++) if (l.get(i).id == c.id) l.set(i, c);
        save(env, l);
    }

    public static synchronized void remove(Env env, long id) {
        List<Cmd> l = load(env);
        l.removeIf(c -> c.id == id);
        save(env, l);
    }

    public static synchronized Cmd addName(Env env, long id, String name) {
        List<Cmd> l = load(env);
        Cmd c = byId(l, id);
        if (c == null || c.names.size() >= MAX_NAMES) return null;
        c.names.add(clean(name));
        save(env, l);
        return c;
    }

    public static synchronized Cmd removeName(Env env, String name) {
        List<Cmd> l = load(env);
        String k = key(name);
        for (Cmd c : l) {
            for (int i = 0; i < c.names.size(); i++) {
                if (key(c.names.get(i)).equals(k)) {
                    c.names.remove(i);
                    save(env, l);
                    return c;
                }
            }
        }
        return null;
    }

    public static String clean(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('|', ' ').replaceAll("\\s+", " ").trim();
    }

    // ---------- השוואת שמות ----------

    static String key1(String w) {
        return HebText.fold(w).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (String w : s.split("[^\\p{L}\\p{M}\\p{N}'\"׳״]+")) if (!key1(w).isEmpty()) out.add(w);
        return out;
    }

    public static String key(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : tokens(s)) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(key1(w));
        }
        return sb.toString();
    }

    private static List<String> keys(List<String> words) {
        List<String> out = new ArrayList<>(words.size());
        for (String w : words) out.add(key1(w));
        return out;
    }

    /** פעלים לפני השם ("הפעל X", "תפתח את X"). לא "הדלק"/"כבה" - כדי ש"כבה X" לא יפעיל את X. */
    private static final String[] VERBS = {
            "הפעל", "תפעיל", "הפעילי", "תפעילי", "פתח", "תפתח", "פתחי", "תפתחי", "הרץ", "תריץ", "הריצי", "תריצי",
            "בצע", "תבצע", "בצעי", "תבצעי", "עשה", "תעשה", "עשי", "תעשי", "כנס", "תכנס", "תיכנס", "היכנס", "הכנס"};
    private static final String[] ENTER = {"כנס", "תכנס", "תיכנס", "היכנס", "הכנס"};

    private static boolean in(String[] list, String k) {
        for (String v : list) if (key1(v).equals(k)) return true;
        return false;
    }

    static int verbEnd(List<String> kw, boolean[] enter) {
        if (kw.isEmpty() || !in(VERBS, kw.get(0))) return 0;
        enter[0] = in(ENTER, kw.get(0));
        int i = 1;
        if (i < kw.size() && kw.get(i).equals(key1("לי"))) i++;
        if (i < kw.size() && kw.get(i).equals(key1("את"))) i++;
        if (i < kw.size() && kw.get(i).matches(key1("הפקודה") + "|" + key1("פקודה") + "|" + key1("המאקרו") + "|"
                + key1("מאקרו") + "|" + key1("הקיצור") + "|" + key1("קיצור"))) i++;
        return i < kw.size() ? i : 0;
    }

    static int matchAt(List<String> kw, int s, List<String> name, boolean afterVerb, boolean enter, boolean fuzzy) {
        if (s + name.size() > kw.size()) return -1;
        int errors = 0;
        for (int i = 0; i < name.size(); i++) {
            String k = kw.get(s + i), n = name.get(i);
            if (k.equals(n)) continue;
            if (i == 0 && afterVerb && (k.equals(key1("ה") + n) || enter && k.equals(key1("ל") + n))) continue;
            if (fuzzy && errors == 0 && n.length() >= 3 && k.length() >= 3 && within1(k, n)) {
                errors++;
                continue;
            }
            return -1;
        }
        return s + name.size();
    }

    static boolean within1(String a, String b) {
        if (a.equals(b)) return true;
        int la = a.length(), lb = b.length();
        if (Math.abs(la - lb) > 1) return false;
        int i = 0;
        while (i < la && i < lb && a.charAt(i) == b.charAt(i)) i++;
        if (la == lb) return a.substring(i + 1).equals(b.substring(i + 1));
        if (la > lb) return a.substring(i + 1).equals(b.substring(i));
        return a.substring(i).equals(b.substring(i + 1));
    }

    /** הפקודה שהשם שלה נאמר (לבד או אחרי פועל). REST - מילים מותרות אחרי השם. fuzzy - שגיאת אות אחת. */
    public static Match find(List<Cmd> all, String text, boolean fuzzy) {
        List<String> words = tokens(text);
        if (words.isEmpty()) return null;
        List<String> kw = keys(words);
        boolean[] enter = {false};
        int verb = verbEnd(kw, enter);
        Match best = null;
        int bestScore = -1;
        for (Cmd c : all) {
            for (String n : c.names) {
                List<String> nk = keys(tokens(n));
                if (nk.isEmpty()) continue;
                if (fuzzy && key(n).replace(" ", "").length() < 4) continue;
                for (int pass = 0; pass < 2; pass++) {
                    int s = pass == 0 ? 0 : verb;
                    if (pass == 1 && verb == 0) break;
                    int end = matchAt(kw, s, nk, pass == 1, enter[0], fuzzy);
                    if (end < 0) continue;
                    boolean whole = end == kw.size();
                    if (!whole && (fuzzy || !c.rest())) continue;
                    int score = nk.size() * 4 + (whole ? 2 : 0) + (pass == 0 ? 1 : 0);
                    if (score > bestScore) {
                        bestScore = score;
                        StringBuilder rest = new StringBuilder();
                        for (int i = end; i < words.size(); i++) {
                            if (rest.length() > 0) rest.append(' ');
                            rest.append(words.get(i));
                        }
                        best = new Match(c, n, rest.toString());
                    }
                }
            }
        }
        return best;
    }

    public static List<String> allNames(List<Cmd> all) {
        List<String> out = new ArrayList<>();
        for (Cmd c : all) out.addAll(c.names);
        return out;
    }

    public static Cmd byName(List<Cmd> all, String name) {
        String k = key(name);
        if (k.isEmpty()) return null;
        for (Cmd c : all) for (String n : c.names) if (key(n).equals(k)) return c;
        for (Cmd c : all) if (key(c.label).equals(k)) return c;
        for (Cmd c : all) for (String n : c.names) {
            String nk = key(n);
            if (k.equals(key1("ה") + nk) || k.equals(key1("ל") + nk)) return c;
        }
        return null;
    }

    private static final String[] RESERVED = {
            "כן", "לא", "אישור", "ביטול", "בטל", "תבטל", "עזוב", "בטח", "נכון", "אוקיי", "אוקי",
            "עזרה", "המשך", "תמשיך", "עוד", "הלאה", "ועוד", "חירום", "הצילו", "מצב חירום",
            "עצור", "תעצור", "סיים", "סיימתי", "זהו", "מה השעה", "חזור על זה", "תחזור על זה",
            "פקודות", "הפקודות שלי", "פקודה חדשה", "רשימה", "רשימה חדשה", "רשימת קניות", "הכתבה"};

    public static boolean reserved(String name) {
        String k = key(name);
        for (String r : RESERVED) if (key(r).equals(k)) return true;
        return emergency(name);
    }

    /** ביטוי חירום - לעולם לא שם. */
    public static boolean emergency(String s) {
        String k = " " + key(s) + " ";
        return k.contains(key("חירום")) || k.contains(key("דחוף")) || k.contains(" " + key("הצילו") + " ")
                || k.contains(" " + key("עזרה מהר") + " ");
    }

    /** בעיה בשם חדש (הודעה), או null. */
    public static String nameProblem(List<Cmd> all, Cmd self, String name) {
        String k = key(name);
        if (k.replace(" ", "").length() < 2) return "השם קצר מדי.";
        if (name.trim().length() > 40 || k.split(" ").length > 6) return "השם ארוך מדי. עדיף שם של מילה או שתיים.";
        if (reserved(name)) return "\"" + name.trim() + "\" היא מילה שהעוזר כבר משתמש בה. כדאי לבחור שם אחר.";
        for (Cmd c : all) for (String n : c.names) {
            if (!key(n).equals(k)) continue;
            if (self != null && c.id == self.id) return "כבר יש לפקודה הזו את השם הזה.";
            return "כבר יש פקודה בשם הזה (" + c.what() + ").";
        }
        return null;
    }
}
