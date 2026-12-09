package il.ozer.assistant.sys;

import android.content.Context;
import android.media.AudioManager;

import il.ozer.assistant.core.HebText;

/**
 * "איפה הטלפון": הודעה עם מילת הקוד, או 3 שיחות מאותו מספר תוך 5 דקות -> צלצול חזק (ערוץ השעון),
 * גם כשהטלפון במצב שקט. עוצמת השעון חוזרת למה שהייתה כשעוצרים.
 */
public final class Guard {
    private Guard() {
    }

    static final long WINDOW = 5 * 60 * 1000L;

    static boolean codeMatches(String code, String body) {
        if (code == null || body == null) return false;
        String k = HebText.fold(code).replaceAll("[^\\p{L}\\p{N}]", "");
        if (k.length() < 3) return false;
        return HebText.fold(body).replaceAll("[^\\p{L}\\p{N}]", "").contains(k);
    }

    /** שיחה נכנסת מהמספר: true אם זו השלישית תוך 5 דקות. */
    static synchronized boolean call(Context c, String number, long now) {
        String digits = number == null ? "" : number.replaceAll("[^0-9]", "");
        if (digits.length() < 5) return false;
        String key = digits.substring(Math.max(0, digits.length() - 9));
        String[] old = Prefs.get(c, "guard_log", "").split(";");
        StringBuilder sb = new StringBuilder();
        int count = 1;
        long last = 0;
        for (String s : old) {
            int i = s.indexOf('@');
            if (i <= 0) continue;
            long t;
            try {
                t = Long.parseLong(s.substring(i + 1));
            } catch (NumberFormatException e) {
                continue;
            }
            if (now - t > WINDOW) continue;
            if (s.substring(0, i).equals(key)) {
                count++;
                last = Math.max(last, t);
            }
            sb.append(s).append(';');
        }
        // אותה שיחה (השידור מגיע פעמיים, וגם צלצולים חוזרים) - לא נספרת שוב
        if (last > 0 && now - last < 25000) return false;
        sb.append(key).append('@').append(now);
        if (count >= 3) {
            Prefs.put(c, "guard_log", "");
            return true;
        }
        Prefs.put(c, "guard_log", sb.toString());
        return false;
    }

    static void ring(Context c, String why) {
        Logs.w(c, "איפה הטלפון: " + why);
        AudioManager am = c.getSystemService(AudioManager.class);
        if (am != null && Prefs.get(c, "guard_vol", null) == null) {
            int vol = am.getStreamVolume(AudioManager.STREAM_ALARM);
            Prefs.put(c, "guard_vol", String.valueOf(vol));
            try {
                am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0);
            } catch (Throwable ignored) {
            }
        }
        Notify.guard(c, why);
    }

    public static void stop(Context c) {
        Notify.cancel(c, Notify.ID_GUARD);
        String vol = Prefs.get(c, "guard_vol", null);
        Prefs.put(c, "guard_vol", null);
        AudioManager am = c.getSystemService(AudioManager.class);
        if (am != null && vol != null) {
            try {
                am.setStreamVolume(AudioManager.STREAM_ALARM, Integer.parseInt(vol), 0);
            } catch (Throwable ignored) {
            }
        }
    }
}
