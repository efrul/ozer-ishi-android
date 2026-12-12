package il.ozer.asr;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Locale;

/**
 * מנוע ההכתבה מול המודל האמיתי. רץ ב-CI (ה-workflow מוריד את המודל והקלטות קצרות בעברית מוויקישיתוף);
 * בלי המודל - מדולג. שם כל קובץ הקלטה = המילים שנאמרו בו.
 */
public class ZipformerTest {

    private static File modelDir() {
        String d = System.getProperty("asr.dir", "");
        File f = d.isEmpty() ? null : new File(d);
        return f != null && new File(f, Zipformer.ENCODER).isFile() ? f : null;
    }

    private static Zipformer open(File dir) throws Exception {
        return new Zipformer((env, name, so) -> env.createSession(new File(dir, name).getPath(), so), 2);
    }

    @Test
    public void decodesHebrewRecordings() throws Exception {
        File dir = modelDir();
        Assume.assumeTrue("no model", dir != null);
        String audio = System.getProperty("asr.audio", "");
        File[] wavs = audio.isEmpty() ? null : new File(audio).listFiles((d, n) -> n.endsWith(".wav"));
        Assume.assumeTrue("no test audio", wavs != null && wavs.length > 0);
        Arrays.sort(wavs);
        Tokens tokens;
        try (InputStream in = new FileInputStream(new File(dir, "tokens.txt"))) {
            tokens = new Tokens(in);
        }
        int good = 0;
        try (Zipformer z = open(dir)) {
            for (File w : wavs) {
                short[] pcm = readWav(w);
                long t0 = System.nanoTime();
                String text = decode(z, tokens, pcm, 1600);
                double ms = (System.nanoTime() - t0) / 1e6;
                String expected = w.getName().substring(0, w.getName().length() - 4);
                double sim = similarity(norm(text), norm(expected));
                long[] st = z.stats();
                System.out.println(String.format(Locale.ROOT, "ASR %-12s -> \"%s\"  sim=%.2f  audio=%.1fs  %.0fms (chunks=%d enc=%dms dec=%dms feat=%dms)",
                        expected, text, sim, pcm.length / 16000.0, ms, st[0], st[1], st[2], st[3]));
                if (sim >= 0.6) good++;
            }
        }
        assertTrue("recognized " + good + " of " + wavs.length, good * 2 >= wavs.length);
    }

    @Test
    public void silenceGivesNoWords() throws Exception {
        File dir = modelDir();
        Assume.assumeTrue("no model", dir != null);
        try (Zipformer z = open(dir)) {
            short[] zeros = new short[16000 * 3];
            z.accept(zeros, zeros.length);
            z.finish();
            assertTrue("tokens from silence: " + z.tokenCount(), z.tokenCount() <= 1);
        }
    }

    @Test
    public void streamingMatchesOneShot() throws Exception {
        File dir = modelDir();
        Assume.assumeTrue("no model", dir != null);
        String audio = System.getProperty("asr.audio", "");
        File[] wavs = audio.isEmpty() ? null : new File(audio).listFiles((d, n) -> n.endsWith(".wav"));
        Assume.assumeTrue("no test audio", wavs != null && wavs.length > 0);
        short[] pcm = readWav(wavs[0]);
        try (Zipformer z = open(dir)) {
            feed(z, pcm, 1600);
            int[] a = z.tokens();
            z.reset();
            feed(z, pcm, pcm.length);
            int[] b = z.tokens();
            assertArrayEquals(a, b);
        }
    }

