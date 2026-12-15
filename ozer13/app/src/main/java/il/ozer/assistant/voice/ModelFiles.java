package il.ozer.assistant.voice;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * מודל ההכתבה מקובץ, לגרסה הקלה שבה הוא לא ארוז: חילוץ ארבעת הקבצים מ-zip לתיקייה, ובדיקה שהם שלמים.
 * Java טהור, בלי אנדרואיד (נבדק ב-JVM). הנתיבים שבתוך ה-zip לא משמשים לכתיבה: רק ארבעת השמות הידועים,
 * מכל תיקייה שבתוכו, נכתבים לתוך התיקייה שקיבלנו - ושאר הקבצים לא נכתבים בכלל.
 */
public final class ModelFiles {
    private ModelFiles() {
    }

    public static final String TOKENS = "tokens.txt";
    /** הקבצים שהמנוע צריך. */
    static final String[] NAMES = {Zipformer.ENCODER, Zipformer.DECODER, Zipformer.JOINER, TOKENS};
    /** גודל מינימלי ומקסימלי לכל קובץ, בבתים (המודל הנוכחי: 70MB, 1MB, 0.8MB ו-17KB). */
    private static final long[] MIN = {1_000_000, 100_000, 100_000, 1_000};
    private static final long[] MAX = {400L << 20, 50L << 20, 50L << 20, 2L << 20};

    /** האם בתיקייה יש את כל ארבעת הקבצים, בגודל סביר. */
    public static boolean complete(File dir) {
        for (int i = 0; i < NAMES.length; i++) {
            long n = new File(dir, NAMES[i]).length();   // 0 כשהקובץ חסר
            if (n < MIN[i] || n > MAX[i]) return false;
        }
        return true;
    }

    /**
     * מחלץ מה-zip את ארבעת הקבצים לתוך dir (שנוצרת אם צריך). null = הצליח; אחרת - הסבר קצר למשתמש.
     * קובץ פגום או קטוע זורק IOException. לא סוגר את in.
     */
    public static String extract(InputStream in, File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("mkdir " + dir);
        boolean[] got = new boolean[NAMES.length];
        boolean any = false;
        ZipInputStream zip = new ZipInputStream(in);
        byte[] buf = new byte[65536];
        ZipEntry e;
        while ((e = zip.getNextEntry()) != null) {
            any = true;
            if (e.isDirectory()) continue;
            int i = index(base(e.getName()));
            if (i < 0) continue;
            if (got[i]) return "בקובץ יש פעמיים את " + NAMES[i];
            long total = 0;
            try (OutputStream out = new FileOutputStream(new File(dir, NAMES[i]))) {
                int n;
                while ((n = zip.read(buf)) > 0) {
                    total += n;
                    if (total > MAX[i]) return NAMES[i] + " גדול מדי";
                    out.write(buf, 0, n);
                }
            }
            if (total < MIN[i]) return NAMES[i] + " קטן מדי - כנראה שהקובץ לא הורד עד הסוף";
            got[i] = true;
        }
        if (!any) return "זה לא קובץ zip";
        List<String> missing = new ArrayList<>();
        for (int i = 0; i < NAMES.length; i++) if (!got[i]) missing.add(NAMES[i]);
        return missing.isEmpty() ? null : "חסר בקובץ: " + String.join(", ", missing);
    }

    /** שם הקובץ בלי התיקיות שלפניו (גם עם '\' של Windows). */
    static String base(String name) {
        return name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
    }

    private static int index(String name) {
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equals(name)) return i;
        return -1;
    }

    /** מחיקת תיקייה שטוחה (כמו תיקיית המודל) עם הקבצים שבתוכה. */
    public static void delete(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
        //noinspection ResultOfMethodCallIgnored
        dir.delete();
    }
}
