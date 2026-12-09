package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;

/**
 * אפליקציות ניווט: זיהוי בשם, מה כל אחת יודעת לקבל מבחוץ, ובחירת האפליקציה לבקשה.
 * כל אפליקציה שמקבלת geo: עובדת (יעד בלבד, מהמיקום הנוכחי); למפות Google, ל-Waze ול-Moovit יש קישורים עשירים יותר.
 * הרשימה של המותקנות באה מ-{@link Env#navApps()}; כאן רק הידע על אפליקציות מוכרות.
 */
public final class NavApps {
    private NavApps() {
    }

    public static final String GOOGLE = "com.google.android.apps.maps";
    public static final String WAZE = "com.waze";
    public static final String MOOVIT = "com.tranzmate";
    /** מפתח ההעדפה: חבילת אפליקציית הניווט הקבועה, או ריק = לפי הבקשה. */
    public static final String PREF = "nav_app";

    /** {חבילה (או תחילית חבילה), שם לתצוגה, שם להקראה, שמות בדיבור}. */
    static final String[][] KNOWN = {
            {WAZE, "Waze", "וייז", "וייז|ווייז|וויז|ווז|waze"},
            {GOOGLE, "מפות Google", "מפות גוגל", "גוגל מפות|מפות גוגל|מפות|המפות|גוגל|גוגל מאפס|google maps|google|maps"},
            {MOOVIT, "Moovit", "מוביט", "מוביט|מובית|moovit"},
            {"net.osmand", "OsmAnd", "אוסמנד", "אוסמנד|אוסמאנד|אוסם אנד|osmand"},
            {"app.organicmaps", "Organic Maps", "אורגניק מאפס", "אורגניק מאפס|אורגניק מפס|אורגניק|organic maps|organic"},
            {"com.here.app.maps", "HERE WeGo", "הייר", "הייר|היר|הייר וויגו|here wego|here"},
            {"com.generalmagic.magicearth", "Magic Earth", "מג'יק ארת'", "מג'יק ארת'|מג'יק ארת|מגיק ארת|מג'יק ארט|magic earth"},
            {"com.sygic.aura", "Sygic", "סייג'יק", "סייג'יק|סייגיק|סיג'יק|sygic"},
            {"com.huawei.maps.app", "Petal Maps", "פטאל מפות", "פטאל מפות|פטאל|petal maps|petal"},
    };

    static String[] known(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        for (String[] k : KNOWN) if (pkg.equals(k[0]) || pkg.startsWith(k[0] + ".")) return k;
        return null;
    }

    /** האפליקציה המותקנת לחבילה (גם net.osmand -> net.osmand.plus), או null. */
    public static Env.App installed(String pkg, List<Env.App> apps) {
        if (pkg == null || pkg.isEmpty()) return null;
        for (Env.App a : apps) if (a.pkg.equals(pkg)) return a;
        for (Env.App a : apps) if (a.pkg.startsWith(pkg + ".")) return a;
        return null;
    }

    /** החבילה ששם האפליקציה בדיבור מתאים לה: מהמוכרות (גם אם לא מותקנת), או מהמותקנות לפי התווית. null - לא שם של אפליקציית ניווט. */
    static String match(String spoken, List<Env.App> installed) {
        String q = DeviceSkills.appNorm(spoken);
        if (q.isEmpty()) return null;
        for (String[] k : KNOWN) {
            for (String al : k[3].split("\\|")) if (DeviceSkills.appNorm(al).equals(q)) return k[0];
        }
        for (Env.App a : installed) if (DeviceSkills.appScore(a.label, q) >= 80) return a.pkg;
        return null;
    }

    public static String label(String pkg, List<Env.App> installed) {
        Env.App a = installed(pkg, installed);
        if (a != null) return a.label;
        String[] k = known(pkg);
        return k != null ? k[1] : pkg;
    }

    static String spoken(String pkg, List<Env.App> installed) {
        String[] k = known(pkg);
        return k != null ? k[2] : label(pkg, installed);
    }

    /**
     * האם האפליקציה יכולה לבצע את הבקשה כמו שנאמרה. mode: "" (לא נאמר), d ברכב, w ברגל, b אופניים, transit תחבורה ציבורית.
     * coords - יש קואורדינטות ליעד (ולמוצא, אם נאמר).
     */
    static boolean able(String pkg, String mode, boolean hasFrom, boolean coords) {
        if (GOOGLE.equals(pkg)) return true;
        if (WAZE.equals(pkg)) return !hasFrom && (mode.isEmpty() || "d".equals(mode));
        if (MOOVIT.equals(pkg)) return coords && (mode.isEmpty() || "transit".equals(mode) || "w".equals(mode));
        return !hasFrom; // אחרות: יעד בלבד, מהמיקום הנוכחי (את אופן הנסיעה בוחרים בתוך האפליקציה)
    }

    /** האפליקציה לבקשה: שם שנאמר, אחרת הקבועה (אם היא יכולה), אחרת לפי סוג הבקשה. null - אין אפליקציות ידועות. */
    static Env.App choose(List<Env.App> apps, String named, String def, String mode, boolean hasFrom, boolean coords) {
        Env.App n = installed(named, apps);
        if (n != null) return n;
        Env.App d = installed(def, apps);
        if (d != null && able(d.pkg, mode, hasFrom, coords)) return d;
        Env.App g = installed(GOOGLE, apps), w = installed(WAZE, apps), m = installed(MOOVIT, apps);
        if ("transit".equals(mode)) {
            if (m != null && coords) return m;
            if (g != null) return g;
            if (m != null) return m;
        } else if (hasFrom || "w".equals(mode) || "b".equals(mode)) {
            if (g != null) return g;
            if (m != null && coords && "w".equals(mode)) return m;
        } else {
            if (w != null) return w;
            if (g != null) return g;
        }
        if (d != null) return d;
        for (Env.App a : apps) if (!WAZE.equals(a.pkg) && !MOOVIT.equals(a.pkg)) return a;
        return apps.isEmpty() ? null : apps.get(0);
    }

    /** מה מהבקשה האפליקציה לא תקבל - כדי לומר את זה בתשובה. */
    static List<String> limits(String pkg, String label, String mode, boolean hasFrom, boolean coords) {
        List<String> out = new ArrayList<>();
        boolean car = mode.isEmpty() || "d".equals(mode);
        if (WAZE.equals(pkg)) {
            if (!car) out.add("Waze מנווט רק ברכב.");
            if (hasFrom) out.add("Waze מנווט רק מהמיקום הנוכחי.");
        } else if (MOOVIT.equals(pkg)) {
            if (!coords) out.add("את היעד המדויק בוחרים בתוך Moovit.");
        } else if (!GOOGLE.equals(pkg)) {
            if (hasFrom) out.add(label + " מקבלת רק יעד - הניווט יתחיל מהמיקום הנוכחי.");
            if (!car) out.add("את אופן הנסיעה בוחרים בתוך " + label + ".");
        }
        return out;
    }

    /** אפליקציה להצגת מקום או חיפוש במפה: הקבועה (אם היא מפה), מפות Google, או הראשונה. "" - אין. */
    static String mapApp(List<Env.App> apps, String def) {
        Env.App d = installed(def, apps);
        if (d != null && !WAZE.equals(d.pkg) && !MOOVIT.equals(d.pkg)) return d.pkg;
        Env.App g = installed(GOOGLE, apps);
        if (g != null) return g.pkg;
        if (d != null) return d.pkg;
        for (Env.App a : apps) if (!MOOVIT.equals(a.pkg)) return a.pkg;
        return "";
    }
}
