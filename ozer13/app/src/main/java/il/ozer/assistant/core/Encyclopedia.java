// מקור: "עוזר אישי" של יאיר דניאל (github.com/YairDaniel11/ozer-ishi-android, Wiki.java), עם שינויים.
package il.ozer.assistant.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import il.ozer.assistant.zim.ZimFile;

/** חיפוש ערך בספרי ZIM (ויקיפדיה, המכלול, ויקימילון...) והפיכתו לפסקאות טקסט להצגה ולהקראה. */
public final class Encyclopedia {
    private Encyclopedia() {
    }

    public static final class Article {
        public final String title, source;
        public final List<String> paragraphs;

        Article(String title, String source, List<String> paragraphs) {
            this.title = title;
            this.source = source;
            this.paragraphs = paragraphs;
        }
    }

    /** האם יש ספר ששמו מכיל את הטקסט (למשל "מילון"). */
    static boolean has(List<Env.Book> books, String nameContains) {
        for (Env.Book b : books) if (b.name != null && b.name.toLowerCase().contains(nameContains.toLowerCase())) return true;
        return false;
    }

    /** only: רק בספרים ששמם מכיל את הטקסט, או null לכולם. null אם לא נמצא. */
    public static Article lookup(Env env, List<Env.Book> books, String query, String only) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty() || books.isEmpty()) return null;
        List<String> tries = new ArrayList<>();
        tries.add(q);
        // "הרמב"ם" -> "רמב"ם", "הכותל" -> "כותל"
        if (q.length() > 3 && q.charAt(0) == 'ה') tries.add(q.substring(1));
        // שם עם אות ראשונה גדולה (ערכים באנגלית)
        if (!q.isEmpty() && Character.isLowerCase(q.charAt(0))) tries.add(Character.toUpperCase(q.charAt(0)) + q.substring(1));
        for (String t : tries) {
            for (Env.Book b : books) {
                if (!usable(b, only)) continue;
                try {
                    Article a = exact(b, t);
                    if (a != null) return a;
                } catch (Throwable e) {
                    env.log("ZIM: " + e);
                }
            }
        }
        // התאמה חכמה (אותיות סופיות, אותיות שימוש) - רק כותרת קרובה מספיק לשאילתה
        for (String t : tries) {
            for (Env.Book b : books) {
                if (!usable(b, only)) continue;
                try {
                    for (ZimFile.Entry e : b.zim.suggest(t, 4)) {
                        if (!close(ZimFile.displayTitle(e), t)) continue;
                        Article a = read(b, e);
                        if (a != null) return a;
                    }
                } catch (Throwable e) {
                    env.log("ZIM: " + e);
                }
            }
        }
        return null;
    }

    private static boolean usable(Env.Book b, String only) {
        return b.zim != null && (only == null || b.name != null && b.name.toLowerCase().contains(only.toLowerCase()));
    }

    /** הכותרת קרובה מספיק לשאילתה (לא ערך אחר שרק מתחיל באותן אותיות). */
    static boolean close(String title, String q) {
        String a = HebText.fold(title), b = HebText.fold(q);
        int paren = a.indexOf(" (");
        if (paren > 0) a = a.substring(0, paren);
        return a.equals(b) || a.length() <= b.length() + 2;
    }

    private static Article exact(Env.Book b, String q) throws IOException {
        ZimFile z = b.zim;
        String url = q.replace(' ', '_');
        ZimFile.Entry e = z.find(z.contentNs, url);
        if (e == null && !z.newScheme) e = z.find('A', url);
        if (e == null) return null;
        return read(b, e);
    }

    private static Article read(Env.Book b, ZimFile.Entry e) throws IOException {
        ZimFile.Entry t = b.zim.resolve(e);
        if (t == null || t.mime == null || !t.mime.startsWith("text/html")) return null;
        List<String> paras = paragraphs(new String(b.zim.content(t), ZimFile.UTF8));
        if (paras.isEmpty()) return null;
        return new Article(ZimFile.displayTitle(t), b.name, paras);
    }

    // ---------- HTML -> פסקאות ----------

    private static final Pattern P = Pattern.compile("(?is)<(p|dd|li)[^>]*>(.*?)</\\1>");
    private static final Pattern DROP = Pattern.compile(
            "(?is)<(script|style|sup|table|figure|math)[^>]*>.*?</\\1>|<span[^>]*class=\"[^\"]*(mwe-math|reference)[^\"]*\"[^>]*>.*?</span>");
    private static final Pattern TAGS = Pattern.compile("(?s)<[^>]*>");
    private static final Pattern REFS = Pattern.compile("\\[(\\d+|דרוש מקור|הערה \\d+|[a-z])\\]");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern ENTITY = Pattern.compile("&#(x?)([0-9a-fA-F]+);");

    /** פסקאות טקסט מתוך HTML של ערך: רק &lt;p&gt; (ובמילון - גם הגדרות ברשימה), בלי הערות שוליים וטבלאות. */
    public static List<String> paragraphs(String html) {
        List<String> out = new ArrayList<>();
        boolean dictionary = !html.contains("<p") || html.contains("<ol");
        Matcher m = P.matcher(html);
        while (m.find() && out.size() < 40) {
            String tag = m.group(1).toLowerCase();
            if (!tag.equals("p") && !dictionary) continue;
            String t = DROP.matcher(m.group(2)).replaceAll(" ");
            t = TAGS.matcher(t).replaceAll("");
            t = entities(t);
            t = REFS.matcher(t).replaceAll("");
            t = SPACES.matcher(t).replaceAll(" ").trim();
            t = t.replace(" ,", ",").replace(" .", ".").replace("( ", "(").replace(" )", ")");
            int min = tag.equals("p") ? 25 : 8;
            if (t.length() >= min && !out.contains(t)) out.add(t);
        }
        return out;
    }

    static String entities(String s) {
        s = s.replace("&nbsp;", " ").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&#39;", "'").replace("&rlm;", "").replace("&lrm;", "");
        Matcher m = ENTITY.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String rep;
            try {
                int cp = Integer.parseInt(m.group(2), m.group(1).length() > 0 ? 16 : 10);
                rep = new String(Character.toChars(cp));
            } catch (RuntimeException e) {
                rep = "";
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        m.appendTail(sb);
        return sb.toString().replace("&amp;", "&");
    }

    /** הקטע הבא: כמה פסקאות, עד כ-600 תווים (פסקה ארוכה - לבד). מחזיר את המיקום החדש ב-pos[0]. */
    static String chunk(Article a, int[] pos) {
        StringBuilder sb = new StringBuilder();
        while (pos[0] < a.paragraphs.size()) {
            String p = a.paragraphs.get(pos[0]);
            if (sb.length() > 0 && sb.length() + p.length() > 600) break;
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(p);
            pos[0]++;
        }
        return sb.toString();
    }
}
