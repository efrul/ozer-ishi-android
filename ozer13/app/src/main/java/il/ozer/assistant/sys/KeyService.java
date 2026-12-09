package il.ozer.assistant.sys;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;

import il.ozer.assistant.ui.QuickActivity;

/**
 * שירות נגישות: (1) לחיצה ארוכה על מקש עוצמה (הגברה או הנמכה, לפי ההגדרה) פותחת הקשבה (לחיצה קצרה - עוצמה כרגיל);
 * (2) פעולות מערכת בבקשה (חזרה, בית, נעילה, צילום מסך...); (3) קריאת הטקסט שעל המסך (של האפליקציה שמאחורי החלון המהיר).
 */
public final class KeyService extends AccessibilityService {
    private static volatile KeyService instance;
    private static final long LONG_PRESS = 550;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean downHandled, longFired;
    private final Runnable longPress = () -> {
        longFired = true;
        Intent i = new Intent(this, QuickActivity.class).setAction(QuickActivity.ACTION_LISTEN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            startActivity(i);
        } catch (Throwable e) {
            Logs.w(this, "מקש: " + e);
        }
    };

    public static boolean running() {
        return instance != null;
    }

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        boolean down = "down".equals(Prefs.get(this, Prefs.KEY, "up"));
        if (e.getKeyCode() != (down ? KeyEvent.KEYCODE_VOLUME_DOWN : KeyEvent.KEYCODE_VOLUME_UP)
                || !Prefs.on(this, Prefs.KEYS, true)) return false;
        AudioManager am = getSystemService(AudioManager.class);
        if (am != null && (am.getMode() == AudioManager.MODE_IN_CALL || am.getMode() == AudioManager.MODE_IN_COMMUNICATION
                || am.getMode() == AudioManager.MODE_RINGTONE)) {
            return false; // בשיחה ובצלצול - המקש עובד כרגיל
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() == 0) {
                downHandled = true;
                longFired = false;
                main.postDelayed(longPress, LONG_PRESS);
            }
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_UP && downHandled) {
            downHandled = false;
            main.removeCallbacks(longPress);
            if (!longFired && am != null) {
                am.adjustSuggestedStreamVolume(down ? AudioManager.ADJUST_LOWER : AudioManager.ADJUST_RAISE,
                        AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI);
            }
            return true;
        }
        return false;
    }

    /** null = בוצע; אחרת הודעה. */
    public static String global(String action) {
        KeyService s = instance;
        if (s == null) return "service";
        int a;
        switch (action) {
            case "back": a = GLOBAL_ACTION_BACK; break;
            case "home": a = GLOBAL_ACTION_HOME; break;
            case "recents": a = GLOBAL_ACTION_RECENTS; break;
            case "notifications": a = GLOBAL_ACTION_NOTIFICATIONS; break;
            case "quick": a = GLOBAL_ACTION_QUICK_SETTINGS; break;
            case "power": a = GLOBAL_ACTION_POWER_DIALOG; break;
            case "lock":
                if (Build.VERSION.SDK_INT < 28) return "נעילת מסך אפשרית מאנדרואיד 9";
                a = GLOBAL_ACTION_LOCK_SCREEN;
                break;
            case "screenshot":
                if (Build.VERSION.SDK_INT < 28) return "צילום מסך אפשרי מאנדרואיד 9";
                a = GLOBAL_ACTION_TAKE_SCREENSHOT;
                break;
            default:
                return "פעולה לא מוכרת";
        }
        return s.performGlobalAction(a) ? null : "המערכת לא ביצעה את הפעולה";
    }

    /** הטקסט שעל המסך - של האפליקציה שמאחורי החלון של העוזר (או null). */
    public static String screenText() {
        KeyService s = instance;
        if (s == null) return null;
        String own = s.getPackageName();
        AccessibilityNodeInfo root = null;
        try {
            List<AccessibilityWindowInfo> ws = s.getWindows();
            for (AccessibilityWindowInfo w : ws) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo r = w.getRoot();
                if (r == null) continue;
                CharSequence pkg = r.getPackageName();
                if (pkg != null && (own.contentEquals(pkg) || "com.android.systemui".contentEquals(pkg))) continue;
                root = r;
                break;
            }
            if (root == null) {
                AccessibilityNodeInfo r = s.getRootInActiveWindow();
                if (r != null && r.getPackageName() != null && !own.contentEquals(r.getPackageName())) root = r;
            }
        } catch (Throwable e) {
            return null;
        }
        if (root == null) return null;
        StringBuilder sb = new StringBuilder();
        collect(root, sb, 0);
        return sb.toString().trim();
    }

    private static void collect(AccessibilityNodeInfo n, StringBuilder sb, int depth) {
        if (n == null || depth > 40 || sb.length() > 6000) return;
        if (!n.isVisibleToUser()) return;
        CharSequence t = n.getText();
        if (t == null || t.length() == 0) t = n.getContentDescription();
        if (t != null && t.length() > 0) {
            String s = t.toString().trim();
            if (!s.isEmpty() && (sb.length() == 0 || !sb.toString().endsWith(s + "\n"))) sb.append(s).append('\n');
        }
        for (int i = 0; i < n.getChildCount(); i++) collect(n.getChild(i), sb, depth + 1);
    }
}
