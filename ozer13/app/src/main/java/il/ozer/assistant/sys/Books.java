package il.ozer.assistant.sys;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;

import il.ozer.assistant.core.Env;
import il.ozer.assistant.zim.ZimFile;

/**
 * ספרים בלי אינטרנט (קובצי ZIM: ויקיפדיה, ויקימילון...) שהמשתמש בחר דרך בורר הקבצים של המערכת.
 * ההרשאה לקובץ נשמרת לתמיד; הקובץ נפתח פעם אחת ונשאר פתוח (קריאה אקראית, בלי להעתיק אותו).
 */
public final class Books {
    private Books() {
    }

    private static List<Env.Book> open;
    private static String openKey;

    public static List<Uri> uris(Context c) {
        List<Uri> out = new ArrayList<>();
        for (String s : Prefs.get(c, Prefs.BOOKS, "").split("\n")) if (!s.trim().isEmpty()) out.add(Uri.parse(s.trim()));
        return out;
    }

    /** הוספת קובץ שנבחר (ACTION_OPEN_DOCUMENT). null = נוסף; אחרת הודעת שגיאה. */
    public static synchronized String add(Context c, Uri uri) {
        try {
            c.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
        }
        String err = null;
        try (ParcelFileDescriptor pfd = c.getContentResolver().openFileDescriptor(uri, "r")) {
            if (pfd == null) return "לא הצלחתי לפתוח את הקובץ";
            FileInputStream in = new FileInputStream(pfd.getFileDescriptor());
            ZimFile z = new ZimFile(in.getChannel(), pfd.getStatSize(), in);
            z.close();
        } catch (Throwable e) {
            err = "זה לא קובץ ZIM תקין (" + e.getMessage() + ")";
        }
        if (err != null) return err;
        List<Uri> l = uris(c);
        if (!l.contains(uri)) l.add(uri);
        save(c, l);
        return null;
    }

    public static synchronized void remove(Context c, Uri uri) {
        List<Uri> l = uris(c);
        l.remove(uri);
        save(c, l);
        try {
            c.getContentResolver().releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
        }
    }

    private static void save(Context c, List<Uri> l) {
        StringBuilder sb = new StringBuilder();
        for (Uri u : l) sb.append(u).append('\n');
        Prefs.put(c, Prefs.BOOKS, sb.toString());
        closeAll();
    }

    /** שם הקובץ כפי שבורר הקבצים מציג אותו. */
    public static String name(Context c, Uri uri) {
        try (Cursor cur = c.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst() && !cur.isNull(0)) return cur.getString(0);
        } catch (Throwable ignored) {
        }
        String p = uri.getLastPathSegment();
        return p == null ? "ZIM" : p.substring(p.lastIndexOf('/') + 1);
    }

    /** הספרים הפתוחים (נפתחים בפעם הראשונה שצריך). */
    public static synchronized List<Env.Book> books(Context c) {
        String key = Prefs.get(c, Prefs.BOOKS, "");
        if (open != null && key.equals(openKey)) return open;
        closeAll();
        List<Env.Book> l = new ArrayList<>();
        ContentResolver cr = c.getContentResolver();
        for (Uri u : uris(c)) {
            try {
                ParcelFileDescriptor pfd = cr.openFileDescriptor(u, "r");
                if (pfd == null) continue;
                FileInputStream in = new FileInputStream(pfd.getFileDescriptor());
                ZimFile z = new ZimFile(in.getChannel(), pfd.getStatSize(), () -> {
                    in.close();
                    pfd.close();
                });
                String title = z.metadata("Title");
                l.add(new Env.Book(name(c, u) + (title != null ? " " + title : ""), z));
            } catch (Throwable e) {
                Logs.w(c, "ספר: " + u + ": " + e);
            }
        }
        open = l;
        openKey = key;
        return l;
    }

    public static synchronized void closeAll() {
        if (open != null) {
            for (Env.Book b : open) {
                try {
                    b.zim.close();
                } catch (Throwable ignored) {
                }
            }
        }
        open = null;
        openKey = null;
    }
}
