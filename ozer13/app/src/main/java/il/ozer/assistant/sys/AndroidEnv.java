package il.ozer.assistant.sys;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.CalendarContract;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.util.AtomicFile;
import android.view.KeyEvent;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import il.ozer.assistant.core.Env;
import il.ozer.assistant.core.NavApps;
import il.ozer.assistant.core.Tools;

/** המימוש של {@link Env} באנדרואיד: כל מה שהבינה צריכה מהטלפון. רץ בתהליכון של הבינה (לא בתהליכון הראשי). */
public final class AndroidEnv implements Env {
    private final Context c;
    private List<Contact> contactCache;
    private long contactAt;
    private List<App> appCache;
    private long appAt;
    private final Map<String, String> nameByNumber = new HashMap<>();

    public AndroidEnv(Context context) {
        c = context.getApplicationContext();
    }

    // ---------- הרשאות ----------

    /** הרשאות האנדרואיד שמאחורי מפתח של הבינה. הראשונה קובעת אם יש גישה; כולן מתבקשות יחד. */
    public static String[] permissions(String key) {
        switch (key) {
            case CONTACTS:
                return new String[]{Manifest.permission.READ_CONTACTS};
            case PHONE:
                return new String[]{Manifest.permission.CALL_PHONE};
            case CALLLOG:
                return new String[]{Manifest.permission.READ_CALL_LOG};
            case SMS:
                return new String[]{Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS};
            case CALENDAR:
                return new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR};
            case LOCATION:
                return new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
            case MIC:
                return new String[]{Manifest.permission.RECORD_AUDIO};
            case NOTIFY:
                return Build.VERSION.SDK_INT >= 33 ? new String[]{Manifest.permission.POST_NOTIFICATIONS} : new String[0];
            default:
                return new String[0];
        }
    }

    public static boolean granted(Context c, String key) {
        String[] p = permissions(key);
        if (LOCATION.equals(key)) return has(c, p[0]) || has(c, p[1]);
        return p.length == 0 || has(c, p[0]);
    }

    static boolean has(Context c, String perm) {
        return ContextCompat.checkSelfPermission(c, perm) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public boolean granted(String perm) {
        return granted(c, perm);
    }

    // ---------- זמן, קבצים, הגדרות ----------

    @Override
    public Calendar now() {
        return Calendar.getInstance();
    }

    @Override
    public long elapsed() {
        return SystemClock.elapsedRealtime();
    }

    private File file(String name) {
        return new File(c.getFilesDir(), new File(name).getName());
    }

    @Override
    public String read(String name) {
        File f = file(name);
        if (!f.exists()) return null;
        try {
            return new String(new AtomicFile(f).readFully(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log("קריאה נכשלה: " + name + ": " + e);
            return null;
        }
    }

    @Override
    public void write(String name, String text) {
        AtomicFile af = new AtomicFile(file(name));
        FileOutputStream out = null;
        try {
            out = af.startWrite();
            out.write((text == null ? "" : text).getBytes(StandardCharsets.UTF_8));
            af.finishWrite(out);
        } catch (IOException e) {
            if (out != null) af.failWrite(out);
            log("כתיבה נכשלה: " + name + ": " + e);
        }
    }

    @Override
    public String pref(String key, String def) {
        return Prefs.get(c, key, def);
    }

    @Override
    public void setPref(String key, String value) {
        Prefs.put(c, key, value);
    }

    @Override
    public void log(String msg) {
        Diag.note(msg);
        Logs.w(c, msg);
    }

    // ---------- אנשים ----------

    @Override
    public synchronized List<Contact> contacts() {
        if (!granted(CONTACTS)) return new ArrayList<>();
        long now = SystemClock.elapsedRealtime();
        if (contactCache != null && now - contactAt < 30000) return contactCache;
        LinkedHashMap<String, Contact> byName = new LinkedHashMap<>();
        try (Cursor cur = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER},
                null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)) {
            while (cur != null && cur.moveToNext()) {
                String name = cur.getString(0), num = cur.getString(1);
                if (name == null || num == null) continue;
                Contact ct = byName.get(name);
                if (ct == null) byName.put(name, ct = new Contact(name));
                if (!ct.numbers.contains(num)) ct.numbers.add(num);
            }
        } catch (Throwable e) {
            log("אנשי קשר: " + e);
        }
        contactCache = new ArrayList<>(byName.values());
        contactAt = now;
        return contactCache;
    }

    /** השם של מספר לפי אנשי הקשר, או null. */
    private String nameOf(String number) {
        if (number == null || number.isEmpty() || !granted(CONTACTS)) return null;
        if (nameByNumber.containsKey(number)) return nameByNumber.get(number);
        String name = null;
        Uri u = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        try (Cursor cur = c.getContentResolver().query(u, new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) name = cur.getString(0);
        } catch (Throwable ignored) {
        }
        nameByNumber.put(number, name);
        return name;
    }

    @Override
    public List<Call> calls(int max) {
        List<Call> out = new ArrayList<>();
        if (!granted(CALLLOG)) return out;
        try (Cursor cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI,
                new String[]{CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE},
                null, null, CallLog.Calls.DATE + " DESC")) {
            while (cur != null && cur.moveToNext() && out.size() < max) {
                String num = cur.getString(1), name = cur.getString(0);
                if (name == null || name.isEmpty()) name = nameOf(num);
                out.add(new Call(name, num, cur.getInt(2), cur.getLong(3)));
            }
        } catch (Throwable e) {
            log("יומן שיחות: " + e);
        }
        return out;
    }

    @Override
    public List<Sms> messages(boolean unreadOnly, int max) {
        List<Sms> out = new ArrayList<>();
        if (!granted(SMS)) return out;
        try (Cursor cur = c.getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI,
                new String[]{Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.READ},
                unreadOnly ? Telephony.Sms.READ + "=0" : null, null, Telephony.Sms.DATE + " DESC")) {
            while (cur != null && cur.moveToNext() && out.size() < max) {
                String num = cur.getString(0);
                out.add(new Sms(nameOf(num), num, cur.getString(1), cur.getLong(2), cur.getInt(3) != 0));
            }
        } catch (Throwable e) {
            log("הודעות: " + e);
        }
        return out;
    }

    @Override
    public boolean canSms() {
        return telephony() && has(c, Manifest.permission.SEND_SMS);
    }

    @Override
    public String sendSms(String number, String text) {
        try {
            SmsManager sm = Build.VERSION.SDK_INT >= 31 ? c.getSystemService(SmsManager.class) : SmsManager.getDefault();
            if (sm == null) return "אין אפשרות לשלוח הודעות במכשיר הזה";
            ArrayList<String> parts = sm.divideMessage(text);
            if (parts.size() > 1) sm.sendMultipartTextMessage(number, null, parts, null, null);
            else sm.sendTextMessage(number, null, text, null, null);
            return null;
        } catch (Throwable e) {
            log("SMS: " + e);
            return e.getMessage() != null ? e.getMessage() : "שגיאה";
        }
    }

    // ---------- יומן ותזכורות ----------

    @Override
    public List<CalEvent> events(long from, long to) {
        if (!granted(CALENDAR)) return null;
        List<CalEvent> out = new ArrayList<>();
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, from);
        ContentUris.appendId(b, to);
        try (Cursor cur = c.getContentResolver().query(b.build(), new String[]{CalendarContract.Instances.TITLE,
                        CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY},
                null, null, CalendarContract.Instances.BEGIN + " ASC")) {
            while (cur != null && cur.moveToNext()) {
                String title = cur.getString(0);
                out.add(new CalEvent(title == null ? "(בלי כותרת)" : title, cur.getLong(1), cur.getLong(2), cur.getInt(3) != 0));
            }
        } catch (Throwable e) {
            log("יומן: " + e);
            return null;
        }
        return out;
    }

    @Override
    public void schedule(int id, long at, String text) {
        Alarms.set(c, id, at);
    }

    @Override
    public void unschedule(int id) {
        Alarms.cancel(c, id);
    }

    // ---------- מכשיר ----------

    @Override
    public int[] battery() {
        BatteryManager bm = c.getSystemService(BatteryManager.class);
        if (bm == null) return null;
        int pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        if (pct < 0 || pct > 100) return null;
        return new int[]{pct, bm.isCharging() ? 1 : 0};
    }

    @Override
    public String torch(boolean on) {
        try {
            CameraManager cm = c.getSystemService(CameraManager.class);
            if (cm == null) return "אין פנס במכשיר";
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(flash)) {
                    cm.setTorchMode(id, on);
                    return null;
                }
            }
            return "אין פנס במכשיר";
        } catch (Throwable e) {
            log("פנס: " + e);
            return "הפנס תפוס כרגע (אולי המצלמה פתוחה)";
        }
    }

    private AudioManager audio() {
        return c.getSystemService(AudioManager.class);
    }

    private NotificationManager nm() {
        return c.getSystemService(NotificationManager.class);
    }

    @Override
    public String ringer(int mode) {
        AudioManager am = audio();
        if (am == null) return "לא זמין";
        if (mode != 2 && !dndAccess() && mode == 0) return "dnd";
        try {
            am.setRingerMode(mode == 0 ? AudioManager.RINGER_MODE_SILENT : mode == 1 ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL);
            return null;
        } catch (SecurityException e) {
            return "dnd";
        } catch (Throwable e) {
            return "לא הצלחתי לשנות את מצב הצלצול";
        }
    }

    private static int stream(String s) {
        if ("ring".equals(s)) return AudioManager.STREAM_RING;
        if ("alarm".equals(s)) return AudioManager.STREAM_ALARM;
        if ("notification".equals(s)) return AudioManager.STREAM_NOTIFICATION;
        if ("call".equals(s)) return AudioManager.STREAM_VOICE_CALL;
        return AudioManager.STREAM_MUSIC;
    }

    private static int pct(AudioManager am, int s) {
        int max = am.getStreamMaxVolume(s);
        return max <= 0 ? -1 : Math.round(100f * am.getStreamVolume(s) / max);
    }

    @Override
    public int volume(String stream, int dir) {
        AudioManager am = audio();
        if (am == null) return -1;
        int s = stream(stream);
        try {
            if (dir == 1) am.adjustStreamVolume(s, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
            else if (dir == -1) am.adjustStreamVolume(s, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            else if (dir == 2) am.setStreamVolume(s, am.getStreamMaxVolume(s), AudioManager.FLAG_SHOW_UI);
            else if (dir == -2) am.adjustStreamVolume(s, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI);
            return pct(am, s);
        } catch (Throwable e) {
            log("עוצמה: " + e);
            return -1;
        }
    }

    @Override
    public int setVolume(String stream, int pct) {
        AudioManager am = audio();
        if (am == null) return -1;
        int s = stream(stream);
        try {
            int max = am.getStreamMaxVolume(s);
            am.setStreamVolume(s, Math.max(0, Math.min(max, Math.round(max * pct / 100f))), AudioManager.FLAG_SHOW_UI);
            return pct(am, s);
        } catch (Throwable e) {
            log("עוצמה: " + e);
            return -1;
        }
    }

    @Override
    public boolean dndAccess() {
        NotificationManager n = nm();
        return n != null && n.isNotificationPolicyAccessGranted();
    }

    @Override
    public boolean dndOn() {
        NotificationManager n = nm();
        if (n == null) return false;
        int f = n.getCurrentInterruptionFilter();
        return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
    }

    @Override
    public String dnd(boolean on) {
        if (!dndAccess()) return "access";
        try {
            nm().setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL);
            return null;
        } catch (Throwable e) {
            return "לא הצלחתי לשנות את \"נא לא להפריע\"";
        }
    }

    @Override
    public int brightness(int pct) {
        ContentResolver cr = c.getContentResolver();
        try {
            if (pct < 0) {
                int v = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, -1);
                return v < 0 ? -1 : Math.round(v * 100f / 255);
            }
            if (!Settings.System.canWrite(c)) return -2;
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Math.max(1, Math.min(255, Math.round(pct * 255f / 100))));
            return pct;
        } catch (Throwable e) {
            log("בהירות: " + e);
            return -1;
        }
    }

    @Override
    public long[] storage() {
        try {
            StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
            return new long[]{fs.getAvailableBytes(), fs.getTotalBytes()};
        } catch (Throwable e) {
            return null;
        }
    }

    @Override
    public String wifi() {
        try {
            WifiManager wm = c.getSystemService(WifiManager.class);
            if (wm == null) return null;
            if (!wm.isWifiEnabled()) return "off";
            ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
            NetworkCapabilities nc = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "connected:" : "on";
        } catch (Throwable e) {
            return null;
        }
    }

    @Override
    public String bluetooth() {
        try {
            BluetoothManager bm = c.getSystemService(BluetoothManager.class);
            BluetoothAdapter a = bm == null ? null : bm.getAdapter();
            if (a == null) return null;
            return a.isEnabled() ? "on" : "off";
        } catch (Throwable e) {
            return null;
        }
    }

    @Override
    public synchronized List<App> apps() {
        long now = SystemClock.elapsedRealtime();
        if (appCache != null && now - appAt < 120000) return appCache;
        List<App> out = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        try {
            for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(c.getPackageName())) continue;
                out.add(new App(String.valueOf(ri.loadLabel(pm)), pkg));
            }
        } catch (Throwable e) {
            log("אפליקציות: " + e);
        }
        appCache = out;
        appAt = now;
        return out;
    }

    @Override
    public List<App> navApps() {
        return navApps(c);
    }

    /** אפליקציות שמקבלות יעד: כל מי שמטפל ב-geo:, ועוד Moovit (שלא בהכרח מטפלת בו). */
    public static List<App> navApps(Context c) {
        PackageManager pm = c.getPackageManager();
        LinkedHashMap<String, App> out = new LinkedHashMap<>();
        try {
            Intent geo = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=x"));
            for (ResolveInfo ri : pm.queryIntentActivities(geo, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(c.getPackageName()) || out.containsKey(pkg)) continue;
                out.put(pkg, new App(String.valueOf(ri.activityInfo.applicationInfo.loadLabel(pm)), pkg));
            }
        } catch (Throwable ignored) {
        }
        for (String pkg : new String[]{NavApps.MOOVIT, NavApps.MOOVIDOS, NavApps.WAZE, NavApps.GOOGLE}) {
            if (out.containsKey(pkg)) continue;
            try {
                if (pm.getLaunchIntentForPackage(pkg) != null) {
                    out.put(pkg, new App(String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))), pkg));
                }
            } catch (Throwable ignored) {
            }
        }
        return new ArrayList<>(out.values());
    }

    @Override
    public double[] lastLocation() {
        if (!granted(LOCATION)) return null;
        LocationManager lm = c.getSystemService(LocationManager.class);
        if (lm == null) return null;
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException e) {
            return null;
        }
        return best == null ? null : new double[]{best.getLatitude(), best.getLongitude(), best.getAccuracy(), best.getTime()};
    }

    @Override
    public String clipboard() {
        // אנדרואיד 10+ מרשה לקרוא את הלוח רק כשהחלון שלנו בפוקוס - הבקשה באה מהמסך, אז בדרך כלל זה המצב.
        // קוראים רק לפי בקשה: אנדרואיד 12+ מציג הודעה "הודבק מהלוח" בכל קריאה.
        try {
            android.content.ClipboardManager cm = c.getSystemService(android.content.ClipboardManager.class);
            android.content.ClipData d = cm == null ? null : cm.getPrimaryClip();
            if (d != null && d.getItemCount() > 0) {
                CharSequence t = d.getItemAt(0).coerceToText(c);
                if (t != null && t.toString().trim().length() > 0) return t.toString();
            }
        } catch (Throwable ignored) {
        }
        return Core.clip;
    }

    // ---------- מדיה, התראות, מסך ----------

    private MediaController activeMedia() {
        if (!notifAccess()) return null;
        try {
            MediaSessionManager msm = c.getSystemService(MediaSessionManager.class);
            List<MediaController> l = msm.getActiveSessions(new ComponentName(c, NotifyListener.class));
            MediaController any = null;
            for (MediaController mc : l) {
                PlaybackState st = mc.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) return mc;
                if (any == null) any = mc;
            }
            return any;
        } catch (Throwable e) {
            return null;
        }
    }

    @Override
    public String media(String cmd) {
        MediaController mc = activeMedia();
        if (mc != null) {
            MediaController.TransportControls tc = mc.getTransportControls();
            switch (cmd) {
                case "play": tc.play(); return null;
                case "pause": tc.pause(); return null;
                case "next": tc.skipToNext(); return null;
                case "prev": tc.skipToPrevious(); return null;
                case "stop": tc.stop(); return null;
                default:
                    PlaybackState st = mc.getPlaybackState();
                    if (st != null && st.getState() == PlaybackState.STATE_PLAYING) tc.pause();
                    else tc.play();
                    return null;
            }
        }
        // בלי גישה להתראות: מקשי מדיה (מגיעים לנגן האחרון שפעל)
        AudioManager am = audio();
        if (am == null) return "access";
        int code;
        switch (cmd) {
            case "play": code = KeyEvent.KEYCODE_MEDIA_PLAY; break;
            case "pause": code = KeyEvent.KEYCODE_MEDIA_PAUSE; break;
            case "next": code = KeyEvent.KEYCODE_MEDIA_NEXT; break;
            case "prev": code = KeyEvent.KEYCODE_MEDIA_PREVIOUS; break;
            case "stop": code = KeyEvent.KEYCODE_MEDIA_STOP; break;
            default: code = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        }
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        return null;
    }

    @Override
    public String nowPlaying() {
        MediaController mc = activeMedia();
        if (mc == null) return null;
        PlaybackState st = mc.getPlaybackState();
        if (st == null || st.getState() != PlaybackState.STATE_PLAYING) return null;
        MediaMetadata md = mc.getMetadata();
        String title = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_TITLE);
        String artist = md == null ? null : md.getString(MediaMetadata.METADATA_KEY_ARTIST);
        String app = label(mc.getPackageName());
        StringBuilder sb = new StringBuilder();
        if (title != null) sb.append(title);
        if (artist != null && !artist.isEmpty()) sb.append(sb.length() > 0 ? " - " : "").append(artist);
        if (app != null) sb.append(sb.length() > 0 ? " (" + app + ")" : app);
        return sb.length() == 0 ? null : sb.toString();
    }

    String label(String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Throwable e) {
            return null;
        }
    }

    @Override
    public boolean notifAccess() {
        return NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.getPackageName());
    }

    @Override
    public List<Notif> notifications() {
        return NotifyListener.snapshot(c);
    }

    @Override
    public String replyNotif(String key, String text) {
        return NotifyListener.reply(c, key, text);
    }

    @Override
    public boolean screenService() {
        return KeyService.running();
    }

    @Override
    public String global(String action) {
        return KeyService.global(action);
    }

    @Override
    public String screenText() {
        return KeyService.screenText();
    }

    // ---------- ספרים, מניינים, מאקרו ----------

    @Override
    public List<Book> books() {
        return Books.books(c);
    }

    @Override
    public List<Place> minyanPlaces() {
        return Minyanim.places(c);
    }

    @Override
    public List<Minyan> nextMinyans(int slot, String prayer, int count) {
        return Minyanim.next(c, slot, prayer, count);
    }

    @Override
    public boolean minyanApp() {
        return installed(Minyanim.PKG);
    }

    @Override
    public boolean macroApp() {
        return installed(Macro.PKG);
    }

    @Override
    public String sendMacro(String name, String text, String replyId) {
        return Macro.send(c, name, text, replyId);
    }

    /** אפליקציה שמפרסמת כרטיסי כלים: receiver עם הפעולה הזו ו-meta-data בשם {@link #TOOLS_META} -> @raw/קובץ JSON. */
    public static final String TOOLS_ACTION = "il.ozer.assistant.TOOLS", TOOLS_META = "il.ozer.assistant.tools";
    private static final Object toolsLock = new Object();
    private static List<String[]> toolsCache;
    private static long toolsAt;

    @Override
    public List<String[]> appTools() {
        synchronized (toolsLock) {
            long now = SystemClock.elapsedRealtime();
            if (toolsCache != null && now - toolsAt < 30000) return toolsCache;
            List<String[]> out = new ArrayList<>();
            PackageManager pm = c.getPackageManager();
            List<ResolveInfo> found;
            try {
                found = pm.queryBroadcastReceivers(new Intent(TOOLS_ACTION), PackageManager.GET_META_DATA);
            } catch (RuntimeException e) {
                found = new ArrayList<>();
            }
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (ResolveInfo ri : found) {
                android.content.pm.ActivityInfo ai = ri.activityInfo;
                if (ai == null || ai.metaData == null || ai.packageName.equals(c.getPackageName()) || !seen.add(ai.packageName)) continue;
                int res = ai.metaData.getInt(TOOLS_META, 0);
                if (res == 0) continue;
                try (java.io.InputStream in = pm.getResourcesForApplication(ai.applicationInfo).openRawResource(res)) {
                    java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = in.read(b)) > 0 && buf.size() <= Tools.MAX_CHARS * 3) buf.write(b, 0, n);
                    String label = String.valueOf(ai.applicationInfo.loadLabel(pm));
                    out.add(new String[]{ai.packageName, label, new String(buf.toByteArray(), StandardCharsets.UTF_8)});
                } catch (Exception e) {
                    log("כלים מ-" + ai.packageName + ": " + e);
                }
            }
            toolsCache = out;
            toolsAt = now;
            return out;
        }
    }

    @Override
    public boolean moovidosApp() {
        return MoovidosBridge.available(c);
    }

    @Override
    public String moovidos(String query) {
        return MoovidosBridge.query(c, query);
    }

    /** מודל ההבנה ({@link LlmModel}): עד שנייה וחצי (מה שהוא מוסיף לבקשה שלא הובנה); עד שהוא נטען - אין תשובה. */
    @Override
    public String llm(String text) {
        return LlmModel.ask(c, text, 1500);
    }

    boolean installed(String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @Override
    public boolean camera() {
        return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
    }

    @Override
    public String lastPhoto() {
        return Prefs.get(c, Prefs.LAST_PHOTO, null);
    }

    @Override
    public void applyNight() {
        Night.apply(c);
    }

    @Override
    public boolean telephony() {
        return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY);
    }

    @Override
    public List<String[]> memos() {
        return Recorder.list(c);
    }

    // ---------- תזמון ----------

    /** שעונים של תזכורות (AlarmManager), גם אחרי הפעלה מחדש של הטלפון (BootReceiver). */
    public static final class Alarms {
        private Alarms() {
        }

        static PendingIntent intent(Context c, int id) {
            Intent i = new Intent(c, AlarmReceiver.class).setAction(AlarmReceiver.REMIND)
                    .setData(Uri.parse("ozer://reminder/" + id)).putExtra(AlarmReceiver.EXTRA_ID, id);
            return PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }

        public static void set(Context c, int id, long at) {
            AlarmManager am = c.getSystemService(AlarmManager.class);
            if (am == null) return;
            PendingIntent pi = intent(c, id);
            try {
                if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                } else {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                }
            } catch (SecurityException e) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        }

        public static void cancel(Context c, int id) {
            AlarmManager am = c.getSystemService(AlarmManager.class);
            if (am != null) am.cancel(intent(c, id));
        }
    }
}
