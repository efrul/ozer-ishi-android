package il.ozer.assistant.sys;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import il.ozer.assistant.nlu.Moovidos;

/**
 * שאלה למובידוס דרך הממשק שלה לאפליקציות אחרות (INTENT_API.md של מובידוס, גרסת-ממשק 1): Intent לפעילות השקופה שלה
 * עם השאילתה (extra בשם query), ו-PendingIntent (extra בשם reply) שמובידוס שולחת בחזרה עם התשובה (extra בשם result).
 * רץ בתהליכון "brain" וממתין לתשובה; את השאילתות בונה ומפענח core (TransitSkills ו-nlu/Moovidos).
 *
 * - בפעם הראשונה מובידוס שואלת את המשתמש אם לאשר לעוזר - לכן עד התשובה הראשונה ממתינים יותר.
 * - הפעילות נפתחת במשימה נפרדת שלא נשארת ב"אחרונים": כשהיא נסגרת חוזרים לעוזר ולא למסך הראשי של מובידוס.
 * - ה-PendingIntent מפורש (החבילה שלנו) ו-FLAG_MUTABLE מאנדרואיד 12 (אחרת מובידוס לא יכולה להוסיף את התשובה);
 *   הנמען נרשם לשאלה הזו בלבד, לא מיוצא, ומוסר בסוף.
 * - בלי חלון גלוי של העוזר (למשל בקשה מ-MacroDroid) אנדרואיד עלול לחסום את פתיחת הפעילות - ואז אין תשובה (null).
 */
public final class MoovidosBridge {
    private MoovidosBridge() {
    }

    private static final String REPLY_ACTION = "il.ozer.assistant.MOOVIDOS_REPLY.";
    private static final long WAIT_MS = 8_000;
    /** עד שהתקבלה תשובה ראשונה: הזמן לקרוא את חלון האישור של מובידוס ולאשר. */
    private static final long FIRST_WAIT_MS = 25_000;
    /** הוגדרה תשובה ראשונה ממובידוס (מכל סוג) - ההחלטה על האישור כבר התקבלה שם. */
    private static final String ANSWERED = "moovidos_answered";
    private static final AtomicInteger seq = new AtomicInteger();

    /** מובידוס מותקנת, בגרסה שיש בה את הממשק. */
    static boolean available(Context c) {
        try {
            return new Intent(Moovidos.ACTION_QUERY).setPackage(Moovidos.PKG).resolveActivity(c.getPackageManager()) != null;
        } catch (Throwable e) {
            return false;
        }
    }

    /** התשובה של מובידוס (JSON), או null: לא נפתחה, לא ענתה בזמן, או שהבקשה נקטעה. */
    static String query(Context c, String query) {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new IllegalStateException("Moovidos query on the main thread");
        String action = REPLY_ACTION + seq.incrementAndGet();
        String[] result = {null};
        CountDownLatch done = new CountDownLatch(1);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent i) {
                result[0] = i.getStringExtra(Moovidos.EXTRA_RESULT);
                done.countDown();
            }
        };
        ContextCompat.registerReceiver(c, receiver, new IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_ONE_SHOT
                | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        PendingIntent reply = PendingIntent.getBroadcast(c, 0, new Intent(action).setPackage(c.getPackageName()), flags);
        try {
            c.startActivity(new Intent(Moovidos.ACTION_QUERY)
                    .setPackage(Moovidos.PKG)
                    .putExtra(Moovidos.EXTRA_QUERY, query)
                    .putExtra(Moovidos.EXTRA_REPLY, reply)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                            | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            boolean first = !Prefs.on(c, ANSWERED, false);
            if (!done.await(first ? FIRST_WAIT_MS : WAIT_MS, TimeUnit.MILLISECONDS)) {
                Logs.w(c, "מובידוס לא ענתה: " + query);
                return null;
            }
            if (first && result[0] != null) Prefs.set(c, ANSWERED, true);
            return result[0];
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Throwable e) { // ActivityNotFoundException, SecurityException
            Logs.w(c, "מובידוס: " + e);
            return null;
        } finally {
            reply.cancel();
            try {
                c.unregisterReceiver(receiver);
            } catch (Throwable ignored) {
            }
        }
    }
}
