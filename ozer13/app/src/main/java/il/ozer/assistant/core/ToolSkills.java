package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * כרטיסי כלים ({@link Tools}) בתוך המוח: הפעלה לפי הדוגמאות, "הכלים שלי", מחיקה, וייבוא קובץ עם אישור.
 * כלים מקובץ (המשתמש ייבא ואישר) נבדקים כמו "הפקודות שלי" - לפני הכללים המובנים; כלים של אפליקציות - רק אחריהם,
 * כדי שאפליקציה מותקנת לא "תגנוב" בקשה מוכרת.
 */
final class ToolSkills {
    private final Brain b;
    private final Env env;
    private String cacheKey;
    private List<Tools.Tool> cache = new ArrayList<>();
    private List<String> cacheErrors = new ArrayList<>();

    ToolSkills(Brain b) {
        this.b = b;
        this.env = b.env;
    }

    /** כל הכלים: קבצים שיובאו ואז אפליקציות. מפוענח מחדש רק כשהמקורות השתנו. */
    List<Tools.Tool> all() {
        List<String[]> files = Tools.files(env);
        List<String[]> apps;
        try {
            apps = env.appTools();
        } catch (RuntimeException e) {
            env.log("appTools: " + e);
            apps = new ArrayList<>();
        }
        StringBuilder key = new StringBuilder();
        for (String[] f : files) key.append(f[0]).append('\u0001').append(f[1]).append('\u0002');
        for (String[] a : apps) key.append(a[0]).append('\u0001').append(a[2]).append('\u0002');
        String k = key.toString();
        if (k.equals(cacheKey)) return cache;
        List<Tools.Tool> out = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (String[] f : files) {
            List<String> e = new ArrayList<>();
            out.addAll(Tools.parse("file:" + f[0], false, f[1], e));
            for (String x : e) errors.add(f[0] + ": " + x);
        }
        for (String[] a : apps) {
            List<String> e = new ArrayList<>();
            out.addAll(Tools.parse(a[0], true, a[2], e));
            for (String x : e) errors.add(a[1] + ": " + x);
        }
        for (String e : errors) env.log("כלים: " + e);
        cacheKey = k;
        cache = out;
        cacheErrors = errors;
        return out;
    }

    Set<String> words() {
        return Tools.words(all());
    }

    /** ציון לפרט לפי הסוג (ראו {@link Tools.Scorer}). */
    private int score(String type, String value) {
        switch (type) {
            case Tools.NUMBER:
                return number(value) != null ? 1 : -1;
            case Tools.MINUTES:
                return minutes(value) > 0 ? 1 : -1;
            case Tools.CONTACT: {
                if (!env.granted(Env.CONTACTS)) return 0;
                List<People.Person> p = People.find(env.contacts(), b.comm.nick(value), 1);
                return p.isEmpty() ? 0 : 1 + p.get(0).score;
            }
            default:
                return 0;
        }
    }

    static String number(String v) {
        if (v.matches("-?\\d+([.]\\d+)?")) return v;
        String[] w = v.split(" ");
        HebNum.Num n = HebNum.parse(w, 0);
        return n != null && n.words == w.length ? String.valueOf(n.value) : null;
    }

    static int minutes(String v) {
        String[] w = v.split(" ");
        int[] used = {0};
        int m = HebNum.duration(w, 0, used);
        return used[0] == w.length ? m : 0;
    }

    // ---------- הפעלה ----------

