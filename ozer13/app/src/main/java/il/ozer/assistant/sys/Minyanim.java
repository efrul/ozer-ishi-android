package il.ozer.assistant.sys;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;

import java.util.ArrayList;
import java.util.List;

import il.ozer.assistant.core.Env;

/**
 * "מתי המניין הקרוב" - דרך הממשק של האפליקציה "מניינים קרובים" (content provider):
 * profiles = המיקומים השמורים; next?profile=&prayer=&count= = המניינים הבאים.
 */
public final class Minyanim {
    private Minyanim() {
    }

    public static final String PKG = "com.meir.minyanimkrovim";
    private static final String BASE = "content://com.meir.minyanimkrovim.query/";
    public static final String ACTION_NEXT = "com.meir.minyanimkrovim.action.NEXT_MINYAN";
    public static final String EXTRA_PROFILE = "com.meir.minyanimkrovim.extra.PROFILE";

    /** null = האפליקציה לא מותקנת, ישנה, או שגיאה. */
    static List<Env.Place> places(Context c) {
        try (Cursor cur = c.getContentResolver().query(Uri.parse(BASE + "profiles"), null, null, null, null)) {
            if (cur == null) return null;
            List<Env.Place> out = new ArrayList<>();
            while (cur.moveToNext()) {
                out.add(new Env.Place(num(cur, "slot"), str(cur, "label"), num(cur, "active") == 1));
            }
            return out;
        } catch (Throwable e) {
            Logs.w(c, "מניינים קרובים (מיקומים): " + e);
            return null;
        }
    }

    /** slot < 0 = המיקום הפעיל; prayer = shacharit / mincha / arvit או null. */
    static List<Env.Minyan> next(Context c, int slot, String prayer, int count) {
        Uri.Builder b = Uri.parse(BASE + "next").buildUpon().appendQueryParameter("count", String.valueOf(count));
        if (slot >= 0) b.appendQueryParameter("profile", String.valueOf(slot));
        if (prayer != null) b.appendQueryParameter("prayer", prayer);
        try (Cursor cur = c.getContentResolver().query(b.build(), null, null, null, null)) {
            if (cur == null) return null;
            List<Env.Minyan> out = new ArrayList<>();
            while (cur.moveToNext()) {
                String shul = str(cur, "shul"), area = str(cur, "area"), note = str(cur, "note");
                if (!area.isEmpty()) shul = shul.isEmpty() ? area : shul + ", " + area;
                if (!note.isEmpty()) shul = shul + " (" + note + ")";
                out.add(new Env.Minyan(str(cur, "prayer_label"), str(cur, "time"), str(cur, "day"), shul,
                        str(cur, "nusach"), num(cur, "minutes"), str(cur, "profile_label")));
            }
            return out;
        } catch (Throwable e) {
            Logs.w(c, "מניינים קרובים: " + e);
            return null;
        }
    }

    /** פתיחת האפליקציה במסך "המניין הקרוב" (slot < 0 = המיקום הפעיל). */
    public static Intent open(Context c, int slot) {
        Intent i = new Intent(ACTION_NEXT).setPackage(PKG).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (slot >= 0) i.putExtra(EXTRA_PROFILE, slot);
        if (i.resolveActivity(c.getPackageManager()) == null) i = c.getPackageManager().getLaunchIntentForPackage(PKG);
        return i;
    }

    private static String str(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        if (i < 0 || c.isNull(i)) return "";
        String s = c.getString(i);
        return s == null ? "" : s;
    }

    private static int num(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        return i < 0 || c.isNull(i) ? 0 : c.getInt(i);
    }
}
