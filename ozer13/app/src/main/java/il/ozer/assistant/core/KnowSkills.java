package il.ozer.assistant.core;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** ידע: אנציקלופדיה ומילון (ספרי ZIM), מחשבון, המרת יחידות, גימטריה. */
final class KnowSkills {
    private final Brain b;
    private final Env env;

    KnowSkills(Brain b) {
        this.b = b;
        env = b.env;
    }

    static final Pattern WIKI = Pattern.compile(
            "^(מי (זה|זאת|היה|הייתה|היתה|הוא|היא|הם|היו)|מה (זה|זאת|זו|הוא|היא|הם|הן|היה|הייתה|פירוש|המשמעות של)|"
                    + "ספר לי על|תספר לי על|ספרי לי על|תספרי לי על|מידע על|חפש|תחפש|חפשי|תחפשי|חפש בויקיפדיה|ויקיפדיה|אנציקלופדיה|"
                    + "מה אתה יודע על|מה את יודעת על|הסבר על|תסביר על|תסביר לי מה זה|הסבר מה זה|תסביר לי על)\\s+(.+)$");

    static String wikiQuery(String t) {
        Matcher m = WIKI.matcher(t);
        if (!m.find()) return null;
        String q = m.group(m.groupCount()).trim();
        if (q.startsWith("על ")) q = q.substring(3);
        return q.isEmpty() ? null : q;
    }

    private static final Pattern WEB = Pattern.compile("^(באינטרנט|בגוגל|ברשת|ברשת האינטרנט)\\s+(.+)$|^(.+?)\\s+(באינטרנט|בגוגל)$");

    Reply lookup(String q, boolean explicit) {
        Matcher w = WEB.matcher(q);
        if (explicit && w.find()) {
            String what = w.group(2) != null ? w.group(2) : w.group(3);
            return new Reply("חיפוש באינטרנט", "search", what + "\nהעוזר עובד בלי אינטרנט. אפשר לפתוח את החיפוש בדפדפן.")
                    .act(Action.WEB, "חפש בדפדפן", what, "search");
        }
        List<Env.Book> books = env.books();
        if (books.isEmpty()) {
            if (!explicit) return null;
            Reply r = Reply.fail("אין עדיין ספרים (קובצי ZIM) במכשיר. אפשר להוסיף ויקיפדיה או ספר אחר בהגדרות.").icon("book");
            r.act(Action.OUR_SETTINGS, "הוספת ספרים", "zim", "book").act(Action.WEB, "חיפוש בדפדפן", q, "search");
            return r;
        }
        Encyclopedia.Article a = Encyclopedia.lookup(env, books, q, null);
        if (a == null) {
            if (!explicit) return null;
            return Reply.fail("לא מצאתי ערך בשם \"" + q + "\".").icon("book").act(Action.WEB, "חיפוש בדפדפן", q, "search");
        }
        b.article = a;
        b.articlePos = 0;
        return paragraph();
    }

    /** חיפוש ערך בספר מסוים (או בכולם), כולל "המשך". null אם לא נמצא. */
    Reply lookupIn(String q, String only) {
        List<Env.Book> books = env.books();
        if (books.isEmpty()) return null;
        Encyclopedia.Article a = Encyclopedia.lookup(env, books, q, only);
        if (a == null) return null;
        b.article = a;
        b.articlePos = 0;
        return paragraph();
    }

    /** הקטע הבא של הערך הפתוח. */
    Reply paragraph() {
        boolean first = b.articlePos == 0;
        int[] pos = {b.articlePos};
        String chunk = Encyclopedia.chunk(b.article, pos);
        b.articlePos = pos[0];
        Reply r = new Reply(b.article.title, "book", chunk);
        r.append = !first;
        r.continuation = !first;
        r.speech = first ? b.article.title + ". " + chunk : chunk;
        if (b.articlePos < b.article.paragraphs.size()) r.act(Action.SAY, "המשך", "המשך", "next");
        r.act(Action.COPY, "העתק", chunk, "copy");
        return r;
    }

    Reply more() {
        if (b.article != null && b.articlePos < b.article.paragraphs.size()) return paragraph();
        if (b.article != null) return new Reply("זה סוף הערך.").icon("book");
        return new Reply("אין ערך פתוח להמשיך. אפשר לשאול למשל \"מי היה הרמב״ם\".").icon("book");
    }

    Reply dictionary(String word) {
        String q = word.trim().replaceAll("^(של |המילה |הביטוי )", "").replaceAll("^[\"']|[\"']$", "").trim();
        if (q.isEmpty()) return null;
        for (String src : new String[]{"wiktionary", "ויקימילון", "מילון", "dictionary"}) {
            if (!Encyclopedia.has(env.books(), src)) continue;
            Reply r = lookupIn(q, src);
            if (r != null) return r;
        }
        return lookup(q, true);
    }

    Reply calc(String expr) {
        Calc.Result c = Calc.eval(expr);
        if (c == null) return null;
        if (c.error != null) return Reply.fail(c.error).icon("calc");
        String v = Calc.format(c.value);
        Reply r = new Reply(null, "calc", c.expr + " =");
        r.hero = v;
        r.speech = "התוצאה: " + v.replace("-", "מינוס ");
        r.act(Action.COPY, "העתק", v, "copy");
        return r;
    }

    Reply units(String t) {
        String[] u = Units.convert(t);
        if (u == null) return null;
        if (Units.KITCHEN.equals(u[0])) {
            return new Reply("כמה גרם יש בכוס או בכף תלוי במצרך ובאופן המילוי, ואין לי ערך מדויק לזה. "
                    + "אפשר להמיר נפחים, למשל \"כמה מיליליטר בכוס\".").icon("calc");
        }
        int eq = u[0].indexOf(" = ");
        Reply r = new Reply("המרה", "calc", eq > 0 ? u[0].substring(0, eq) + " =" : u[0]);
        if (eq > 0) r.hero = u[0].substring(eq + 3);
        r.speech = u[1];
        r.act(Action.COPY, "העתק", u[2], "copy");
        return r;
    }

    Reply gematria(String w) {
        String s = w.trim().replaceAll("^(של |המילה |את )", "").trim();
        if (s.matches("\\d{1,4}")) {
            int n = Integer.parseInt(s);
            if (n <= 0 || n >= 1000) return Reply.fail("אפשר לכתוב באותיות מספרים בין 1 ל-999.");
            Reply r = new Reply("באותיות", "calc", String.valueOf(n));
            r.hero = HebDate.gematria(n);
            return r;
        }
        int v = Tehillim.gematria(s);
        if (v == 0) return Reply.fail("אפשר לחשב גימטריה רק לאותיות עבריות.");
        Reply r = new Reply("גימטריה", "calc", s);
        r.hero = String.valueOf(v);
        r.speech = s + " בגימטריה " + v;
        r.act(Action.COPY, "העתק", String.valueOf(v), "copy");
        return r;
    }
}
