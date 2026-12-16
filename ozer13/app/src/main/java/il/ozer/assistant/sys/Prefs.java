package il.ozer.assistant.sys;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * כל ההגדרות בקובץ אחד (פרטי). המפתחות של הבינה (commands, nicknames, city, candles, auto_call, emergency, night,
 * night_from, night_to, home_address, rate, speak) והמפתחות של הממשק - כאן.
 */
public final class Prefs {
    private Prefs() {
    }

    // הממשק והמערכת
    public static final String THEME = "theme";            // 0 מערכת, 1 בהיר, 2 כהה
    public static final String DYNAMIC = "dynamic";        // צבעים מהטפט
    public static final String ENGINE = "engine";          // 0 מובנה, 1 של המערכת
    public static final String FOLLOW = "follow";          // הקשבה להמשך כשהעוזר שואל
    public static final String BEEP = "beep";
    public static final String READY = "ready";            // שירות קבוע ברקע
    public static final String KEYS = "keys";              // לחיצה ארוכה על מקש עוצמה
    public static final String KEY = "key";                // איזה מקש: up (ברירת מחדל) / down
    public static final String PAUSE = "pause";            // שקט בסוף דיבור: 0 קצר, 1 רגיל, 2 ארוך
    public static final String AWAKE = "awake";            // המסך לא כבה כשהעוזר פתוח
    public static final String GUARD = "guard";            // איפה הטלפון
    public static final String GUARD_CODE = "guard_code";
    public static final String GUARD_CALLS = "guard_calls";
    public static final String UPDATE_AUTO = "update_auto";
    public static final String UPDATE_LAST = "update_last";
    public static final String UPDATE_SKIP = "update_skip";
    public static final String BOOKS = "books";            // כתובות SAF של קובצי ZIM, שורה לכל קובץ
    public static final String LAST_PHOTO = "last_photo";
    public static final String NIGHT_SET = "night_set";    // מצב לילה הפעיל את "נא לא להפריע" בעצמו
    public static final String ONBOARDED = "onboarded";
    // הבינה
    public static final String SPEAK = "speak";            // always / voice / never
    public static final String RATE = "rate";
    public static final String LLM = "llm";              // מודל Gemma נבחר (פעיל כשהקובץ שלו יובא)
    public static final String TINY = "tiny";            // מודל דיקטה נבחר (פעיל כשהקובץ שלו יובא)
    public static final String ORDER = "model_first";    // 0 קודם כללים ואז מודל, 1 ישר מודל (Brain.MODEL_FIRST)

    public static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("ozer", Context.MODE_PRIVATE);
    }

    public static String get(Context c, String key, String def) {
        return sp(c).getString(key, def);
    }

    public static void put(Context c, String key, String value) {
        if (value == null) sp(c).edit().remove(key).apply();
        else sp(c).edit().putString(key, value).apply();
    }

    public static boolean on(Context c, String key, boolean def) {
        String v = sp(c).getString(key, null);
        return v == null ? def : "1".equals(v);
    }

    public static void set(Context c, String key, boolean on) {
        put(c, key, on ? "1" : "0");
    }

    public static int num(Context c, String key, int def) {
        try {
            return Integer.parseInt(sp(c).getString(key, String.valueOf(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static long lng(Context c, String key, long def) {
        try {
            return Long.parseLong(sp(c).getString(key, String.valueOf(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
