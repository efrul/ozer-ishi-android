package il.ozer.assistant.sys;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import il.ozer.assistant.R;
import il.ozer.assistant.ui.MainActivity;
import il.ozer.assistant.ui.RingActivity;

/** ערוצי ההתראות וההתראות עצמן (תזכורת, איפה הטלפון, עדכון). */
public final class Notify {
    private Notify() {
    }

    public static final String CH_REMINDERS = "reminders", CH_GUARD = "guard", CH_READY = "ready", CH_UPDATES = "updates",
            CH_RULES = "rules";
    public static final int ID_READY = 1, ID_GUARD = 2, ID_UPDATE = 3, ID_RECORD = 4;
    /** מזהה התראה של תזכורת = 1000 + מספר התזכורת. */
    public static int reminderId(int id) {
        return 1000 + id;
    }

    public static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel rem = new NotificationChannel(CH_REMINDERS, c.getString(R.string.ch_reminders), NotificationManager.IMPORTANCE_HIGH);
        rem.setDescription(c.getString(R.string.ch_reminders_desc));
        rem.enableVibration(true);
        rem.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        NotificationChannel guard = new NotificationChannel(CH_GUARD, c.getString(R.string.ch_guard), NotificationManager.IMPORTANCE_HIGH);
        guard.setDescription(c.getString(R.string.ch_guard_desc));
        Uri alarm = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (alarm == null) alarm = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        guard.setSound(alarm, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        guard.enableVibration(true);
        guard.setBypassDnd(true);
        NotificationChannel ready = new NotificationChannel(CH_READY, c.getString(R.string.ch_ready), NotificationManager.IMPORTANCE_MIN);
        ready.setDescription(c.getString(R.string.ch_ready_desc));
        ready.setShowBadge(false);
        NotificationChannel upd = new NotificationChannel(CH_UPDATES, c.getString(R.string.ch_updates), NotificationManager.IMPORTANCE_DEFAULT);
        upd.setDescription(c.getString(R.string.ch_updates_desc));
        nm.createNotificationChannel(rem);
        nm.createNotificationChannel(guard);
        nm.createNotificationChannel(ready);
        nm.createNotificationChannel(upd);
        NotificationChannel rules = new NotificationChannel(CH_RULES, c.getString(R.string.ch_rules), NotificationManager.IMPORTANCE_DEFAULT);
        rules.setDescription(c.getString(R.string.ch_rules_desc));
        nm.createNotificationChannel(rules);
    }

    static boolean allowed(Context c) {
        return NotificationManagerCompat.from(c).areNotificationsEnabled();
    }

    private static PendingIntent broadcast(Context c, String action, int id, String text) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(action).setData(Uri.parse("ozer://" + action + "/" + id))
                .putExtra(AlarmReceiver.EXTRA_ID, id).putExtra(AlarmReceiver.EXTRA_TEXT, text);
        return PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** תזכורת שהגיע זמנה: התראה בולטת, ומסך מלא כשהטלפון נעול. */
    @SuppressWarnings("MissingPermission")
    static void reminder(Context c, int id, String text) {
        channels(c);
        int nid = reminderId(id);
        Intent full = new Intent(c, RingActivity.class).putExtra(RingActivity.EXTRA_MODE, RingActivity.MODE_REMINDER)
                .putExtra(RingActivity.EXTRA_TEXT, text).putExtra(RingActivity.EXTRA_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent fullPi = PendingIntent.getActivity(c, nid, full, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CH_REMINDERS)
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle(c.getString(R.string.reminder_title))
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .setFullScreenIntent(fullPi, true)
                .addAction(R.drawable.ic_check, c.getString(R.string.reminder_done), broadcast(c, AlarmReceiver.DONE, id, text))
                .addAction(R.drawable.ic_schedule, c.getString(R.string.ring_snooze), broadcast(c, AlarmReceiver.SNOOZE, id, text));
        if (allowed(c)) NotificationManagerCompat.from(c).notify(nid, b.build());
    }

    @SuppressWarnings("MissingPermission")
    static void guard(Context c, String why) {
        channels(c);
        Intent full = new Intent(c, RingActivity.class).putExtra(RingActivity.EXTRA_MODE, RingActivity.MODE_GUARD)
                .putExtra(RingActivity.EXTRA_TEXT, why).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent fullPi = PendingIntent.getActivity(c, ID_GUARD, full, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CH_GUARD)
                .setSmallIcon(R.drawable.ic_phone)
                .setContentTitle(c.getString(R.string.ring_here))
                .setContentText(why)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setOngoing(true)
                .setContentIntent(fullPi)
                .setFullScreenIntent(fullPi, true)
                .addAction(R.drawable.ic_stop, c.getString(R.string.ring_stop), broadcast(c, AlarmReceiver.GUARD_STOP, ID_GUARD, ""));
        Notification n = b.build();
        n.flags |= Notification.FLAG_INSISTENT;
        if (allowed(c)) NotificationManagerCompat.from(c).notify(ID_GUARD, n);
    }

    /** מזהה התראה של כלל = 3000 + מספר הכלל (הפעלה חוזרת מחליפה את הקודמת). */
    static int ruleId(int id) {
        return 3000 + id;
    }

    /**
     * כלל פעל בלי מסך פתוח: התשובה בהתראה. entryId != 0 - יש פעולה שצריכה מסך, והלחיצה מבצעת אותה (MainActivity);
     * אחרת הלחיצה פותחת את השיחה.
     */
    @SuppressWarnings("MissingPermission")
    static void rule(Context c, il.ozer.assistant.core.Rules.Rule rule, il.ozer.assistant.core.Reply r, long entryId) {
        channels(c);
        int nid = ruleId(rule.id);
        StringBuilder body = new StringBuilder();
        if (r.title != null) body.append(r.title);
        if (r.hero != null) body.append(body.length() > 0 ? " " : "").append(r.hero);
        if (r.text != null && !r.text.isEmpty()) body.append(body.length() > 0 ? "\n" : "").append(r.text);
        if (entryId != 0) body.append("\n").append(c.getString(R.string.rule_tap));
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (entryId != 0) {
            open.setAction(MainActivity.ACTION_RULE).putExtra(MainActivity.EXTRA_ENTRY, entryId)
                    .putExtra(MainActivity.EXTRA_TEXT, rule.action);
        }
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CH_RULES)
                .setSmallIcon(R.drawable.ic_wand)
                .setContentTitle(c.getString(R.string.rule_title, rule.id, rule.action))
                .setContentText(body.toString())
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body.toString()))
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, nid, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        if (allowed(c)) NotificationManagerCompat.from(c).notify(nid, b.build());
    }

    public static void cancel(Context c, int nid) {
        NotificationManagerCompat.from(c).cancel(nid);
    }
}
