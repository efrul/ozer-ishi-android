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

    /** המשתמש כבר ביקש להפוך את האפליקציה לספק הזיהוי של המערכת (לכן מחזירים את ההגדרה אם נמחקה). */
    static boolean wantDefault(Context c) {
        return p(c).getBoolean("want_default", false);
    }

    static void setWantDefault(Context c, boolean on) {
        p(c).edit().putBoolean("want_default", on).apply();
    }
}
