package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;

/**
 * אפליקציות ניווט: זיהוי בשם, מה העוזר יודע להעביר לכל אחת, ובחירת האפליקציה לבקשה.
 * לכל אפליקציה שמקבלת geo: העוזר מעביר רק יעד (הניווט מתחיל מהמיקום הנוכחי). למפות Google, Waze, Moovit,
 * OsmAnd ו-Organic Maps יש קישורים משלהן (ui/Actions.navIntent) - עם מוצא ואופן נסיעה, לפי מה שכל אחת מקבלת.
 * הרשימה של המותקנות באה מ-{@link Env#navApps()}; כאן רק הידע על אפליקציות מוכרות.
 * ההודעות על מגבלות מנוסחות כמה שהעוזר מעביר, לא כמה שהאפליקציה יודעת לעשות בתוכה.
 */
public final class NavApps {
    private NavApps() {
    }

    public static final String GOOGLE = "com.google.android.apps.maps";
    public static final String WAZE = "com.waze";
    public static final String MOOVIT = "com.tranzmate";
    /**
     * מובידוס: תחבורה ציבורית בלי אינטרנט. moovidos://route?from=&to= - מוצא ויעד כ-"lat,lon" או טקסט, בלי from מהמיקום
     * הנוכחי (INTENT_API.md שלה, §2). geo: פותח בה תחנות קרובות ולא מסלול - לכן קישור משלה. את השאלות עצמן עונה TransitSkills.
     */
    public static final String MOOVIDOS = "ari.moovidos.com";
    /** תחילית: net.osmand (חינמית) ו-net.osmand.plus. osmand.api://navigate - מוצא ויעד בקואורדינטות, או חיפוש של היעד. */
    public static final String OSMAND = "net.osmand";
    /** om://route - מוצא ויעד, שניהם בקואורדינטות. */
    public static final String ORGANIC = "app.organicmaps";
    /** מפתח ההעדפה: חבילת אפליקציית הניווט הקבועה, או ריק = לפי הבקשה. */
    public static final String PREF = "nav_app";

    /** {חבילה (או תחילית חבילה), שם לתצוגה, שם להקראה, שמות בדיבור}. */
    static final String[][] KNOWN = {
            {WAZE, "Waze", "וייז", "וייז|ווייז|וויז|ווז|waze"},
            {GOOGLE, "מפות Google", "מפות גוגל", "גוגל מפות|מפות גוגל|מפות|המפות|גוגל|גוגל מאפס|google maps|google|maps"},
            {MOOVIT, "Moovit", "מוביט", "מוביט|מובית|moovit"},
            {MOOVIDOS, "מובידוס", "מובידוס", "מובידוס|מובי דוס|moovidos"},
            {OSMAND, "OsmAnd", "אוסמנד", "אוסמנד|אוסמאנד|אוסם אנד|osmand"},
            {ORGANIC, "Organic Maps", "אורגניק מאפס", "אורגניק מאפס|אורגניק מפס|אורגניק|organic maps|organic"},
            {"com.here.app.maps", "HERE WeGo", "הייר", "הייר|היר|הייר וויגו|here wego|here"},
            {"com.generalmagic.magicearth", "Magic Earth", "מג'יק ארת'", "מג'יק ארת'|מג'יק ארת|מגיק ארת|מג'יק ארט|magic earth"},
            {"com.sygic.aura", "Sygic", "סייג'יק", "סייג'יק|סייגיק|סיג'יק|sygic"},
            {"com.huawei.maps.app", "Petal Maps", "פטאל מפות", "פטאל מפות|פטאל|petal maps|petal"},
    };

    public static boolean isOsmAnd(String pkg) {
        return is(pkg, OSMAND);
    }

    public static boolean isOrganic(String pkg) {
        return is(pkg, ORGANIC);
    }

    private static boolean is(String pkg, String base) {
        return pkg != null && (pkg.equals(base) || pkg.startsWith(base + "."));
    }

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
     * האם העוזר יכול להעביר לאפליקציה את הבקשה כמו שנאמרה. mode: "" (לא נאמר), d ברכב, w ברגל, b אופניים, transit תחבורה ציבורית.
     * toLL / fromLL - יש קואורדינטות ליעד / למוצא (עיר מוכרת).
     */
    static boolean able(String pkg, String mode, boolean hasFrom, boolean toLL, boolean fromLL) {
        boolean transit = "transit".equals(mode);
        if (GOOGLE.equals(pkg)) return true;
        if (WAZE.equals(pkg)) return !hasFrom && (mode.isEmpty() || "d".equals(mode));
        if (MOOVIT.equals(pkg)) return toLL && (!hasFrom || fromLL) && (mode.isEmpty() || transit || "w".equals(mode));
        if (MOOVIDOS.equals(pkg)) return mode.isEmpty() || transit || "w".equals(mode);
        // תחבורה ציבורית - עדיף Moovit או Google; בשם מפורש עדיין עובר
        if (isOsmAnd(pkg)) return !transit && (!hasFrom || fromLL);
        if (isOrganic(pkg)) return !transit && (!hasFrom || fromLL && toLL);
        return !hasFrom; // geo: - רק יעד; את אופן הנסיעה בוחרים בתוך האפליקציה
    }

