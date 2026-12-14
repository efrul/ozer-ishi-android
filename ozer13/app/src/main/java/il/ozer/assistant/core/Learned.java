package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;

/**
 * ניסוחים שהעוזר למד מהמשתמש: אחרי "לא הבנתי" עם הצעות, בחירה באחת ההצעות (תוך 3 דקות) נשמרת -
 * והפעם הבאה שאותה בקשה נאמרת (אחרי נרמול) היא רצה כמו הבחירה, בלי לשאול. בלי אימון ובלי מודל.
 * נשמר בהעדפה "learned": שורה לכל ניסוח, "בקשה\tבחירה", עד MAX (הישנים נמחקים).
 */
public final class Learned {
    private Learned() {
    }

    static final String PREF = "learned";
    static final int MAX = 100;
    static final long WINDOW_MS = 3 * 60 * 1000;

    static List<String[]> all(Env env) {
        List<String[]> out = new ArrayList<>();
        String s = env.pref(PREF, "");
        if (s == null || s.isEmpty()) return out;
        for (String line : s.split("\n")) {
            int tab = line.indexOf('\t');
            if (tab > 0 && tab < line.length() - 1) out.add(new String[]{line.substring(0, tab), line.substring(tab + 1)});
        }
        return out;
    }

    private static String key(String t) {
        return HebText.fold(t).replaceAll("\\s+", " ").trim();
    }

    /** מה המשתמש בחר בפעם הקודמת שאמר את הבקשה הזו, או null. */
    public static String get(Env env, String t) {
        String k = key(t);
        for (String[] e : all(env)) if (key(e[0]).equals(k)) return e[1];
        return null;
    }

    public static void add(Env env, String request, String choice) {
        if (request == null || choice == null || key(request).equals(key(choice))) return;
        List<String[]> l = all(env);
        String k = key(request);
        l.removeIf(e -> key(e[0]).equals(k));
        l.add(new String[]{request.replace('\n', ' ').replace('\t', ' '), choice.replace('\n', ' ').replace('\t', ' ')});
        while (l.size() > MAX) l.remove(0);
        StringBuilder sb = new StringBuilder();
        for (String[] e : l) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(e[0]).append('\t').append(e[1]);
        }
        env.setPref(PREF, sb.toString());
    }

    public static void clear(Env env) {
        env.setPref(PREF, "");
    }
}
