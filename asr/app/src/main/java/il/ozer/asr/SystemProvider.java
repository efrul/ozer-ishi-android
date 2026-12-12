package il.ozer.asr;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * הגדרת האפליקציה כספק הזיהוי של המערכת בלי פקודות ידניות.
 * בטלפון עם רוט: {@link #grantWithRoot} מבקש su ומעניק לאפליקציה את כל ההרשאות (כולל WRITE_SECURE_SETTINGS).
 * אחרי שיש WRITE_SECURE_SETTINGS האפליקציה כותבת את ההגדרה בעצמה, והיא גם מחזירה אותה אם המערכת איפסה אותה
 * ({@link #ensure} רץ בעליית המכשיר ואחרי עדכון האפליקציה).
 */
final class SystemProvider {
    private static final String TAG = "AsrProvider";
    private static final String KEY = "voice_recognition_service";

    private SystemProvider() {
    }

    private static ComponentName me(Context c) {
        return new ComponentName(c, OzerRecognitionService.class);
    }

    /** האם האפליקציה הזו היא ספק הזיהוי של המערכת. */
    static boolean isDefault(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), KEY);
        if (s == null) return false;
        ComponentName cn = ComponentName.unflattenFromString(s);
        return cn != null && cn.equals(me(c));
    }

    /** האם יש לאפליקציה הרשאה לכתוב הגדרות מערכת (ניתנת מ-ADB או מרוט). */
    static boolean canWrite(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
    }

    /** כותב את ההגדרה. false אם אין הרשאה או שהמערכת לא קיבלה. */
    static boolean set(Context c) {
        if (!canWrite(c)) return false;
        try {
            Settings.Secure.putString(c.getContentResolver(), KEY, me(c).flattenToString());
        } catch (Throwable t) {
            Log.w(TAG, "set", t);
            return false;
        }
        return isDefault(c);
    }

    /** מחזיר את ההגדרה אם הוסרה (למשל אחרי עדכון) - רק כשיש הרשאה, ורק כשהמשתמש כבר הגדיר אותה פעם. */
    static void ensure(Context c) {
        if (Cfg.wantDefault(c) && canWrite(c) && !isDefault(c)) set(c);
    }

    /**
     * מבקש רוט (su) ומעניק הרשאות, פוטר מחיסכון בסוללה וכותב את ההגדרה. חוסם - לא לקרוא מהתהליכון הראשי
     * (חלון האישור של מנהל הרוט ממתין למשתמש).
     * מחזיר null בהצלחה, אחרת הסבר קצר בעברית.
     */
    static String grantWithRoot(Context c) {
        String pkg = c.getPackageName();
        String script = ""
                + "pm grant " + pkg + " android.permission.RECORD_AUDIO\n"
                + "pm grant " + pkg + " android.permission.POST_NOTIFICATIONS\n"
                + "pm grant " + pkg + " android.permission.WRITE_SECURE_SETTINGS\n"
                + "dumpsys deviceidle whitelist +" + pkg + "\n"
                + "cmd appops set " + pkg + " RUN_IN_BACKGROUND allow\n"
                + "cmd appops set " + pkg + " RUN_ANY_IN_BACKGROUND allow\n"
                + "settings put secure " + KEY + " " + me(c).flattenToString() + "\n"
                + "exit\n";
        StringBuilder out = new StringBuilder();
        try {
            Process p = new ProcessBuilder("su").redirectErrorStream(true).start();
            try (OutputStream os = p.getOutputStream()) {
                os.write(script.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) out.append(line).append('\n');
            }
            p.waitFor();
        } catch (IOException e) {
            Log.w(TAG, "su", e);
            return c.getString(R.string.root_none);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return c.getString(R.string.root_fail);
        }
        Log.i(TAG, "su output: " + out);
        Cfg.setWantDefault(c, true);
        if (isDefault(c)) return null;
        // ייתכן שהמערכת רק מעדכנת; אם יש הרשאה אפשר לנסות מבפנים
        if (set(c)) return null;
        return c.getString(R.string.root_fail);
    }
}