    /** האפליקציה לבקשה: שם שנאמר, אחרת הקבועה (אם היא יכולה), אחרת לפי סוג הבקשה. null - אין אפליקציות ידועות. */
    static Env.App choose(List<Env.App> apps, String named, String def, String mode, boolean hasFrom, boolean toLL, boolean fromLL) {
        Env.App n = installed(named, apps);
        if (n != null) return n;
        Env.App d = installed(def, apps);
        if (d != null && able(d.pkg, mode, hasFrom, toLL, fromLL)) return d;
        String[] order = "transit".equals(mode) ? new String[]{MOOVIDOS, MOOVIT, GOOGLE}
                : hasFrom || "w".equals(mode) || "b".equals(mode) ? new String[]{GOOGLE, MOOVIT}
                : new String[]{WAZE, GOOGLE};
        for (String p : order) {
            Env.App a = installed(p, apps);
            if (a != null && able(a.pkg, mode, hasFrom, toLL, fromLL)) return a;
        }
        for (Env.App a : apps) if (able(a.pkg, mode, hasFrom, toLL, fromLL)) return a;
        // אף אחת לא מקבלת את הכול: הקבועה, מפות Google, הראשונה
        if (d != null) return d;
        Env.App g = installed(GOOGLE, apps);
        if (g != null) return g;
        return apps.isEmpty() ? null : apps.get(0);
    }

    /** מה מהבקשה העוזר לא יעביר לאפליקציה - כדי לומר את זה בתשובה. */
    static List<String> limits(String pkg, String label, String mode, boolean hasFrom, boolean toLL, boolean fromLL) {
        List<String> out = new ArrayList<>();
        boolean car = mode.isEmpty() || "d".equals(mode);
        if (WAZE.equals(pkg)) {
            if (!car) out.add("Waze מנווט רק ברכב.");
            if (hasFrom) out.add("ל-Waze אי אפשר להעביר נקודת מוצא - הניווט יתחיל מהמיקום הנוכחי.");
        } else if (MOOVIT.equals(pkg)) {
            if (!toLL) out.add("את היעד המדויק בוחרים בתוך Moovit.");
            else if (hasFrom && !fromLL) out.add("את נקודת המוצא בוחרים בתוך Moovit.");
        } else if (MOOVIDOS.equals(pkg)) {
            if ("d".equals(mode) || "b".equals(mode)) out.add("למובידוס אני מעביר רק מסלול בתחבורה ציבורית.");
        } else if (isOsmAnd(pkg)) {
            if (hasFrom && !fromLL) out.add("ל-" + label + " אני מעביר נקודת מוצא רק כשהיא עיר מוכרת - הפעם הניווט יתחיל מהמיקום הנוכחי.");
            if ("transit".equals(mode)) out.add("אם המסלול לא נבנה - צריך להפעיל ב-" + label + " את הפרופיל \"תחבורה ציבורית\".");
        } else if (isOrganic(pkg)) {
            if (!toLL) out.add("ל-" + label + " אני מעביר מסלול רק לעיר מוכרת - הפעם נפתח חיפוש של היעד.");
            else if (hasFrom && !fromLL) out.add("ל-" + label + " אני מעביר נקודת מוצא רק כשהיא עיר מוכרת - הפעם הניווט יתחיל מהמיקום הנוכחי.");
        } else if (!GOOGLE.equals(pkg)) {
            if (hasFrom) out.add("ל-" + label + " אני מעביר רק את היעד - הניווט יתחיל מהמיקום הנוכחי.");
            if (!car) out.add("את אופן הנסיעה בוחרים בתוך " + label + ".");
        }
        return out;
    }

    /** אפליקציה להצגת מקום או חיפוש במפה: הקבועה (אם היא מפה), מפות Google, או הראשונה. "" - אין. */
    static String mapApp(List<Env.App> apps, String def) {
        Env.App d = installed(def, apps);
        if (d != null && !WAZE.equals(d.pkg) && !MOOVIT.equals(d.pkg) && !MOOVIDOS.equals(d.pkg)) return d.pkg;
        Env.App g = installed(GOOGLE, apps);
        if (g != null) return g.pkg;
        if (d != null) return d.pkg;
        for (Env.App a : apps) if (!MOOVIT.equals(a.pkg) && !MOOVIDOS.equals(a.pkg)) return a.pkg;
        return "";
    }
}
