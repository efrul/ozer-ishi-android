package il.ozer.assistant.sys;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** יומן פנימי (files/log.txt, עד כ-200KB) - לבירור תקלות. לא נשלח לשום מקום. */
public final class Logs {
    private Logs() {
    }

    private static final String TAG = "Ozer";
    private static final long MAX = 200 * 1024;

    public static synchronized void w(Context c, String msg) {
        Log.i(TAG, msg);
        if (c == null) return;
        try {
            File f = new File(c.getApplicationContext().getFilesDir(), "log.txt");
            if (f.length() > MAX) {
                File old = new File(f.getParentFile(), "log.old.txt");
                //noinspection ResultOfMethodCallIgnored
                old.delete();
                //noinspection ResultOfMethodCallIgnored
                f.renameTo(old);
            }
            String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date()) + " " + msg + "\n";
            try (FileOutputStream out = new FileOutputStream(f, true)) {
                out.write(line.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }
}
