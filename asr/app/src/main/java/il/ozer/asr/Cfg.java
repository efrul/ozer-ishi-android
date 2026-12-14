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

    /** להשהות מוזיקה ומדיה אחרת בזמן ההקשבה. ברירת מחדל: כן. */
    static boolean pauseMusic(Context c) {
        return p(c).getBoolean("pause_music", true);
    }

    static void setPauseMusic(Context c, boolean on) {
        p(c).edit().putBoolean("pause_music", on).apply();
    }

    /** לזהות דיבור אמיתי עם Silero VAD (עוצר גם כשרעש גורם למודל "לשמוע" מילים). ברירת מחדל: כן. */
    static boolean vad(Context c) {
        return p(c).getBoolean("vad", true);
    }

    static void setVad(Context c, boolean on) {
        p(c).edit().putBoolean("vad", on).apply();
    }

    /** אורך השקט (באלפיות שנייה) שעוצר את ההקשבה. 0 = לפי מה שהאפליקציה הקוראת מבקשת. */
    static int silence(Context c) {
        return p(c).getInt("silence", 0);
    }

    static void setSilence(Context c, int ms) {
        p(c).edit().putInt("silence", ms).apply();
    }

    /** רק מי שמדבר קרוב למיקרופון: מסנן רעשים של המערכת והנמכת דיבור רחוק. ברירת מחדל: לא. */
    static boolean nearOnly(Context c) {
        return p(c).getBoolean("near_only", false);
    }

    static void setNearOnly(Context c, boolean on) {
        p(c).edit().putBoolean("near_only", on).apply();
    }
}
