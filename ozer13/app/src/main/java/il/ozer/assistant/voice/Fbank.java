package il.ozer.assistant.voice;

/**
 * מאפייני fbank בסגנון kaldi, כמו שהמודל אומן עליהם: 80 ערוצי mel, חלון povey של 25ms, צעד 10ms,
 * הדגשה מוקדמת 0.97, הסרת DC, בלי חיתוך שוליים (שיקוף בקצוות), דגימות בטווח [-1,1].
 * אותם חישובים (וגם אותו סדר פעולות) כמו במנוע הנייטיב של "עוזר אישי" של יאיר דניאל (asr_jni.cpp,
 * github.com/YairDaniel11/ozer-ishi-android), שנבדק מול kaldi-native-fbank - נכתב מחדש ב-Java לפיו.
 */
public final class Fbank {
    public static final int SR = 16000, WIN = 400, SHIFT = 160, FFT = 512, MEL = 80;

    private final float[] povey = new float[WIN];
    private final float[][] bank = new float[MEL][];   // משקלים לטווח [binLo, binHi)
    private final int[] binLo = new int[MEL];
    private final float[] cosT = new float[FFT / 2], sinT = new float[FFT / 2];
    private final int[] rev = new int[FFT];
    // מאגרי עבודה (המחלקה לא בטוחה לשימוש מכמה תהליכונים במקביל)
    private final float[] x = new float[WIN], re = new float[FFT], im = new float[FFT], pw = new float[FFT / 2];

    static double melScale(double f) {
        return 1127.0 * Math.log(1.0 + f / 700.0);
    }

    public Fbank() {
        for (int i = 0; i < WIN; i++)
            povey[i] = (float) Math.pow(0.5 - 0.5 * Math.cos(2.0 * Math.PI * i / (WIN - 1)), 0.85);
        final int nb = FFT / 2;
        final double ml = melScale(20.0), mh = melScale(SR / 2.0 - 400.0);
        final double dm = (mh - ml) / (MEL + 1);
        float[] w = new float[nb];
        for (int b = 0; b < MEL; b++) {
            final double l = ml + b * dm, c = ml + (b + 1) * dm, r = ml + (b + 2) * dm;
            java.util.Arrays.fill(w, 0f);
            for (int i = 0; i < nb; i++) {
                final double m = melScale((double) SR / FFT * i);
                if (m > l && m < r) w[i] = (float) (m <= c ? (m - l) / (c - l) : (r - m) / (r - c));
            }
            int lo = 0, hi = nb;
            while (lo < nb && w[lo] == 0f) lo++;
            while (hi > lo && w[hi - 1] == 0f) hi--;
            binLo[b] = lo;
            bank[b] = java.util.Arrays.copyOfRange(w, lo, hi);
        }
        for (int i = 0; i < nb; i++) {
            cosT[i] = (float) Math.cos(-2.0 * Math.PI * i / FFT);
            sinT[i] = (float) Math.sin(-2.0 * Math.PI * i / FFT);
        }
        int bits = 0;
        while ((1 << bits) < FFT) bits++;
        for (int i = 0; i < FFT; i++) {
            int r = 0;
            for (int k = 0; k < bits; k++) if ((i & (1 << k)) != 0) r |= 1 << (bits - 1 - k);
            rev[i] = r;
        }
    }

    /** פריים i מתוך wav[0..n), לתוך out[off..off+MEL). */
    public void frame(float[] wav, int n, int i, float[] out, int off) {
        final int st = i * SHIFT + SHIFT / 2 - WIN / 2;
        double mean = 0;
        for (int j = 0; j < WIN; j++) {
            int s = st + j;
            if (s < 0) s = -s - 1;
            if (s >= n) s = 2 * n - 1 - s;
            if (s < 0) s = 0;   // קלט קצר מאוד
            x[j] = wav[s];
            mean += x[j];
        }
        mean /= WIN;
        for (int j = 0; j < WIN; j++) x[j] -= (float) mean;
        for (int j = WIN - 1; j > 0; j--) x[j] -= 0.97f * x[j - 1];
        x[0] -= 0.97f * x[0];
        for (int j = 0; j < FFT; j++) {
            final int r = rev[j];
            re[j] = r < WIN ? x[r] * povey[r] : 0f;
            im[j] = 0f;
        }
        for (int len = 2; len <= FFT; len <<= 1) {
            final int half = len >> 1, step = FFT / len;
            for (int s = 0; s < FFT; s += len) {
                for (int k = 0; k < half; k++) {
                    final float wr = cosT[k * step], wi = sinT[k * step];
                    final int a = s + k, b = a + half;
                    final float tr = re[b] * wr - im[b] * wi;
                    final float ti = re[b] * wi + im[b] * wr;
                    re[b] = re[a] - tr;
                    im[b] = im[a] - ti;
                    re[a] += tr;
                    im[a] += ti;
                }
            }
        }
        final int nb = FFT / 2;
        for (int k = 0; k < nb; k++) pw[k] = re[k] * re[k] + im[k] * im[k];
        final float eps = 1.1920929e-07f;   // FLT_EPSILON
        for (int b = 0; b < MEL; b++) {
            final float[] w = bank[b];
            final int lo = binLo[b];
            double e = 0;
            for (int k = 0; k < w.length; k++) e += w[k] * pw[lo + k];
            out[off + b] = (float) Math.log(Math.max((float) e, eps));
        }
    }

    /** כמה פריימים אפשר לחשב מ-n דגימות. באמצע הזרם - רק פריימים שהחלון שלהם כבר שלם. */
    public static int framesReady(int n, boolean finished) {
        int nf = (n + SHIFT / 2) / SHIFT;
        if (finished) return nf;
        while (nf > 0 && (nf - 1) * SHIFT + SHIFT / 2 - WIN / 2 + WIN > n) nf--;
        return nf;
    }
}
