package il.ozer.assistant.sys;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import il.ozer.assistant.BuildConfig;

/**
 * עדכון מתוך האפליקציה: הגרסה החדשה ביותר מבין ה-Releases של המאגר שהתגית שלהם מתחילה ב-ozer13-v,
 * הורדת ה-APK לתיקייה הפרטית ופתיחת מסך ההתקנה של המערכת. השימוש היחיד ברשת.
 */
public final class Updater {
    private Updater() {
    }

    public interface Progress {
        void at(int percent);
    }

    public static final class Release {
        public String tag, version, apk, notes;
        public long size;
    }

    static final long AUTO_EVERY = 12 * 3600 * 1000L, LATER_DAYS = 3 * 24 * 3600 * 1000L;

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setRequestProperty("Accept", "application/vnd.github+json");
        h.setRequestProperty("User-Agent", "ozer13-updater");
        h.setInstanceFollowRedirects(true);
        return h;
    }

    /** "v1.12" -> {1, 12}; גרסה לא מוכרת ("dev") -> null. */
    static int[] parse(String v) {
        if (v == null) return null;
        String s = v.replaceFirst("^ozer13-", "").replaceFirst("^v", "");
        String[] p = s.split("\\.");
        int[] out = new int[p.length];
        try {
            for (int i = 0; i < p.length; i++) out[i] = Integer.parseInt(p[i]);
        } catch (NumberFormatException e) {
            return null;
        }
        return out;
    }

    static boolean newer(String candidate, String current) {
        int[] a = parse(candidate), b = parse(current);
        if (a == null || b == null) return false;
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0, y = i < b.length ? b[i] : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    /**
     * איזה APK מתוך הקבצים של גרסה: באותו סוג כמו המותקן - הקל (שם שנגמר ב-"-lite.apk", בלי מודל ההכתבה)
     * כשהמודל לא ארוז באפליקציה, אחרת המלא. גרסה עם APK אחד (עד v1.0) - אותו APK. -1 = אין APK.
     */
    static int pickApk(List<String> names, boolean lite) {
        int any = -1;
        for (int i = 0; i < names.size(); i++) {
            String n = names.get(i);
            if (!n.endsWith(".apk")) continue;
            if (n.endsWith("-lite.apk") == lite) return i;
            if (any < 0) any = i;
        }
        return any;
    }

    /**
     * הגרסה החדשה ביותר שפורסמה, אם היא חדשה מהמותקנת; null אם אין. זורק שגיאה אם אין רשת.
     * lite = המודל לא ארוז באפליקציה (הגרסה הקלה) - ואז גם העדכון הוא הגרסה הקלה.
     */
    public static Release check(boolean lite) throws IOException {
        HttpURLConnection h = open("https://api.github.com/repos/" + BuildConfig.UPDATE_REPO + "/releases?per_page=40");
        try {
            if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
            JSONArray a = new JSONArray(read(h.getInputStream()));
            Release best = null;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String tag = o.optString("tag_name");
                if (o.optBoolean("draft") || o.optBoolean("prerelease") || !tag.startsWith(BuildConfig.TAG_PREFIX)) continue;
                String ver = "v" + tag.substring(BuildConfig.TAG_PREFIX.length());
                if (best != null && !newer(ver, best.version)) continue;
                JSONArray assets = o.optJSONArray("assets");
                if (assets == null) continue;
                List<String> names = new ArrayList<>();
                for (int k = 0; k < assets.length(); k++) names.add(assets.getJSONObject(k).optString("name"));
                int k = pickApk(names, lite);
                if (k < 0) continue;
                JSONObject as = assets.getJSONObject(k);
                Release r = new Release();
                r.tag = tag;
                r.version = ver;
                r.apk = as.optString("browser_download_url");
                r.size = as.optLong("size");
                r.notes = o.optString("body");
                best = r;
            }
            return best != null && newer(best.version, BuildConfig.VERSION_NAME) ? best : null;
        } catch (org.json.JSONException e) {
            throw new IOException(e.getMessage());
        } finally {
            h.disconnect();
        }
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) bo.write(b, 0, n);
        in.close();
        return bo.toString(StandardCharsets.UTF_8.name());
    }

    public static File download(Context c, Release r, Progress p) throws IOException {
        File dir = c.getExternalFilesDir("update");
        if (dir == null) throw new IOException("אין מקום לשמירה");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File out = new File(dir, "ozer13-" + r.version + ".apk"), tmp = new File(dir, "download.tmp");
        HttpURLConnection h = open(r.apk);
        h.setRequestProperty("Accept", "application/octet-stream");
        try (InputStream in = h.getInputStream(); FileOutputStream fo = new FileOutputStream(tmp)) {
            long total = h.getContentLengthLong() > 0 ? h.getContentLengthLong() : r.size, got = 0;
            byte[] b = new byte[65536];
            int n, last = -1;
            while ((n = in.read(b)) > 0) {
                fo.write(b, 0, n);
                got += n;
                int pct = total > 0 ? (int) (got * 100 / total) : -1;
                if (pct != last && p != null) p.at(pct);
                last = pct;
            }
        } finally {
            h.disconnect();
        }
        //noinspection ResultOfMethodCallIgnored
        out.delete();
        if (!tmp.renameTo(out)) throw new IOException("שמירת הקובץ נכשלה");
        return out;
    }

    public static Intent install(Context c, File apk) {
        Uri u = FileProvider.getUriForFile(c, c.getPackageName() + ".files", apk);
        return new Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** האם הגיע הזמן לבדיקה אוטומטית. */
    public static boolean due(Context c) {
        if (!Prefs.on(c, Prefs.UPDATE_AUTO, true) || parse(BuildConfig.VERSION_NAME) == null) return false;
        return System.currentTimeMillis() - Prefs.lng(c, Prefs.UPDATE_LAST, 0) > AUTO_EVERY;
    }

    public static void checked(Context c) {
        Prefs.put(c, Prefs.UPDATE_LAST, String.valueOf(System.currentTimeMillis()));
    }

    /** "אחר כך": אותה גרסה לא תוצע אוטומטית 3 ימים. */
    public static void later(Context c, Release r) {
        Prefs.put(c, Prefs.UPDATE_SKIP, r.version + "|" + (System.currentTimeMillis() + LATER_DAYS));
    }

    public static boolean skipped(Context c, Release r) {
        String s = Prefs.get(c, Prefs.UPDATE_SKIP, "");
        int bar = s.indexOf('|');
        if (bar < 0 || !s.substring(0, bar).equals(r.version)) return false;
        try {
            return System.currentTimeMillis() < Long.parseLong(s.substring(bar + 1));
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
