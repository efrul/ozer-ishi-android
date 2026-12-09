package il.ozer.assistant.sys;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.core.content.ContextCompat;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * מאקרו דרואיד: broadcast לחבילה com.arlosoft.macrodroid עם הפעולה il.ozer.assistant.MACRO ו-extras:
 * name (שם המאקרו), text (המילים שאחרי שם הפקודה), reply_id (קוד חד-פעמי כשמחכים לתשובה).
 * תשובה: broadcast עם הפעולה il.ozer.assistant.REPLY ו-reply_id + text. קוד תקף דקה; שאר התשובות נזרקות.
 */
public final class Macro {
    private Macro() {
    }

    public static final String PKG = "com.arlosoft.macrodroid";
    public static final String ACTION = "il.ozer.assistant.MACRO";
    public static final String REPLY = "il.ozer.assistant.REPLY";
    public static final String EXTRA_NAME = "name", EXTRA_TEXT = "text", EXTRA_REPLY_ID = "reply_id";
    static final long VALID_MS = 60000, LATE_MS = 8000;

    public interface Sink {
        /** תשובה שהגיעה (text) או null = עדיין לא הגיעה תשובה אחרי 8 שניות. */
        void reply(String replyId, String text);
    }

    private static final Map<String, Long> waiting = new HashMap<>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Sink sink;
    private static boolean registered;

    static String send(Context c, String name, String text, String replyId) {
        Intent i = new Intent(ACTION).setPackage(PKG)
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                .putExtra(EXTRA_NAME, name)
                .putExtra(EXTRA_TEXT, text == null ? "" : text);
        if (replyId != null) {
            i.putExtra(EXTRA_REPLY_ID, replyId);
            synchronized (waiting) {
                waiting.put(replyId, SystemClock.elapsedRealtime());
            }
            main.postDelayed(() -> {
                boolean still;
                synchronized (waiting) {
                    Long at = waiting.get(replyId);
                    still = at != null;
                }
                if (still && sink != null) sink.reply(replyId, null);
            }, LATE_MS);
        }
        try {
            c.sendBroadcast(i);
            return null;
        } catch (Throwable e) {
            return "לא הצלחתי לשלוח למאקרו דרואיד: " + e.getMessage();
        }
    }

    /** נרשם פעם אחת לכל התהליך (מ-Core). */
    static synchronized void listen(Context c, Sink s) {
        sink = s;
        if (registered) return;
        registered = true;
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String id = intent.getStringExtra(EXTRA_REPLY_ID), text = intent.getStringExtra(EXTRA_TEXT);
                if (id == null || text == null || text.trim().isEmpty()) return;
                boolean ok;
                synchronized (waiting) {
                    long now = SystemClock.elapsedRealtime();
                    for (Iterator<Map.Entry<String, Long>> it = waiting.entrySet().iterator(); it.hasNext(); ) {
                        if (now - it.next().getValue() > VALID_MS) it.remove();
                    }
                    ok = waiting.remove(id) != null;
                }
                if (ok && sink != null) sink.reply(id, text.trim());
            }
        };
        ContextCompat.registerReceiver(c.getApplicationContext(), r, new IntentFilter(REPLY), ContextCompat.RECEIVER_EXPORTED);
    }
}
