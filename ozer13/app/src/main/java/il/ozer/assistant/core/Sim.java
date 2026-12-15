package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * דמיון בין משפטים לפי רצפים של שלוש אותיות (Dice על טריגרמות, אחרי קיפול אותיות סופיות וניקוד).
 * עמיד לשגיאות הקלדה, לאותיות שימוש ולסדר מילים, בלי מודל ובלי הורדה. משמש להשוואת בקשה שלא הובנה
 * לדוגמאות של הכישורים ({@link Examples}). שלב הבא (backlog): מקודד משפטים על ONNX Runtime באותו ממשק.
 */
public final class Sim {
    private Sim() {
    }

    /** כישור והציון הגבוה ביותר של אחת הדוגמאות שלו. */
    public static final class Hit {
        public final Examples.Skill skill;
        public final double score;
        public final String example;

        Hit(Examples.Skill skill, double score, String example) {
            this.skill = skill;
            this.score = score;
            this.example = example;
        }

        @Override
        public String toString() {
            return skill.id + ":" + String.format(java.util.Locale.ROOT, "%.2f", score) + "(" + example + ")";
        }
    }

    /** ציון מינימלי להרצה ישירה של כישור, והפער הנדרש מהכישור השני. */
    static final double DIRECT = 0.72, MARGIN = 0.12;

    private static final java.util.Set<String> STOP = new java.util.HashSet<>(java.util.Arrays.asList(
            "את", "של", "לי", "בבקשה", "תגיד", "עכשיו", "אפשר", "רגע"));

    static Map<String, Integer> grams(String s) {
        Map<String, Integer> g = new HashMap<>();
        StringBuilder sb = new StringBuilder();
        for (String w : HebText.fold(s).split("\\s+")) {
            if (w.isEmpty() || STOP.contains(w)) continue;
            sb.append(' ').append(w);
        }
        String t = sb.append(' ').toString();
        for (int i = 0; i + 3 <= t.length(); i++) {
            String k = t.substring(i, i + 3);
            if (k.trim().isEmpty()) continue;
            g.merge(k, 1, Integer::sum);
        }
        return g;
    }

    /** Dice בין שני משפטים, 0 עד 1. */
    public static double dice(String a, String b) {
        return dice(grams(a), grams(b));
    }

    static double dice(Map<String, Integer> a, Map<String, Integer> b) {
        int na = 0, nb = 0, both = 0;
        for (int v : a.values()) na += v;
        for (int v : b.values()) nb += v;
        if (na == 0 || nb == 0) return 0;
        for (Map.Entry<String, Integer> e : a.entrySet()) {
            Integer o = b.get(e.getKey());
            if (o != null) both += Math.min(e.getValue(), o);
        }
        return 2.0 * both / (na + nb);
    }

    /** הכישורים לפי הדמיון לבקשה, מהגבוה לנמוך. */
    public static List<Hit> rank(String t) {
        Map<String, Integer> q = grams(t);
        List<Hit> out = new ArrayList<>();
        for (Examples.Skill k : Examples.ALL) {
            double best = 0;
            String ex = null;
            for (String e : k.examples) {
                double d = dice(q, grams(e));
                if (d > best) {
                    best = d;
                    ex = e;
                }
            }
            if (ex != null) out.add(new Hit(k, best, ex));
        }
        Collections.sort(out, (a, b) -> Double.compare(b.score, a.score));
        return out;
    }

    /** כישור ישיר שהבקשה קרובה אליו מספיק (ורחוקה מספיק מהשני) כדי להריץ אותו בלי לשאול, או null. */
    public static Hit direct(String t) {
        List<Hit> r = rank(t);
        if (r.isEmpty()) return null;
        Hit top = r.get(0);
        if (!top.skill.direct || top.skill.tap == null || top.score < DIRECT) return null;
        if (r.size() > 1 && !sameTap(r.get(1), top) && top.score - r.get(1).score < MARGIN) return null;
        return top;
    }

    private static boolean sameTap(Hit a, Hit b) {
        return a.skill.tap != null && a.skill.tap.equals(b.skill.tap);
    }
}
