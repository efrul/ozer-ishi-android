package il.ozer.assistant.sys;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import il.ozer.assistant.R;
import il.ozer.assistant.ui.QuickActivity;

/** "מוכן ברקע": שירות קבוע עם התראה שקטה. מודל ההכתבה נשאר טעון, ולחיצה על ההתראה פותחת הקשבה מיד. */
public final class ReadyService extends Service {
    public static void start(Context c) {
        try {
            ContextCompat.startForegroundService(c, new Intent(c, ReadyService.class));
        } catch (Throwable e) {
            Logs.w(c, "שירות רקע: " + e);
        }
    }

    public static void stop(Context c) {
        c.stopService(new Intent(c, ReadyService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notify.channels(this);
        Intent listen = new Intent(this, QuickActivity.class).setAction(QuickActivity.ACTION_LISTEN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 7, listen, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new NotificationCompat.Builder(this, Notify.CH_READY)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(getString(R.string.ready_service_label))
                .setContentText(getString(R.string.ready_text))
                .setContentIntent(pi)
                .addAction(R.drawable.ic_mic, getString(R.string.ready_listen), pi)
                .setOngoing(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(Notify.ID_READY, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(Notify.ID_READY, n);
        } catch (Throwable e) {
            Logs.w(this, "שירות רקע: " + e);
            stopSelf();
            return START_NOT_STICKY;
        }
        Core.get(this).preload();
        RuleRunner.listen(this);
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
