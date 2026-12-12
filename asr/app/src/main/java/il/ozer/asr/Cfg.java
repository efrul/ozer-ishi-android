package il.ozer.asr;

import android.content.Context;
import android.content.SharedPreferences;

/** הגדרות האפליקציה. */
final class Cfg {
    private Cfg() {
    }

    private static SharedPreferences p(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    /** להחזיק את המודל טעון תמיד (שירות קדמי). ברירת מחדל: כן. */
    static boolean keep(Context c) {
        return p(c).getBoolean("keep", true);
    }

    static void setKeep(Context c, boolean on) {
        p(c).edit().putBoolean("keep", on).apply();
    }
}
