package il.ozer.asr;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxJavaType;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;

/**
 * זיהוי דיבור זורם בעברית: zipformer2 transducer (ivrit-ai/zipformer2-66m-streaming-he, יצוא sherpa-onnx int8),
 * ב-Java בלבד דרך ONNX Runtime. אותו אלגוריתם כמו המנוע הנייטיב של "עוזר אישי" של יאיר דניאל (asr_jni.cpp):
 *  1. fbank (ראו {@link Fbank});
 *  2. encoder על חלונות של T פריימים (מטא-דאטה "T"), בהתקדמות של "decode_chunk_len", עם מצבים שעוברים בין חלונות;
 *  3. פענוח חמדני: joiner(encoder_out[t], decoder_out) -> argmax; טוקן שאינו blank (0) מעדכן את ה-decoder.
 * לא בטוח לשימוש מכמה תהליכונים במקביל.
 */
public final class Zipformer implements AutoCloseable {

    /** פותח קובץ מודל לפי שם (מ-assets במכשיר, מקובץ בבדיקות). */
    public interface Source {
        OrtSession open(OrtEnvironment env, String name, OrtSession.SessionOptions options) throws Exception;
    }

    public static final String ENCODER = "encoder.int8.onnx", DECODER = "decoder.int8.onnx", JOINER = "joiner.int8.onnx";

    private final OrtEnvironment env;
    private final OrtSession enc, dec, joi;
    private final String xName;
    private final List<String> stateNames = new ArrayList<>();
    private final List<long[]> stateShapes = new ArrayList<>();
    private final List<OnnxJavaType> stateTypes = new ArrayList<>();
    private final int T, chunkShift, joinerDim, vocab;
    private final Fbank fb = new Fbank();

    // מצב הזרם
    private final List<OnnxTensor> states = new ArrayList<>();
    private OrtSession.Result lastResult;          // המצבים שייכים לתוצאה הזאת - נסגרת אחרי ההרצה הבאה
    private float[] wav = new float[Fbank.SR * 4];
    private int wavLen;
    private float[] feats = new float[Fbank.MEL * 400];
    private int numFrames, processed;
    private boolean finished;
    private long[] hyp = new long[64];
    private int hypLen;
    private int blankRun;                          // פריימי encoder ברצף בלי טוקן, מאז הטוקן האחרון
    private double msPerFrame = 40;                // משך פריים encoder, בהתאם למודל
    private final float[] decOut;
    private final float[] chunk;
    private final FloatBuffer encFrame, decFrame;

    // מדידות
    private int chunks;
    private long encNs, decodeNs, featNs;

    public Zipformer(Source source, int encoderThreads) throws Exception {
        env = OrtEnvironment.getEnvironment();
        OrtSession e = null, d = null, j = null;
        try {
            e = source.open(env, ENCODER, options(Math.max(1, encoderThreads)));
            d = source.open(env, DECODER, options(1));
            j = source.open(env, JOINER, options(1));
        } catch (Exception ex) {
            closeQuietly(e);
            closeQuietly(d);
            closeQuietly(j);
            throw ex;
        }
        enc = e;
        dec = d;
        joi = j;
        try {
            Map<String, NodeInfo> in = enc.getInputInfo();
            List<String> names = new ArrayList<>(in.keySet());
            if (names.isEmpty() || !"x".equals(names.get(0)) || enc.getNumOutputs() != names.size())
                throw new IllegalStateException("unexpected encoder inputs/outputs");
            xName = names.get(0);
            for (int i = 1; i < names.size(); i++) {
                TensorInfo ti = (TensorInfo) in.get(names.get(i)).getInfo();
                long[] shape = ti.getShape().clone();
                for (int k = 0; k < shape.length; k++) if (shape[k] < 0) shape[k] = 1;
                stateNames.add(names.get(i));
                stateShapes.add(shape);
                stateTypes.add(ti.type);
            }
            T = meta(enc, "T", 141);
            chunkShift = meta(enc, "decode_chunk_len", 128);
            joinerDim = meta(joi, "joiner_dim", 512);
            vocab = meta(dec, "vocab_size", 0);
            if (vocab <= 0 || T <= 0 || chunkShift <= 0 || joinerDim <= 0)
                throw new IllegalStateException("bad model metadata");
            decOut = new float[joinerDim];
            chunk = new float[T * Fbank.MEL];
            encFrame = direct(joinerDim);
            decFrame = direct(joinerDim);
            reset();
        } catch (Exception ex) {
            close();
            throw ex;
        }
    }

