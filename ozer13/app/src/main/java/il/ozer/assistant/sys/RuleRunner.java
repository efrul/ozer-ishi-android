package il.ozer.assistant.sys;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import il.ozer.assistant.core.Rules;

/**
 * הצד של אנדרואיד בכללי האוטומציה (core/Rules): מקבל אירועים (טעינה, שיחה, התראה), מפעיל כללים מיד או בשעון,
 * ומעביר את ההפעלה ל-{@link Core#automation}. חיבור/ניתוק מטען לא מגיע לאפליקציה סגורה (אנדרואיד 8 ומעלה) -
 * לכן נרשמים בזמן ריצה, כל עוד התהליך חי: האפליקציה פתוחה, גישה להתראות, או "מוכן ברקע".
 */
public final class RuleRunner {
    private RuleRunner() {
    }

    private static boolean listening;
    /** מניעת כפל: אותו כלל עם אותו אירוע (התראה שמתעדכנת, שני שידורים של אותה שיחה). */
    private static final Map<Integer, String> lastData = new HashMap<>();
    private static final Map<Integer, Long> lastTime = new HashMap<>();
    private static final long SAME_MS = 5 * 60 * 1000L, ANY_MS = 3000L;

    /** רישום חד-פעמי לחיבור/ניתוק המטען (בתהליך הזה). */
    public static synchronized void listen(Context c) {
        if (listening) return;
        Context app = c.getApplicationContext();
        // גם בלי כללים: הרישום זול, וכלל שיישמר אחר כך יפעל בלי לחכות לפתיחה הבאה
        listening = true;
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent i) {
                event(ctx, Intent.ACTION_POWER_CONNECTED.equals(i.getAction()) ? Rules.CHARGE_ON : Rules.CHARGE_OFF, "");
            }
        };
        try {
            ContextCompat.registerReceiver(app, r, f, ContextCompat.RECEIVER_NOT_EXPORTED);
        } catch (Throwable e) {
            listening = false;
            Logs.w(app, "כללים: רישום לטעינה נכשל: " + e);
        }
    }

    /** אירוע בטלפון. אפשר לקרוא מכל תהליכון; ההפעלה עצמה ב-Core. */
    public static void event(Context c, String kind, String data) {
        Context app = c.getApplicationContext();
        AndroidEnv env = new AndroidEnv(app);
        List<Rules.Rule> now;
        try {
            now = Rules.event(env, kind, data);
        } catch (Throwable e) {
            Logs.w(app, "כללים: " + e);
            return;
        }
        for (Rules.Rule r : now) fire(app, r, data);
    }

    /** השעון של כלל עם המתנה צלצל (AlarmReceiver). */
    public static void due(Context c, int alarmId) {
        Context app = c.getApplicationContext();
        Rules.Rule r = Rules.due(new AndroidEnv(app), alarmId);
        if (r != null) fire(app, r, "");
    }

    private static void fire(Context app, Rules.Rule r, String data) {
        long now = System.currentTimeMillis();
        synchronized (RuleRunner.class) {
            Long t = lastTime.get(r.id);
            String d = data == null ? "" : data;
            if (t != null && (now - t < ANY_MS || d.equals(lastData.get(r.id)) && now - t < SAME_MS && !d.isEmpty())) return;
            lastTime.put(r.id, now);
            lastData.put(r.id, d);
        }
        Logs.w(app, "כלל " + r.id + " פעל: " + r.action);
        String remind = Rules.reminderText(r);
        if (remind != null) {
            // "תזכיר לי לנתק" - תזכורת עכשיו, כמו תזכורת שהגיע זמנה (צלצול, נודניק, "בוצע")
            Notify.reminder(app, Rules.ALARM_BASE + r.id, remind);
            return;
        }
        // Core נוצר ומשתמש ב-Handler של התהליכון הראשי
        new Handler(Looper.getMainLooper()).post(() -> Core.get(app).automation(r, data));
    }
}