    /** סוף דיבור לפי המודל: בזמן הדיבור השקט קצר, ואחרי שקט אמיתי הוא גדל - כך שאפשר לעצור לפיו. */
    @Test
    public void trailingSilenceGrowsAfterSpeech() throws Exception {
        File dir = modelDir();
        Assume.assumeTrue("no model", dir != null);
        String audio = System.getProperty("asr.audio", "");
        File[] wavs = audio.isEmpty() ? null : new File(audio).listFiles((d, n) -> n.endsWith(".wav"));
        Assume.assumeTrue("no test audio", wavs != null && wavs.length > 0);
        Arrays.sort(wavs);
        try (Zipformer z = open(dir)) {
            for (File w : wavs) {
                short[] pcm = readWav(w);
                z.reset();
                int maxDuring = 0;
                for (int i = 0; i < pcm.length; i += 1600) {
                    int n = Math.min(1600, pcm.length - i);
                    z.accept(Arrays.copyOfRange(pcm, i, i + n), n);
                    if (z.tokenCount() > 0) maxDuring = Math.max(maxDuring, z.trailingBlankMs());
                }
                // שקט מלא אחרי הדיבור: מתי המודל "מבין" שנגמר?
                int reachedMs = -1;
                short[] quiet = new short[1600];
                for (int t = 1; t <= 40; t++) {
                    z.accept(quiet, quiet.length);
                    if (reachedMs < 0 && z.trailingBlankMs() >= 1200) reachedMs = t * 100;
                }
                System.out.println(String.format(Locale.ROOT,
                        "ENDPOINT %-14s tokens=%d maxBlankDuringSpeech=%dms  blank>=1200ms after %dms of silence",
                        w.getName(), z.tokenCount(), maxDuring, reachedMs));
                assertTrue(w.getName() + ": no tokens", z.tokenCount() > 0);
                assertTrue(w.getName() + ": silence not detected (reached=" + reachedMs + ")", reachedMs > 0);
            }
        }
    }

    private static void feed(Zipformer z, short[] pcm, int piece) throws Exception {
        for (int i = 0; i < pcm.length; i += piece) {
            int n = Math.min(piece, pcm.length - i);
            z.accept(Arrays.copyOfRange(pcm, i, i + n), n);
        }
        z.finish();
    }

    private static String decode(Zipformer z, Tokens t, short[] pcm, int piece) throws Exception {
        z.reset();
        feed(z, pcm, piece);
        return t.text(z.tokens());
    }

    /** WAV PCM 16 ביט מונו 16kHz (ה-workflow ממיר עם ffmpeg). */
    static short[] readWav(File f) throws IOException {
        byte[] all;
        try (InputStream in = new FileInputStream(f); ByteArrayOutputStream bo = new ByteArrayOutputStream()) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            all = bo.toByteArray();
        }
        ByteBuffer bb = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
        int pos = 12;
        int channels = 1, bits = 16, rate = 16000;
        while (pos + 8 <= all.length) {
            String id = new String(all, pos, 4, "US-ASCII");
            int size = bb.getInt(pos + 4);
            int body = pos + 8;
            if (id.equals("fmt ")) {
                channels = bb.getShort(body + 2);
                rate = bb.getInt(body + 4);
                bits = bb.getShort(body + 14);
            } else if (id.equals("data")) {
                if (channels != 1 || bits != 16 || rate != 16000)
                    throw new IOException(f + ": need mono 16-bit 16kHz, got " + channels + "ch " + bits + "bit " + rate + "Hz");
                int len = Math.min(size, all.length - body) / 2;
                short[] out = new short[len];
                for (int i = 0; i < len; i++) out[i] = bb.getShort(body + 2 * i);
                return out;
            }
            pos = body + size + (size & 1);
        }
        throw new IOException(f + ": no data chunk");
    }

    static String norm(String s) {
        s = s.replaceAll("[\\u0591-\\u05C7]", "");
        s = s.replace('ך', 'כ').replace('ם', 'מ').replace('ן', 'נ').replace('ף', 'פ').replace('ץ', 'צ');
        s = s.replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        return s;
    }

    static double similarity(String a, String b) {
        if (a.isEmpty() && b.isEmpty()) return 1;
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int c = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + c);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return 1.0 - prev[b.length()] / (double) Math.max(a.length(), b.length());
    }
}
