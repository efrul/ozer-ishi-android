package il.ozer.assistant.sys;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Build;

import java.util.Calendar;

/**
 * מצב לילה: שקט אוטומטי בין night_from ל-night_to (דקות מחצות). עם גישה ל"נא לא להפריע" - מפעיל אותו;
 * בלי גישה - רטט. בבוקר מחזיר רק את מה שהוא עצמו שינה.
 */
public final class Night {
    private Night() {
    }

    static int from(Context c) {
        return Prefs.num(c, "night_from", 23 * 60);
    }

    static int to(Context c) {
        return Prefs.num(c, "night_to", 7 * 60);
    }

    static boolean inside(int now, int from, int to) {
        if (from == to) return false;
        return from < to ? now >= from && now < to : now >= from || now < to;
    }

    /** אחרי שינוי בהגדרות (או אחרי הפעלה): מתזמן את השעונים, ומחיל את המצב הנוכחי. */
    public static void apply(Context c) {
        cancel(c);
        if (!Prefs.on(c, "night", false)) {
            end(c);
            return;
        }
        Calendar now = Calendar.getInstance();
        int m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        if (inside(m, from(c), to(c))) begin(c);
        else end(c);
        schedule(c);
    }

    static void alarm(Context c, boolean start) {
        if (!Prefs.on(c, "night", false)) return;
        if (start) begin(c);
        else end(c);
        schedule(c);
    }

    private static void begin(Context c) {
        if (Prefs.get(c, Prefs.NIGHT_SET, null) != null) return;
        AndroidEnv env = new AndroidEnv(c);
        if (env.dndAccess()) {
            if (env.dndOn()) return; // כבר שקט - לא נוגעים
            if (env.dnd(true) == null) Prefs.put(c, Prefs.NIGHT_SET, "dnd");
        } else {
            AudioManager am = c.getSystemService(AudioManager.class);
            if (am != null && am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL) {
                try {
                    am.setRingerMode(AudioManager.RINGER_MODE_VIBRATE);
                    Prefs.put(c, Prefs.NIGHT_SET, "vibrate");
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void end(Context c) {
        String set = Prefs.get(c, Prefs.NIGHT_SET, null);
        if (set == null) return;
        Prefs.put(c, Prefs.NIGHT_SET, null);
        if (set.equals("dnd")) {
            new AndroidEnv(c).dnd(false);
        } else {
            AudioManager am = c.getSystemService(AudioManager.class);
            try {
                if (am != null && am.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE) am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
            } catch (Throwable ignored) {
            }
        }
    }

    private static PendingIntent intent(Context c, boolean start) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(start ? AlarmReceiver.NIGHT_START : AlarmReceiver.NIGHT_END);
        return PendingIntent.getBroadcast(c, start ? 901 : 902, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static long next(int minutes) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, minutes / 60);
        c.set(Calendar.MINUTE, minutes % 60);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis() + 1000) c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    private static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        set(am, next(from(c)), intent(c, true));
        set(am, next(to(c)), intent(c, false));
    }

    private static void set(AlarmManager am, long at, PendingIntent pi) {
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static void cancel(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        am.cancel(intent(c, true));
        am.cancel(intent(c, false));
    }
}
