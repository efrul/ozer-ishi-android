package il.ozer.asr;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

/**
 * שירות קדמי שמחזיק את התהליך חי ואת המודל טעון בזיכרון, כדי שזיהוי הדיבור יתחיל מיד
 * ולא יחכה לטעינה. בלעדיו אנדרואיד זורק את התהליך כשאין מסך פתוח.
 */
public class KeepAliveService extends Service {
    private static final String TAG = "AsrKeep";
    private static final String CHANNEL = "keep";
    private static final int ID = 1;

    /** מפעיל את השירות (אם ההגדרה פעילה). מהרקע אנדרואיד עלול לסרב - אין בכך כשל. */
    public static void start(Context c) {
        if (!Cfg.keep(c)) return;
        try {
            ContextCompat.startForegroundService(c, new Intent(c, KeepAliveService.class));
        } catch (Throwable t) {
            Log.w(TAG, "start refused", t);
        }
    }

    public static void stop(Context c) {
        c.stopService(new Intent(c, KeepAliveService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,
                getString(R.string.channel_name), NotificationManager.IMPORTANCE_MIN));
        try {
            ServiceCompat.startForeground(this, ID, notification(false),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } catch (Throwable t) {
            Log.w(TAG, "startForeground refused", t);
            stopSelf();
            return START_NOT_STICKY;
        }
        Engine e = Engine.get(this);
        e.preload(() -> {
            try {
                nm.notify(ID, notification(e.loaded()));
            } catch (Throwable ignored) {
            }
        });
        return START_STICKY;
    }

    private Notification notification(boolean ready) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(getString(ready ? R.string.notif_ready : R.string.notif_loading))
                .setContentText(getString(R.string.notif_text))
                .setContentIntent(open)
                .setOngoing(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .build();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
