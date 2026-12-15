package il.ozer.assistant.ui;

import android.Manifest;
import android.app.Activity;
import android.app.SearchManager;
import android.app.StatusBarManager;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import il.ozer.assistant.R;
import il.ozer.assistant.core.Action;
import il.ozer.assistant.core.Env;
import il.ozer.assistant.core.NavApps;
import il.ozer.assistant.core.Reply;
import il.ozer.assistant.core.Txt;
import il.ozer.assistant.sys.AndroidEnv;
import il.ozer.assistant.sys.AssistTile;
import il.ozer.assistant.sys.Core;
import il.ozer.assistant.sys.Entry;
import il.ozer.assistant.sys.KeyService;
import il.ozer.assistant.sys.Logs;
import il.ozer.assistant.sys.Minyanim;
import il.ozer.assistant.sys.NotifyListener;
import il.ozer.assistant.sys.Recorder;
import il.ozer.assistant.sys.WidgetProvider;

/** מבצע הפעולות שהבינה מתארת ({@link Action}): כל מה שנוגע במערכת, באפליקציות אחרות ובממשק. */
final class Actions {
    private Actions() {
    }

    static void run(BaseActivity act, Action a, Entry e, boolean voice) {
        Core core = act.core;
        String arg = a.arg == null ? "" : a.arg;
        try {
            switch (a.kind) {
                case Action.SAY:
                    core.ask(arg, false);
                    return;
                case Action.CONFIRM:
                    core.consume(e);
                    core.confirm(voice, a.arg);
                    return;
                case Action.CANCEL:
                    core.consume(e);
                    core.cancel(voice);
                    return;
                case Action.CALL:
                    call(act, arg);
                    return;
                case Action.DIAL:
                    start(act, new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", arg, null)), true);
                    return;
                case Action.SMS_APP: {
                    String[] p = split(arg, 2);
                    Intent i = new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", p[0], null));
                    if (!p[1].isEmpty()) i.putExtra("sms_body", p[1]);
                    start(act, i, true);
                    return;
                }
                case Action.OPEN_APP: {
                    Intent i = act.getPackageManager().getLaunchIntentForPackage(arg);
                    if (i == null) act.notice(R.string.no_app_for_action);
                    else start(act, i, true);
                    return;
                }
                case Action.INTENT:
                    intent(act, arg);
                    return;
                case Action.VIEW:
                    view(act, arg);
                    return;
                case Action.BROADCAST:
                    broadcast(act, arg);
                    return;
                case Action.ALARM:
                    alarm(act, arg);
                    return;
                case Action.TIMER: {
                    String[] p = split(arg, 2);
                    Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                            .putExtra(AlarmClock.EXTRA_LENGTH, num(p[0], 60))
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
                    if (!p[1].isEmpty()) i.putExtra(AlarmClock.EXTRA_MESSAGE, p[1]);
                    start(act, i, false);
                    return;
                }
                case Action.SHOW_ALARMS:
                    start(act, new Intent(AlarmClock.ACTION_SHOW_ALARMS), true);
                    return;
                case Action.COPY:
                    copy(act, a.arg != null ? a.arg : e.plain());
                    return;
                case Action.SHARE:
                    share(act, a.arg != null ? a.arg : e.plain());
                    return;
                case Action.SETTINGS:
                    if (openSettings(act, arg)) act.launched();
                    else act.notice(R.string.no_app_for_action);
                    return;
                case Action.PERMIT:
                    permit(act, arg, voice);
                    return;
                case Action.CAMERA:
                    act.camera(arg);
                    return;
                case Action.RECORD:
                    if ("stop".equals(arg)) stopRecording(act);
                    else startRecording(act);
                    return;
                case Action.PLAY: {
                    if (arg.isEmpty()) {
                        Recorder.stopPlay();
                        return;
                    }
                    String err = Recorder.play(act, arg);
                    if (err != null) core.post(Reply.fail(err).icon("record"));
                    return;
                }
                case Action.CONTACT_ADD: {
                    String[] p = split(arg, 2);
                    Intent i = new Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE);
                    if (!p[0].isEmpty()) i.putExtra(ContactsContract.Intents.Insert.NAME, p[0]);
                    if (!p[1].isEmpty()) i.putExtra(ContactsContract.Intents.Insert.PHONE, p[1]);
                    start(act, i, true);
                    return;
                }
                case Action.EVENT_ADD: {
                    String[] p = split(arg, 3);
                    Intent i = new Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                            .putExtra(CalendarContract.Events.TITLE, p[0]);
                    long begin = lng(p[1]), end = lng(p[2]);
                    if (begin > 0) i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin);
                    if (end > 0) i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end);
                    start(act, i, true);
                    return;
                }
                case Action.NAVIGATE:
                    navigate(act, arg);
                    return;
                case Action.MAP:
                    map(act, arg);
                    return;
                case Action.MINYAN: {
                    Intent i = Minyanim.open(act, arg.isEmpty() ? -1 : (int) num(arg, -1));
                    if (i == null) act.notice(R.string.no_app_for_action);
                    else start(act, i, true);
                    return;
                }
                case Action.CLEAR_CHAT:
                    // "שיחה חדשה": נשאר רק הכרטיס שאישר את זה
                    core.clearExcept(a.auto() ? e : null);
                    return;
                case Action.CLEAR_LAST:
                    core.removeLastExchange(e);
                    return;
                case Action.OUR_SETTINGS:
                    act.startActivity(new Intent(act, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SECTION, arg));
                    act.launched();
                    return;
                case Action.LOCATE:
                    // Core מחפש את המיקום כשהתשובה מגיעה (גם בלי מסך פתוח)
                    return;
                case Action.CITY: {
                    core.env.setPref("city", arg);
                    Reply r = new Reply("בסדר. מעכשיו " + (a.label != null ? a.label : "זמני היום לפי העיר החדשה") + ".").icon("sun");
                    r.speech = "";
                    core.post(r);
                    return;
                }
                case Action.WEB:
                    web(act, arg);
                    return;
                case Action.SCREEN:
                    screen(act, arg);
                    return;
                case Action.PIN:
                    pin(act, arg, act::notice);
                    return;
                case Action.SAVE:
                    save(act, arg);
                    return;
                default:
                    Logs.w(act, "פעולה לא מוכרת: " + a);
            }
        } catch (Throwable t) {
            Logs.w(act, "פעולה " + a + ": " + t);
            act.notice(R.string.action_failed);
        }
    }

    // ---------- עזרים ----------

    /** "א|ב|ג" -> בדיוק n חלקים (החלק האחרון כולל את השאר). */
    static String[] split(String s, int n) {
        String[] out = new String[n];
        String rest = s == null ? "" : s;
        for (int i = 0; i < n; i++) {
            int bar = i < n - 1 ? rest.indexOf('|') : -1;
            if (bar >= 0) {
                out[i] = rest.substring(0, bar);
                rest = rest.substring(bar + 1);
            } else {
                out[i] = rest;
                rest = "";
            }
        }
        return out;
    }

    private static long num(String s, long def) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static long lng(String s) {
        return num(s, 0);
    }

    /** פתיחת מסך; leaves = עוזבים את העוזר (החלון המהיר נסגר). */
    static boolean start(BaseActivity act, Intent i, boolean leaves) {
        try {
            act.startActivity(i);
            if (leaves) act.launched();
            return true;
        } catch (ActivityNotFoundException e) {
            act.notice(R.string.no_app_for_action);
        } catch (SecurityException e) {
            Logs.w(act, "פתיחה נחסמה: " + e);
            act.notice(R.string.action_failed);
        }
        return false;
    }

    static boolean tryStart(Context c, Intent i) {
        try {
            if (!(c instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    /** חיוג אמיתי. בפעם הראשונה מתבקשת הרשאת החיוג; רק אם היא נדחתה - נפתח החייגן עם המספר. */
    private static void call(BaseActivity act, String number) {
        callIntent(act, new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)));
    }

    private static void callIntent(BaseActivity act, Intent call) {
        act.askPermissions(new String[]{Manifest.permission.CALL_PHONE}, () -> start(act, call, true), () -> {
            act.notice(R.string.call_needs_permission);
            start(act, new Intent(call).setAction(Intent.ACTION_DIAL), true);
        });
    }

    private static void intent(BaseActivity act, String uri) throws Exception {
        Intent i = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME);
        i.setSelector(null);
        i.setClipData(null);
        i.setFlags(i.getFlags() & ~(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Intent.ACTION_CALL.equals(i.getAction())) {
            callIntent(act, i);
            return;
        }
        start(act, i, true);
    }

    /** broadcast מכרטיס כלי: רק לחבילה מסוימת, בלי הרשאות לקבצים (כמו {@link #intent}). */
    private static void broadcast(BaseActivity act, String uri) throws Exception {
        Intent i = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME);
        i.setSelector(null);
        i.setClipData(null);
        i.setFlags(i.getFlags() & ~(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION));
        if (i.getPackage() == null && i.getComponent() == null) {
            act.notice(R.string.no_app_for_action);
            return;
        }
        i.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
        act.sendBroadcast(i);
    }

    private static void view(BaseActivity act, String arg) {
        Uri u = arg.startsWith("/") ? FileProvider.getUriForFile(act, act.getPackageName() + ".files", new File(arg)) : Uri.parse(arg);
        Intent i = new Intent(Intent.ACTION_VIEW);
        if ("content".equals(u.getScheme())) {
            String type = null;
            try {
                type = act.getContentResolver().getType(u);
            } catch (Throwable ignored) {
            }
            i.setDataAndType(u, type);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            i.setData(u);
        }
        start(act, i, true);
    }

    private static void alarm(BaseActivity act, String arg) {
        String[] p = split(arg, 3);
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, (int) num(p[0], 7))
                .putExtra(AlarmClock.EXTRA_MINUTES, (int) num(p[1], 0))
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        if (!p[2].isEmpty()) i.putExtra(AlarmClock.EXTRA_MESSAGE, p[2]);
        start(act, i, false);
    }

    static void copy(BaseActivity act, String text) {
        ClipboardManager cm = act.getSystemService(ClipboardManager.class);
        if (cm == null || text == null) return;
        cm.setPrimaryClip(ClipData.newPlainText(act.getString(R.string.app_name), text));
        Core.clip = text;
        // מאנדרואיד 13 המערכת עצמה מראה שהועתק
        if (Build.VERSION.SDK_INT < 33) act.notice(R.string.copied);
    }

    static void share(BaseActivity act, String text) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
        start(act, Intent.createChooser(send, act.getString(R.string.share)), false);
    }

    private static void permit(BaseActivity act, String arg, boolean voice) {
        String[] p = split(arg, 2);
        List<String> perms = new ArrayList<>();
        for (String key : p[0].split(",")) {
            if (key.trim().isEmpty()) continue;
            for (String perm : AndroidEnv.permissions(key.trim())) if (!perms.contains(perm)) perms.add(perm);
        }
        String retry = p[1].trim();
        act.askPermissions(perms.toArray(new String[0]), () -> {
            if (!retry.isEmpty()) act.core.retry(retry, voice);
        }, () -> {
            Reply r = Reply.fail("בלי ההרשאה אי אפשר לעשות את זה. אפשר לאשר אותה בכל זמן בפרטי האפליקציה.").icon("lock");
            r.act(Action.SETTINGS, act.getString(R.string.perm_open_settings), "app", "settings");
            act.core.post(r);
        });
    }

    // ---------- הקלטה ----------

    static void startRecording(BaseActivity act) {
        String err = Recorder.start(act);
        if (err != null) act.core.post(Reply.fail(err).icon("record"));
        act.refreshMic();
        act.onState();
    }

    static void stopRecording(BaseActivity act) {
        long started = Recorder.startedAt();
        File f = Recorder.stop();
        act.refreshMic();
        act.onState();
        Reply r;
        if (f == null) {
            r = new Reply("אין הקלטה פעילה.").icon("record");
        } else {
            long secs = started > 0 ? Math.max(1, (System.currentTimeMillis() - started) / 1000) : 0;
            r = new Reply("ההקלטה נשמרה" + (secs > 0 ? " (" + Txt.secondsText(secs) + ")" : "") + ".").icon("record");
            r.act(Action.PLAY, "השמעה", f.getPath(), "play");
            r.act(Action.SAY, "כל ההקלטות", "ההקלטות שלי", "list");
        }
        r.speech = "";
        r.append = true;
        r.sep = "\n";
        act.core.post(r);
    }

    // ---------- ניווט וחיפוש ----------

    /** arg כמו ב-{@link Action#NAVIGATE}: "יעד|מוצא|אופן|חבילה|lat,lon יעד|lat,lon מוצא". */
    private static void navigate(BaseActivity act, String arg) {
        String[] p = split(arg, 6);
        String dest = p[0].trim(), from = p[1].trim(), mode = p[2].trim(), pkg = p[3].trim(), destLL = p[4].trim(), fromLL = p[5].trim();
        boolean ok = !pkg.isEmpty() && (tryStart(act, navIntent(act, pkg, dest, from, mode, destLL, fromLL))
                || tryStart(act, geo(dest, destLL).setPackage(pkg)));
        if (!ok) {
            // בלי אפליקציה מסוימת (או שהיא לא נפתחה): Waze, מפות Google, ואז כל אפליקציית מפות
            String q = Uri.encode(dest);
            ok = from.isEmpty() && tryStart(act, navIntent(act, NavApps.WAZE, dest, "", "", destLL, ""))
                    || tryStart(act, navIntent(act, NavApps.GOOGLE, dest, from, mode, destLL, fromLL))
                    || tryStart(act, viewUri("google.navigation:q=" + q))
                    || tryStart(act, geo(dest, destLL));
        }
        if (ok) act.launched();
        else act.notice(R.string.no_app_for_action);
    }

    private static final String COORDS = "^-?\\d+(\\.\\d+)?\\s*,\\s*-?\\d+(\\.\\d+)?$";

    /** הקישור העשיר ביותר שהאפליקציה מבינה; לאפליקציה לא מוכרת - geo: (יעד בלבד). */
    static Intent navIntent(Context c, String pkg, String dest, String from, String mode, String destLL, String fromLL) {
        String q = Uri.encode(dest);
        String[] d = destLL.split(","), o = from.isEmpty() ? new String[0] : fromLL.split(",");
        if (NavApps.isOsmAnd(pkg)) {
            // osmand.api://navigate (ExternalApiHelper של OsmAnd; פתוח לכל אפליקציה). בלי start_* - מהמיקום הנוכחי
            String profile = "w".equals(mode) ? "pedestrian" : "b".equals(mode) ? "bicycle" : "transit".equals(mode) ? "public_transport" : "car";
            String start = o.length == 2 ? "&start_lat=" + o[0] + "&start_lon=" + o[1] + "&start_name=" + Uri.encode(from) : "";
            if (d.length == 2) {
                return viewUri("osmand.api://navigate?dest_lat=" + d[0] + "&dest_lon=" + d[1] + "&dest_name=" + q
                        + start + "&profile=" + profile).setPackage(pkg);
            }
            // יעד בלי קואורדינטות: חיפוש סביב המוצא או המיקום הנוכחי, ובחירה מתוך התוצאות
            double[] here = new AndroidEnv(c).lastLocation();
            String center = o.length == 2 ? o[0] + "&search_lon=" + o[1]
                    : here != null ? fmt(here[0]) + "&search_lon=" + fmt(here[1]) : null;
            if (center == null) return geo(dest, "").setPackage(pkg);
            return viewUri("osmand.api://navigate_search?dest_search_query=" + q + "&search_lat=" + center
                    + "&show_search_results=true" + start + "&profile=" + profile).setPackage(pkg);
        }
        if (NavApps.isOrganic(pkg)) {
            // om://route - חמשת הפרמטרים חובה ובסדר הזה (map/mwm_url.cpp של Organic Maps); מוצא ויעד בקואורדינטות
            if (d.length != 2) return geo(dest, "").setPackage(pkg); // חיפוש
            String type = "w".equals(mode) ? "pedestrian" : "b".equals(mode) ? "bicycle" : "transit".equals(mode) ? "transit" : "vehicle";
            String sll = null, sname = from;
            if (o.length == 2) {
                sll = o[0] + "," + o[1];
            } else if (from.isEmpty()) {
                double[] here = new AndroidEnv(c).lastLocation();
                // רק מיקום עדכני (עד 10 דקות) - אחרת המסלול יתחיל ממקום אחר
                if (here != null && here.length > 3 && System.currentTimeMillis() - (long) here[3] < 10 * 60_000L) {
                    sll = fmt(here[0]) + "," + fmt(here[1]);
                    sname = c.getString(R.string.my_location);
                }
            }
            if (sll == null) return geo(dest, destLL).setPackage(pkg); // כרטיס המקום - ממנו "מסלול"
            return viewUri("om://route?sll=" + sll + "&saddr=" + Uri.encode(sname) + "&dll=" + d[0] + "," + d[1]
                    + "&daddr=" + q + "&type=" + type).setPackage(pkg);
        }
        if (NavApps.GOOGLE.equals(pkg)) {
            if (!from.isEmpty() || "transit".equals(mode)) {
                String travel = "w".equals(mode) ? "walking" : "b".equals(mode) ? "bicycling" : "transit".equals(mode) ? "transit" : "driving";
                return viewUri("https://www.google.com/maps/dir/?api=1" + (from.isEmpty() ? "" : "&origin=" + Uri.encode(from))
                        + "&destination=" + q + "&travelmode=" + travel).setPackage(pkg);
            }
            return viewUri("google.navigation:q=" + q + "&mode=" + (mode.isEmpty() || "transit".equals(mode) ? "d" : mode)).setPackage(pkg);
        }
        if (NavApps.WAZE.equals(pkg)) {
            boolean coords = dest.matches(COORDS);
            return viewUri(coords ? "https://waze.com/ul?ll=" + dest.replace(" ", "") + "&navigate=yes"
                    : "https://waze.com/ul?q=" + q + "&navigate=yes").setPackage(pkg);
        }
        if (NavApps.MOOVIDOS.equals(pkg)) {
            // moovidos://route (INTENT_API.md של מובידוס, §2): מוצא ויעד - "lat,lon" או טקסט; בלי from - מהמיקום הנוכחי
            String to = d.length == 2 ? d[0] + "," + d[1] : dest;
            String fr = from.isEmpty() ? "" : "from=" + Uri.encode(o.length == 2 ? o[0] + "," + o[1] : from) + "&";
            return viewUri("moovidos://route?" + fr + "to=" + Uri.encode(to)).setPackage(pkg);
        }
        if (NavApps.MOOVIT.equals(pkg)) {
            // https://moovit.com/developers/deeplinking/ - בלי קואורדינטות נפתחת המפה במיקום הנוכחי
            StringBuilder u = new StringBuilder("moovit://directions?");
            if (d.length == 2) u.append("dest_lat=").append(d[0]).append("&dest_lon=").append(d[1]).append('&');
            u.append("dest_name=").append(q);
            if (o.length == 2) {
                u.append("&orig_lat=").append(o[0]).append("&orig_lon=").append(o[1]).append("&orig_name=").append(Uri.encode(from));
            }
            u.append("&auto_run=true&partner_id=voice-assistant");
            return viewUri(u.toString()).setPackage(pkg);
        }
        return geo(dest, destLL).setPackage(pkg);
    }

    /** geo: - עם קואורדינטות כשיש (כל אפליקציות המפות מבינות), אחרת חיפוש לפי שם. */
    private static Intent geo(String dest, String ll) {
        return ll.isEmpty() ? viewUri("geo:0,0?q=" + Uri.encode(dest)) : viewUri("geo:" + ll + "?q=" + ll + "(" + Uri.encode(dest) + ")");
    }

    private static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.5f", v);
    }

    private static Intent viewUri(String uri) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
    }

    /** arg = "מה לחפש|חבילה": מקום במפה, או חיפוש בסביבה ("תחנת דלק"). */
    private static void map(BaseActivity act, String arg) {
        String[] p = split(arg, 2);
        String q = Uri.encode(p[0].trim()), pkg = p[1].trim();
        Intent geo = viewUri("geo:0,0?q=" + q);
        if (!pkg.isEmpty() && tryStart(act, new Intent(geo).setPackage(pkg)) || tryStart(act, geo)
                || tryStart(act, viewUri("https://www.google.com/maps/search/?api=1&query=" + q))) {
            act.launched();
        } else {
            act.notice(R.string.no_app_for_action);
        }
    }

    private static void web(BaseActivity act, String q) {
        Intent search = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q);
        if (tryStart(act, search) || tryStart(act, new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))))) {
            act.launched();
        } else {
            act.notice(R.string.no_app_for_action);
        }
    }

    // ---------- מסכי מערכת ----------

    /** מסך הגדרות של המערכת לפי מפתח (ראו {@link Action#SETTINGS}); false = לא נמצא אף מסך. */
    static boolean openSettings(Context c, String key) {
        String pkg = c.getPackageName();
        Uri pkgUri = Uri.fromParts("package", pkg, null);
        int sdk = Build.VERSION.SDK_INT;
        List<Intent> tries = new ArrayList<>();
        switch (key == null ? "" : key) {
            case "wifi":
                tries.add(new Intent(Settings.ACTION_WIFI_SETTINGS));
                break;
            case "internet":
            case "data":
                if (sdk >= 29) tries.add(new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY));
                if (sdk >= 28 && "data".equals(key)) tries.add(new Intent(Settings.ACTION_DATA_USAGE_SETTINGS));
                tries.add(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
                break;
            case "bluetooth":
                tries.add(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                break;
            case "volume":
                if (sdk >= 29) tries.add(new Intent(Settings.Panel.ACTION_VOLUME));
                tries.add(new Intent(Settings.ACTION_SOUND_SETTINGS));
                break;
            case "nfc":
                if (sdk >= 29) tries.add(new Intent(Settings.Panel.ACTION_NFC));
                tries.add(new Intent(Settings.ACTION_NFC_SETTINGS));
                break;
            case "location":
                tries.add(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                break;
            case "accessibility":
                tries.add(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                break;
            case "notif_access":
                if (sdk >= 30) {
                    tries.add(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                                    new ComponentName(c, NotifyListener.class).flattenToString()));
                }
                tries.add(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                break;
            case "dnd_access":
                tries.add(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
                break;
            case "write_settings":
                tries.add(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri));
                break;
            case "app":
                tries.add(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri));
                break;
            case "tts":
                tries.add(new Intent("com.android.settings.TTS_SETTINGS"));
                break;
            case "assistant":
                tries.add(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS));
                tries.add(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
                break;
            case "battery":
                tries.add(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS));
                break;
            case "display":
                tries.add(new Intent(Settings.ACTION_DISPLAY_SETTINGS));
                break;
            case "sound":
                tries.add(new Intent(Settings.ACTION_SOUND_SETTINGS));
                break;
            case "default_apps":
                tries.add(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
                break;
            case "airplane":
                tries.add(new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS));
                break;
            case "hotspot":
                tries.add(new Intent("android.settings.TETHER_SETTINGS"));
                tries.add(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
                break;
            case "notifications":
                tries.add(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg));
                break;
            case "date":
                tries.add(new Intent(Settings.ACTION_DATE_SETTINGS));
                break;
            case "language":
                tries.add(new Intent(Settings.ACTION_LOCALE_SETTINGS));
                break;
            case "storage":
                tries.add(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
                break;
            case "install":
                tries.add(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri));
                break;
            case "full_screen":
                if (sdk >= 34) tries.add(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri));
                tries.add(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg));
                break;
            default:
                break;
        }
        tries.add(new Intent(Settings.ACTION_SETTINGS));
        for (Intent i : tries) if (tryStart(c, i)) return true;
        return false;
    }

    private static void screen(BaseActivity act, String action) {
        act.hideForScreen();
        // אחרי שהחלון שלנו ירד מהמסך
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            String err = KeyService.global(action);
            if (err != null) Logs.w(act.getApplicationContext(), "פעולת מסך " + action + ": " + err);
        }, 550);
    }

    interface Notice {
        void show(String text);
    }

    /** הוספת האריח להגדרות המהירות (אנדרואיד 13+) או הוידג׳ט למסך הבית. */
    static void pin(Activity act, String which, Notice notice) {
        if ("tile".equals(which)) {
            if (Build.VERSION.SDK_INT >= 33) {
                StatusBarManager sbm = act.getSystemService(StatusBarManager.class);
                if (sbm != null) {
                    sbm.requestAddTileService(new ComponentName(act, AssistTile.class), act.getString(R.string.tile_label),
                            Icon.createWithResource(act, R.drawable.ic_mic), act.getMainExecutor(), result -> {
                                if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
                                    notice.show("האריח כבר נמצא בהגדרות המהירות.");
                                else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED)
                                    notice.show("האריח נוסף. אפשר להזיז אותו בעריכת ההגדרות המהירות.");
                            });
                    return;
                }
            }
            notice.show("אפשר להוסיף את האריח \"עוזר\" מעריכת ההגדרות המהירות (סמל העיפרון).");
            return;
        }
        AppWidgetManager m = AppWidgetManager.getInstance(act);
        if (m != null && m.isRequestPinAppWidgetSupported()) {
            m.requestPinAppWidget(new ComponentName(act, WidgetProvider.class), null, null);
        } else {
            notice.show("אפשר להוסיף את הוידג׳ט בלחיצה ארוכה על מסך הבית ← וידג׳טים ← עוזר.");
        }
    }

    // ---------- שמירת קובץ ----------

    /** "תיקייה/שם|טקסט": למסמכים (Documents/עוזר) - קובץ שרואים גם מחוץ לעוזר. */
    private static void save(BaseActivity act, String arg) {
        String[] p = split(arg, 2);
        String path = p[0], text = p[1];
        int slash = path.lastIndexOf('/');
        String folder = slash >= 0 ? path.substring(0, slash) : "";
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        String where = null;
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (Build.VERSION.SDK_INT >= 29) {
            String sub = "/עוזר" + (folder.isEmpty() ? "" : "/" + folder);
            String[][] places = {
                    {Environment.DIRECTORY_DOCUMENTS, "files"},
                    {Environment.DIRECTORY_DOWNLOADS, "downloads"}};
            for (String[] pl : places) {
                try {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    v.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH, pl[0] + sub);
                    Uri coll = "files".equals(pl[1]) ? MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                            : MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                    Uri u = act.getContentResolver().insert(coll, v);
                    if (u == null) continue;
                    try (OutputStream out = act.getContentResolver().openOutputStream(u)) {
                        if (out == null) throw new java.io.IOException("no stream");
                        out.write(bytes);
                    }
                    where = pl[0] + sub + "/" + name;
                    break;
                } catch (Throwable t) {
                    Logs.w(act, "שמירה ב-" + pl[0] + ": " + t);
                }
            }
        }
        if (where == null) {
            try {
                File dir = new File(act.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), folder);
                if (!dir.isDirectory() && !dir.mkdirs()) throw new java.io.IOException("mkdirs");
                File f = new File(dir, name);
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(bytes);
                }
                where = f.getPath();
            } catch (Throwable t) {
                Logs.w(act, "שמירה: " + t);
            }
        }
        Reply r = where != null ? new Reply("נשמר בקובץ: " + where) : Reply.fail("לא הצלחתי לשמור את הקובץ.");
        r.icon = where != null ? "note" : "error";
        r.speech = "";
        r.append = where != null;
        r.sep = "\n";
        act.core.post(r);
    }
}
