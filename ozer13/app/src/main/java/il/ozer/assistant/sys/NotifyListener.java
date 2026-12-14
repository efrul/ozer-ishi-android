package il.ozer.assistant.sys;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

import il.ozer.assistant.core.Env;
import il.ozer.assistant.core.Rules;

/**
 * גישה להתראות (באישור המשתמש): הקראת התראות ("מה ההתראות שלי"), תשובה להודעה מתוך ההתראה ("תענה לו ש..."),
 * זיהוי הנגן הפעיל (שליטה במדיה), וכללים ("כשמגיעה הודעה מאמא..."). שום דבר לא נשמר. כל עוד הגישה פעילה התהליך חי,
 * ולכן גם הכללים של המטען נרשמים מכאן.
 */
public final class NotifyListener extends NotificationListenerService {
    private static volatile NotifyListener instance;

    @Override
    public void onListenerConnected() {
        instance = this;
        RuleRunner.listen(this);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn.getPackageName().equals(getPackageName()) || sbn.isOngoing()) return;
            Notification n = sbn.getNotification();
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
            if (Rules.load(new AndroidEnv(this)).isEmpty()) return;
            Bundle x = n.extras;
            String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
            if (title == null) title = str(x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
            String text = lastMessage(x);
            if (text == null) text = str(x.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if (text == null) text = str(x.getCharSequence(Notification.EXTRA_TEXT));
            if (title == null && text == null) return;
            String app = new AndroidEnv(this).label(sbn.getPackageName());
            // חבילה \n אפליקציה \n כותרת \n טקסט (Rules.event)
            String data = sbn.getPackageName() + "\n" + (app == null ? sbn.getPackageName() : app) + "\n"
                    + (title == null ? "" : title) + "\n" + (text == null ? "" : text);
            RuleRunner.event(this, Rules.NOTIF, data);
        } catch (Throwable e) {
            Logs.w(this, "כללים: התראה: " + e);
        }
    }

    @Override
    public void onListenerDisconnected() {
        instance = null;
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    static List<Env.Notif> snapshot(Context c) {
        List<Env.Notif> out = new ArrayList<>();
        NotifyListener s = instance;
        if (s == null) return out;
        StatusBarNotification[] all;
        try {
            all = s.getActiveNotifications();
        } catch (Throwable e) {
            return out;
        }
        if (all == null) return out;
        AndroidEnv env = new AndroidEnv(c);
        for (StatusBarNotification sbn : all) {
            Notification n = sbn.getNotification();
            if (sbn.getPackageName().equals(c.getPackageName()) || sbn.isOngoing()) continue;
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            Bundle x = n.extras;
            String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
            if (title == null) title = str(x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
            String text = lastMessage(x);
            if (text == null) text = str(x.getCharSequence(Notification.EXTRA_BIG_TEXT));
            if (text == null) text = str(x.getCharSequence(Notification.EXTRA_TEXT));
            if (title == null && text == null) continue;
            String app = env.label(sbn.getPackageName());
            out.add(new Env.Notif(sbn.getKey(), app == null ? sbn.getPackageName() : app, title == null ? "" : title,
                    text == null ? "" : text, sbn.getPostTime(), replyAction(n) != null));
        }
        out.sort((a, b) -> Long.compare(b.time, a.time));
        return out;
    }

    private static String str(CharSequence s) {
        if (s == null) return null;
        String t = s.toString().trim();
        return t.isEmpty() ? null : t;
    }

    private static String lastMessage(Bundle x) {
        Parcelable[] msgs = x.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (msgs == null || msgs.length == 0) return null;
        Parcelable p = msgs[msgs.length - 1];
        if (p instanceof Bundle) return str(((Bundle) p).getCharSequence("text"));
        return null;
    }

    private static Notification.Action replyAction(Notification n) {
        if (n.actions == null) return null;
        Notification.Action any = null;
        for (Notification.Action a : n.actions) {
            RemoteInput[] ri = a.getRemoteInputs();
            if (ri == null || ri.length == 0) continue;
            boolean free = false;
            for (RemoteInput r : ri) if (r.getAllowFreeFormInput()) free = true;
            if (!free) continue;
            if (Build.VERSION.SDK_INT >= 28 && a.getSemanticAction() == Notification.Action.SEMANTIC_ACTION_REPLY) return a;
            if (any == null) any = a;
        }
        return any;
    }

    /** null = נשלח; אחרת הודעה. */
    static String reply(Context c, String key, String text) {
        NotifyListener s = instance;
        if (s == null) return "אין לעוזר גישה להתראות";
        try {
            for (StatusBarNotification sbn : s.getActiveNotifications()) {
                if (!sbn.getKey().equals(key)) continue;
                Notification.Action a = replyAction(sbn.getNotification());
                if (a == null) return "אי אפשר לענות להתראה הזו";
                RemoteInput[] ri = a.getRemoteInputs();
                Intent i = new Intent();
                Bundle results = new Bundle();
                for (RemoteInput r : ri) results.putCharSequence(r.getResultKey(), text);
                RemoteInput.addResultsToIntent(ri, i, results);
                a.actionIntent.send(c, 0, i);
                return null;
            }
            return "ההתראה כבר לא קיימת";
        } catch (PendingIntent.CanceledException e) {
            return "ההתראה כבר לא קיימת";
        } catch (Throwable e) {
            return "השליחה נכשלה";
        }
    }
}
