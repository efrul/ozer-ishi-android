package il.ozer.assistant.sys;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** הקלטות קוליות (תזכירים): הקלטה בזמן שהעוזר פתוח, רשימה והשמעה. הקבצים בתיקייה הפרטית של האפליקציה. */
public final class Recorder {
    private Recorder() {
    }

    private static MediaRecorder rec;
    private static File current;
    private static long startedAt;
    private static MediaPlayer player;

    static File dir(Context c) {
        File d = new File(c.getExternalFilesDir("media"), "memos");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    public static synchronized boolean recording() {
        return rec != null;
    }

    public static synchronized long startedAt() {
        return startedAt;
    }

    /** null = התחיל; אחרת הודעה. */
    public static synchronized String start(Context c) {
        if (rec != null) return null;
        stopPlay();
        File f = new File(dir(c), "memo_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(new Date()) + ".m4a");
        MediaRecorder r = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(c) : new MediaRecorder();
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            r.setAudioChannels(1);
            r.setAudioSamplingRate(32000);
            r.setAudioEncodingBitRate(64000);
            r.setMaxDuration(60 * 60 * 1000);
            r.setOutputFile(f.getAbsolutePath());
            r.prepare();
            r.start();
        } catch (Throwable e) {
            r.release();
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            Logs.w(c, "הקלטה: " + e);
            return "לא הצלחתי להתחיל להקליט (אולי המיקרופון תפוס)";
        }
        rec = r;
        current = f;
        startedAt = System.currentTimeMillis();
        return null;
    }

    /** הקובץ שהוקלט, או null. */
    public static synchronized File stop() {
        if (rec == null) return null;
        File f = current;
        try {
            rec.stop();
        } catch (Throwable e) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            f = null;
        }
        rec.release();
        rec = null;
        current = null;
        return f;
    }

    /** חדש קודם: {שם להצגה, נתיב, משך בשניות}. */
    static List<String[]> list(Context c) {
        File[] fs = dir(c).listFiles((d, n) -> n.endsWith(".m4a"));
        List<String[]> out = new ArrayList<>();
        if (fs == null) return out;
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        SimpleDateFormat fmt = new SimpleDateFormat("d.M HH:mm", Locale.ROOT);
        for (File f : fs) {
            if (out.size() >= 30) break;
            if (current != null && f.equals(current)) continue;
            out.add(new String[]{"הקלטה " + fmt.format(new Date(f.lastModified())), f.getAbsolutePath(), String.valueOf(seconds(f))});
        }
        return out;
    }

    private static int seconds(File f) {
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
            m.setDataSource(f.getAbsolutePath());
            String d = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return d == null ? 0 : (int) (Long.parseLong(d) / 1000);
        } catch (Throwable e) {
            return 0;
        } finally {
            try {
                m.release();
            } catch (Throwable ignored) {
            }
        }
    }

    /** null = מנגן; אחרת הודעה. */
    public static synchronized String play(Context c, String path) {
        stopPlay();
        File f = new File(path);
        if (!f.exists()) return "ההקלטה לא נמצאה";
        MediaPlayer p = new MediaPlayer();
        try {
            p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            p.setDataSource(f.getAbsolutePath());
            p.setOnCompletionListener(mp -> stopPlay());
            p.prepare();
            p.start();
        } catch (Throwable e) {
            p.release();
            return "לא הצלחתי להשמיע את ההקלטה";
        }
        player = p;
        return null;
    }

    public static synchronized void stopPlay() {
        if (player == null) return;
        try {
            player.stop();
        } catch (Throwable ignored) {
        }
        player.release();
        player = null;
    }

    public static synchronized boolean playing() {
        return player != null;
    }
}