    /** apps = הכלים של אפליקציות (אחרי הכללים המובנים); אחרת - הכלים מקבצים (לפניהם). */
    Reply handle(String raw, String t, boolean apps) {
        List<Tools.Tool> tools = new ArrayList<>();
        for (Tools.Tool x : all()) if (x.app == apps) tools.add(x);
        if (tools.isEmpty()) return null;
        Tools.Match m = Tools.match(tools, t, this::score);
        if (m == null) return null;
        Tools.Tool tool = m.tool;
        Map<String, String> v = new LinkedHashMap<>();
        for (String p : tool.params.keySet()) {
            String said = m.values.get(p);
            if (said == null || said.isEmpty()) {
                if (tool.required.contains(p)) {
                    return Reply.fail("חסר " + p + ". למשל: \"" + tool.example() + "\"").icon("commands");
                }
                v.put(p, "");
                continue;
            }
            String type = tool.params.get(p);
            if (Tools.NUMBER.equals(type)) {
                v.put(p, number(said));
            } else if (Tools.MINUTES.equals(type)) {
                v.put(p, String.valueOf(minutes(said)));
            } else if (Tools.CONTACT.equals(type)) {
                Reply[] err = new Reply[1];
                List<People.Person> ps = b.comm.people(said, raw, err);
                if (ps.isEmpty()) return err[0];
                People.Person person = ps.get(0);
                v.put(p, person.name);
                v.put(p + ".name", person.name);
                v.put(p + ".number", person.numbers.isEmpty() ? "" : person.numbers.get(0));
            } else {
                v.put(p, said);
            }
        }
        if (!tool.confirm) return run(tool, v);
        // ההפעלה עצמה (שליחה למאקרו, בקשה) רק אחרי האישור
        b.pendingTool = () -> run(tool, v);
        StringBuilder q = new StringBuilder("להפעיל את \"" + tool.name + "\"");
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, String> e : m.values.entrySet()) if (!e.getValue().isEmpty()) parts.add(e.getKey() + ": " + v.get(e.getKey()));
        if (!parts.isEmpty()) q.append(" (").append(Txt.join(parts, ", ")).append(")");
        return Brain.confirmCard(q.append("?").toString(), "כן, להפעיל");
    }

    private Reply run(Tools.Tool tool, Map<String, String> v) {
        String said = Tools.fill(tool.reply, v, false);
        String title = tool.name;
        if (tool.run == null) {
            Reply r = new Reply(title, "commands", said);
            r.speech = said;
            return r;
        }
        String target = Tools.fill(tool.target, v, !tool.run.equals("macro") && !tool.run.equals("say"));
        switch (tool.run) {
            case "macro": {
                Reply r = b.cmds.macro(target, Tools.fill(tool.text, v, false), title, tool.waitReply);
                if (r != null && said != null && !r.error && !tool.waitReply) {
                    r.text = said;
                    r.speech = said;
                }
                return r;
            }
            case "say": {
                if (b.commandDepth >= 3) return Reply.fail("הכלי \"" + tool.name + "\" מפעיל בקשות בלולאה.");
                b.commandDepth++;
                try {
                    return b.handleInner(target, Txt.normalize(target));
                } finally {
                    b.commandDepth--;
                }
            }
            default: {
                String kind = tool.run.equals("intent") ? Action.INTENT : tool.run.equals("view") ? Action.VIEW : Action.BROADCAST;
                Reply r = new Reply(title, "commands", said != null ? said : "מפעיל: " + tool.name);
                r.speech = said != null ? said : "";
                r.act(kind, null, target);
                return r;
            }
        }
    }

    // ---------- ניהול בקול ----------

    private static final Pattern LIST = Pattern.compile("^(הכלים שלי|אילו כלים יש( לי)?|איזה כלים יש( לי)?|מה הכלים( שלי)?|רשימת (ה)?כלים|הצג (את )?(ה)?כלים)$");
    private static final Pattern REMOVE = Pattern.compile("^(מחק|תמחק|הסר|תסיר) (את )?(ה)?כלי (.+)$");

    Reply manage(String t) {
        if (LIST.matcher(t).matches()) return list();
        Matcher m = REMOVE.matcher(t);
        if (m.find()) return remove(m.group(4).trim());
        return null;
    }

    private Reply list() {
        List<Tools.Tool> tools = all();
        if (tools.isEmpty()) {
            return new Reply("הכלים שלי", "commands", "עוד אין כלים. כלי הוא קובץ JSON עם דוגמאות לבקשות ומה לעשות בהן - "
                    + "אפשר לפתוח קובץ כזה עם העוזר (\"פתח באמצעות\" או שיתוף), ואפליקציות יכולות להוסיף כלים משלהן. "
                    + "ההסבר המלא ב-README של העוזר.");
        }
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        for (Tools.Tool t : tools) {
            sb.append("• ").append(t.name).append(" - \"").append(t.example()).append("\" (")
                    .append(t.app ? "מאפליקציה" : "מקובץ " + t.source.substring(5)).append(")\n");
            sp.append(sp.length() > 0 ? ", " : "").append(t.name);
        }
        if (!cacheErrors.isEmpty()) sb.append("\nלא נטענו: ").append(Txt.join(cacheErrors, "; "));
        Reply r = new Reply("הכלים שלי (" + tools.size() + ")", "commands", sb.toString().trim());
        r.speech = "יש " + tools.size() + " כלים: " + sp;
        for (Tools.Tool t : tools) {
            if (t.sample() == null) continue;
            r.act(Action.SAY, "נסה: " + t.sample(), t.sample());
            break;
        }
        return r;
    }

    private Reply remove(String name) {
        String n = HebText.fold(name);
        for (Tools.Tool t : all()) {
            if (!HebText.fold(t.name).equals(n) && !HebText.fold(t.id).equals(n)) continue;
            if (t.app) {
                return Reply.fail("הכלי \"" + t.name + "\" מגיע מאפליקציה מותקנת. כדי להסיר אותו - להסיר את האפליקציה.").icon("commands");
            }
            int same = 0;
            for (Tools.Tool o : all()) if (o.source.equals(t.source)) same++;
            b.pendingRemoveTool = t.source;
            return Brain.confirmCard(same > 1
                    ? "הכלי \"" + t.name + "\" הגיע מהקובץ " + t.source.substring(5) + " עם עוד " + (same - 1) + " כלים. למחוק את כל הקובץ?"
                    : "למחוק את הכלי \"" + t.name + "\"?", "כן, למחוק");
        }
        return Reply.fail("אין כלי בשם \"" + name + "\". אפשר לומר \"הכלים שלי\".").icon("commands");
    }

    Reply confirmRemove(String source) {
        return Tools.removeFile(env, source) ? new Reply("הכלי נמחק.").icon("commands") : Reply.fail("הכלי כבר לא קיים.");
    }

    // ---------- ייבוא ----------

    /** קובץ כלים שנפתח עם העוזר: בדיקה, ואז שאלה אם להוסיף (שום דבר לא נשמר בלי אישור). */
    Reply offer(String name, String json) {
        if (ToolBook.looksLike(json)) return offerBook(json);
        String file = name == null || name.trim().isEmpty() ? "tools.json" : name.trim().replaceAll("[\\\\/\\t\\n\\r]", "_");
        List<String> errors = new ArrayList<>();
        List<Tools.Tool> tools = Tools.parse("file:" + file, false, json, errors);
        if (tools.isEmpty()) {
            return Reply.fail("הקובץ " + file + " הוא לא קובץ כלים שהעוזר יודע לקרוא, ולכן שום דבר לא השתנה.\n" + Txt.join(errors, "\n")
                    + "\nקובץ כלים הוא קובץ JSON עם שם, ניסוחים ופעולה לכל כלי - יש דוגמה במדריך של העוזר.").icon("commands");
        }
        StringBuilder sb = new StringBuilder();
        for (Tools.Tool t : tools) {
            sb.append("• ").append(t.name).append(" - \"").append(t.example()).append("\"");
            sb.append(" - ").append(describe(t)).append('\n');
        }
        if (!errors.isEmpty()) sb.append("\nלא ייטענו: ").append(Txt.join(errors, "; ")).append('\n');
        b.pendingImportName = file;
        b.pendingImportJson = json;
        String question = "להוסיף " + (tools.size() == 1 ? "את הכלי \"" + tools.get(0).name + "\"" : tools.size() + " כלים") + "?";
        Reply r = Brain.confirmCard(question, "כן, להוסיף");
        r.text = question + "\n" + sb.toString().trim();
        r.speech = question;
        return r;
    }

    /** קובץ הכלים של העוזר עצמו ({@link ToolBook}, לא כרטיסי כלים): בדיקה, מה ישתנה, ושאלה אם להחליף. */
    Reply offerBook(String json) {
        ToolBook book;
        try {
            book = ToolBook.candidate(json);
        } catch (IllegalArgumentException e) {
            return Reply.fail("קובץ הכלים של העוזר לא תקין: " + e.getMessage() + ".\nהכלים שבשימוש לא השתנו.").icon("commands");
        }
        b.pendingBookJson = json;
        String question = "להחליף את כלי העוזר בקובץ הזה?";
        Reply r = Brain.confirmCard(question, "כן, להחליף");
        r.text = question + "\n" + book.summary(ToolBook.current());
        r.speech = question;
        return r;
    }

    Reply confirmBook(String json) {
        ToolBook book;
        try {
            book = ToolBook.candidate(json);
        } catch (IllegalArgumentException e) {
            return Reply.fail("קובץ הכלים לא תקין: " + e.getMessage()).icon("commands");
        }
        ToolBook.install(env, book);
        env.log("קובץ הכלים הוחלף: " + book.name + ", גרסה " + book.version);
        return new Reply("הוחלף", "commands", "כלי העוזר עכשיו: \"" + book.name + "\", גרסה " + book.version
                + ". אפשר לחזור לכלים המובנים בהגדרות > כלי העוזר.");
    }

    /** מה הכלי יעשה, במילים פשוטות (לפני אישור הייבוא). */
    static String describe(Tools.Tool t) {
        if (t.run == null) return "רק עונה";
        switch (t.run) {
            case "macro": return "מפעיל את המאקרו \"" + t.target + "\" במאקרו דרואיד";
            case "say": return "מבצע את הבקשה \"" + t.target + "\"";
            case "view": return "פותח " + t.target.replaceAll("\\?.*$", "");
            case "broadcast": return "שולח הודעה לאפליקציה " + pkg(t.target);
            default: return "פותח את האפליקציה " + pkg(t.target);
        }
    }

    private static String pkg(String uri) {
        Matcher m = Pattern.compile(";(package|component)=([^;/]+)").matcher(uri);
        return m.find() ? m.group(2) : "(לפי סוג הפעולה)";
    }

    Reply confirmImport(String name, String json) {
        if (!Tools.addFile(env, name, json)) {
            return Reply.fail("יש כבר " + Tools.MAX_FILES + " קובצי כלים. אפשר למחוק כלי ישן: \"מחק את הכלי ...\".");
        }
        List<Tools.Tool> added = Tools.parse("file:" + name, false, json, new ArrayList<>());
        Reply r = new Reply("נוסף", "commands", added.size() == 1 ? "הכלי \"" + added.get(0).name + "\" מוכן." : added.size() + " כלים מוכנים.");
        for (Tools.Tool t : added) {
            if (t.sample() == null) continue;
            r.act(Action.SAY, "נסה: " + t.sample(), t.sample());
            break;
        }
        return r;
    }
}