    private static OrtSession.SessionOptions options(int threads) throws OrtException {
        OrtSession.SessionOptions so = new OrtSession.SessionOptions();
        so.setIntraOpNumThreads(threads);
        so.setInterOpNumThreads(1);
        so.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        so.setCPUArenaAllocator(false);
        so.setMemoryPatternOptimization(false);
        return so;
    }

    private static int meta(OrtSession s, String key, int def) throws OrtException {
        String v = s.getMetadata().getCustomMetadata().get(key);
        if (v == null || v.trim().isEmpty()) return def;
        return Integer.parseInt(v.trim());
    }

    private static FloatBuffer direct(int n) {
        return ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    public int vocabSize() {
        return vocab;
    }

    /** מתחיל זרם חדש. */
    public void reset() throws OrtException {
        releaseStates();
        wavLen = 0;
        numFrames = processed = 0;
        finished = false;
        hypLen = 0;
        blankRun = 0;
        pushHyp(0);
        pushHyp(0);
        chunks = 0;
        encNs = decodeNs = featNs = 0;
        for (int i = 0; i < stateNames.size(); i++) {
            long[] shape = stateShapes.get(i);
            int count = 1;
            for (long d : shape) count *= (int) d;
            OnnxTensor t;
            if (stateTypes.get(i) == OnnxJavaType.INT64)
                t = OnnxTensor.createTensor(env, LongBuffer.wrap(new long[count]), shape);
            else
                t = OnnxTensor.createTensor(env, FloatBuffer.wrap(new float[count]), shape);
            states.add(t);
        }
        runDecoder();
    }

    private void releaseStates() {
        if (lastResult != null) {
            lastResult.close();   // סוגר גם את המצבים שבאו ממנה
            lastResult = null;
        } else {
            for (OnnxTensor t : states) t.close();
        }
        states.clear();
    }

    private void pushHyp(long id) {
        if (hypLen == hyp.length) hyp = Arrays.copyOf(hyp, hypLen * 2);
        hyp[hypLen++] = id;
    }

    /** מוסיף דגימות 16kHz 16 ביט ומעבד כל חלון שמוכן. */
    public void accept(short[] pcm, int n) throws OrtException {
        if (finished || n <= 0) return;
        ensureWav(wavLen + n);
        for (int i = 0; i < n; i++) wav[wavLen + i] = pcm[i] / 32768.0f;
        wavLen += n;
        pump();
    }

    /** סוף הדיבור: מוסיף 1.5 שניות שקט ומעבד את מה שנשאר. */
    public void finish() throws OrtException {
        if (finished) return;
        int pad = Fbank.SR * 3 / 2;
        ensureWav(wavLen + pad);
        Arrays.fill(wav, wavLen, wavLen + pad, 0f);
        wavLen += pad;
        finished = true;
        pump();
    }

    private void ensureWav(int need) {
        if (need > wav.length) wav = Arrays.copyOf(wav, Math.max(need, wav.length * 2));
    }

    private void pump() throws OrtException {
        long t0 = System.nanoTime();
        int ready = Fbank.framesReady(wavLen, finished);
        if (ready > numFrames) {
            int need = ready * Fbank.MEL;
            if (need > feats.length) feats = Arrays.copyOf(feats, Math.max(need, feats.length * 2));
            for (int i = numFrames; i < ready; i++) fb.frame(wav, wavLen, i, feats, i * Fbank.MEL);
            numFrames = ready;
        }
        featNs += System.nanoTime() - t0;
        while (processed + T < numFrames) runChunk();
    }

    private void runChunk() throws OrtException {
        long t0 = System.nanoTime();
        System.arraycopy(feats, processed * Fbank.MEL, chunk, 0, chunk.length);
        OrtSession.Result res;
        try (OnnxTensor x = OnnxTensor.createTensor(env, FloatBuffer.wrap(chunk), new long[]{1, T, Fbank.MEL})) {
            Map<String, OnnxTensor> in = new HashMap<>();
            in.put(xName, x);
            for (int i = 0; i < stateNames.size(); i++) in.put(stateNames.get(i), states.get(i));
            res = enc.run(in);
        }
        // המצבים החדשים (לפי סדר הפלטים, כמו במנוע הישן) במקום הישנים
        releaseStates();
        lastResult = res;
        for (int i = 1; i < res.size(); i++) states.add((OnnxTensor) res.get(i));
        long t1 = System.nanoTime();

        OnnxTensor eo = (OnnxTensor) res.get(0);
        long[] dims = eo.getInfo().getShape();
        if (dims.length != 3 || dims[2] != joinerDim) throw new IllegalStateException("encoder_out dim mismatch");
        msPerFrame = chunkShift * 10.0 / Math.max(1, dims[1]);   // פריים fbank = 10ms
        FloatBuffer e = eo.getFloatBuffer();
        float[] frames = new float[(int) (dims[1] * joinerDim)];
        e.get(frames);
        long[] jShape = {1, joinerDim};
        for (int t = 0; t < dims[1]; t++) {
            encFrame.clear();
            encFrame.put(frames, t * joinerDim, joinerDim);
            encFrame.rewind();
            decFrame.clear();
            decFrame.put(decOut);
            decFrame.rewind();
            int best = 0;
            try (OnnxTensor je = OnnxTensor.createTensor(env, encFrame, jShape);
                 OnnxTensor jd = OnnxTensor.createTensor(env, decFrame, jShape)) {
                Map<String, OnnxTensor> jin = new HashMap<>();
                jin.put("encoder_out", je);
                jin.put("decoder_out", jd);
                try (OrtSession.Result lr = joi.run(jin)) {
                    FloatBuffer l = ((OnnxTensor) lr.get(0)).getFloatBuffer();
                    float bestV = l.get(0);
                    for (int k = 1; k < vocab; k++) {
                        float v = l.get(k);
                        if (v > bestV) {
                            bestV = v;
                            best = k;
                        }
                    }
                }
            }
            if (best != 0) {
                blankRun = 0;
                pushHyp(best);
                runDecoder();
            } else {
                blankRun++;
            }
        }
        long t2 = System.nanoTime();
        processed += chunkShift;
        chunks++;
        encNs += t1 - t0;
        decodeNs += t2 - t1;
    }

    private void runDecoder() throws OrtException {
        long[] y = {hyp[hypLen - 2], hyp[hypLen - 1]};
        try (OnnxTensor in = OnnxTensor.createTensor(env, LongBuffer.wrap(y), new long[]{1, 2});
             OrtSession.Result r = dec.run(java.util.Collections.singletonMap("y", in))) {
            OnnxValue v = r.get("decoder_out").orElse(r.get(0));
            FloatBuffer d = ((OnnxTensor) v).getFloatBuffer();
            d.get(decOut, 0, joinerDim);
        }
    }

    /** הטוקנים שזוהו עד עכשיו (בלי שני ה-blank ההתחלתיים). */
    public int[] tokens() {
        int[] out = new int[Math.max(0, hypLen - 2)];
        for (int i = 0; i < out.length; i++) out[i] = (int) hyp[i + 2];
        return out;
    }

    public int tokenCount() {
        return Math.max(0, hypLen - 2);
    }

    /**
     * כמה מילי-שניות עברו מאז הטוקן האחרון שהמודל פלט (כשעוד לא פלט כלום - מתחילת הזרם).
     * זה "השקט" לפי המודל עצמו, ולא לפי עוצמת הקול: מתאים לזיהוי סוף דיבור (כמו כללי ה-endpoint של Kaldi ו-sherpa-onnx).
     * מתעדכן עם עיבוד כל חלון, ולכן מפגר אחרי השמע בכחצי שנייה.
     */
    public int trailingBlankMs() {
        return (int) Math.round(blankRun * msPerFrame);
    }

    /** כמה שניות שמע נקלטו בזרם הנוכחי. */
    public double seconds() {
        return wavLen / (double) Fbank.SR;
    }

    /** {חלונות, ms encoder, ms פענוח, ms מאפיינים} */
    public long[] stats() {
        return new long[]{chunks, encNs / 1000000, decodeNs / 1000000, featNs / 1000000};
    }

    @Override
    public void close() {
        try {
            releaseStates();
        } catch (Throwable ignored) {
        }
        closeQuietly(enc);
        closeQuietly(dec);
        closeQuietly(joi);
    }

    private static void closeQuietly(OrtSession s) {
        if (s == null) return;
        try {
            s.close();
        } catch (Throwable ignored) {
        }
    }
}
