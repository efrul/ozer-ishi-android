package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** חיפוש אנשי קשר לפי שם מדובר (התאמה מלאה, מילים, תחילית, שגיאת אות אחת), וכינויים ("אמא" = רחל כהן). */
public final class People {
    private People() {
    }

    public static final class Person {
        public final String name;
        public final List<String> numbers = new ArrayList<>();
        public int score;
        /** ההתאמה נשענת על מילה שרק דומה לשם (שגיאת אות), לא על מילה מהשם: לא מחייגים בלי לשאול. */
        public boolean loose;

        Person(String n) {
            name = n;
        }
    }

    /** עד max תוצאות, הטובות קודם, רק קרובות לטובה ביותר. */
    public static List<Person> find(List<Env.Contact> all, String query, int max) {
        String q = norm(query);
        List<Person> out = new ArrayList<>();
        if (q.isEmpty()) return out;
        Map<String, Person> byName = new LinkedHashMap<>();
        for (Env.Contact c : all) {
            if (c.name == null || c.numbers.isEmpty()) continue;
            int s = score(norm(c.name), q);
            if (s <= 0) continue;
            Person p = byName.get(c.name);
            if (p == null) {
                p = new Person(c.name);
                p.score = s;
                p.loose = loose(norm(c.name), q);
                byName.put(c.name, p);
            }
            for (String num : c.numbers) {
                String clean = num.replaceAll("[^0-9+*#]", "");
                if (!clean.isEmpty() && !p.numbers.contains(clean)) p.numbers.add(clean);
            }
        }
        out.addAll(byName.values());
        Collections.sort(out, (a, b) -> b.score - a.score);
        int best = out.isEmpty() ? 0 : out.get(0).score;
        List<Person> top = new ArrayList<>();
        for (Person p : out) {
            if (top.size() >= max || p.score < best - 15) break;
            if (!p.numbers.isEmpty()) top.add(p);
        }
        return top;
    }

    static String norm(String s) {
        return HebText.fold(s).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** 0 = לא מתאים; 100 = זהה. כל מילה בשאילתה חייבת להתאים למילה בשם. */
    static int score(String name, String q) {
        if (name.equals(q)) return 100;
        String[] nw = name.split(" "), qw = q.split(" ");
        int exact = 0, fuzzy = 0;
        for (String a : qw) {
            int best = 0;
            for (String b : nw) {
                if (b.equals(a)) best = Math.max(best, 3);
                else if (b.startsWith(a) && a.length() >= 2) best = Math.max(best, 2);
                else if (a.length() >= 3 && Txt.editDistance(a, b) <= 1) best = Math.max(best, 1);
            }
            if (best == 0) return 0;
            if (best >= 2) exact += best;
            else fuzzy++;
        }
        int s = 40 + exact * 10 + fuzzy * 4 - Math.max(0, nw.length - qw.length) * 3;
        return Math.max(1, Math.min(99, s));
    }

    /** האם יש בשאילתה מילה שמתאימה לשם רק בדמיון (שגיאת אות אחת) ולא כמילה או כתחילית שלו. */
    static boolean loose(String name, String q) {
        if (name.equals(q)) return false;
        String[] nw = name.split(" ");
        for (String a : q.split(" ")) {
            boolean firm = false;
            for (String b : nw) if (b.equals(a) || (b.startsWith(a) && a.length() >= 2)) firm = true;
            if (!firm) return true;
        }
        return false;
    }

    // ---------- כינויים (בהגדרות: שורה לכל כינוי, "כינוי\tשם") ----------

    public static LinkedHashMap<String, String> nicknames(Env env) {
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        String s = env.pref("nicknames", "");
        for (String line : s.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab <= 0) continue;
            m.put(line.substring(0, tab).trim(), line.substring(tab + 1).trim());
        }
        return m;
    }

    public static void setNickname(Env env, String nick, String name) {
        LinkedHashMap<String, String> m = nicknames(env);
        String key = null;
        for (String k : m.keySet()) if (norm(k).equals(norm(nick))) key = k;
        if (key != null) m.remove(key);
        if (name != null) m.put(nick.trim(), name.trim());
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : m.entrySet()) sb.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        env.setPref("nicknames", sb.toString());
    }

    /** השם שהכינוי מפנה אליו (גם "לאמא", "האמא"), או null. */
    public static String nickname(Env env, String spoken) {
        String n = norm(spoken);
        if (n.isEmpty()) return null;
        for (Map.Entry<String, String> e : nicknames(env).entrySet()) {
            String k = norm(e.getKey());
            if (k.equals(n)) return e.getValue();
            if (n.length() > 2 && (n.charAt(0) == 'ל' || n.charAt(0) == 'ה') && k.equals(n.substring(1))) return e.getValue();
        }
        return null;
    }
}
