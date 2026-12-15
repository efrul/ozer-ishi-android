// משותף לאפליקציה ולאימון: ozer13/nlu/cli מקמפל את הקובץ הזה עצמו, כך שהנרמול, התכונות והמשבצות באימון הם הקוד שבטלפון.
// אחרי שינוי: eval_slots.py על קובצי ה-dev ו-NluTest; שינוי בנרמול או בתכונות מחייב אימון מחדש (ozer13/nlu/README.md).
package il.ozer.assistant.nlu

import org.json.JSONObject
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * TF-IDF n-gram features computed exactly as scikit-learn's TfidfVectorizer does (analyzer char_wb / char / word,
 * sublinear tf, l2 norm per block), for a fixed vocabulary exported from training.
 */
class FeatureBlock(
    val analyzer: String, val minN: Int, val maxN: Int, val sublinearTf: Boolean,
    val vocab: HashMap<String, Int>, val idf: FloatArray, val offset: Int,
) {
    val size: Int get() = idf.size

    fun forEachTerm(text: String, f: (String) -> Unit) {
        when (analyzer) {
            "char_wb" -> charWb(text, f)
            "char" -> char(text, f)
            "word" -> word(text, f)
            else -> error("unknown analyzer $analyzer")
        }
    }

    // sklearn _char_wb_ngrams
    private fun charWb(text: String, f: (String) -> Unit) {
        for (w0 in text.split(' ')) {
            if (w0.isEmpty()) continue
            val w = " $w0 "
            val len = w.length
            for (n in minN..maxN) {
                var offset = 0
                f(w.substring(offset, minOf(offset + n, len)))
                while (offset + n < len) {
                    offset += 1
                    f(w.substring(offset, offset + n))
                }
                if (offset == 0) break
            }
        }
    }

    // sklearn _char_ngrams
    private fun char(text: String, f: (String) -> Unit) {
        val len = text.length
        var mn = minN
        if (mn == 1) { for (c in text) f(c.toString()); mn = 2 }
        for (n in mn..minOf(maxN, len)) for (i in 0..len - n) f(text.substring(i, i + n))
    }

    // sklearn token_pattern (?u)\b\w\w+\b followed by _word_ngrams
    private fun word(text: String, f: (String) -> Unit) {
        val toks = ArrayList<String>()
        val sb = StringBuilder()
        for (c in text + " ") {
            if (c.isLetterOrDigit() || c == '_') sb.append(c)
            else { if (sb.length >= 2) toks.add(sb.toString()); sb.setLength(0) }
        }
        var mn = minN
        if (mn == 1) { toks.forEach(f); mn = 2 }
        for (n in mn..minOf(maxN, toks.size)) for (i in 0..toks.size - n) f(toks.subList(i, i + n).joinToString(" "))
    }

    /** Adds this block's l2-normalised tf-idf values (double precision) to [out] at global feature indices. */
    fun featurize(text: String, out: HashMap<Int, Double>) {
        val counts = HashMap<Int, Int>()
        forEachTerm(text) { t -> vocab[t]?.let { counts[it] = (counts[it] ?: 0) + 1 } }
        if (counts.isEmpty()) return
        var norm = 0.0
        val vals = HashMap<Int, Double>(counts.size * 2)
        for ((k, c) in counts) {
            val tf = if (sublinearTf) 1.0 + ln(c.toDouble()) else c.toDouble()
            val v = tf * idf[k].toDouble()
            vals[k] = v
            norm += v * v
        }
        norm = sqrt(norm)
        if (norm == 0.0) return
        for ((k, v) in vals) out[offset + k] = v / norm
    }
}

/** [source]: מי חישב את ההסתברויות - "lr" (המסווג הקטן שכאן) או שם של מודל אחר שהותקן ב-[Nlu.scorer]. */
data class Prediction(
    val labels: List<String>, val probs: DoubleArray, val normalized: String, val source: String = "lr",
) {
    val best: Int = probs.indices.maxByOrNull { probs[it] } ?: 0
    val intent: String get() = labels[best]
    val confidence: Double get() = probs[best]
    val margin: Double get() {
        val s = probs.sortedDescending()
        return if (s.size > 1) s[0] - s[1] else s[0]
    }
    fun prob(label: String): Double = labels.indexOf(label).let { if (it < 0) 0.0 else probs[it] }
    fun top(k: Int): List<Pair<String, Double>> = probs.indices.sortedByDescending { probs[it] }.take(k).map { labels[it] to probs[it] }
}

/**
 * Multinomial logistic regression over TF-IDF features, int8 weights with one fp32 scale per class.
 *
 * File layout (little-endian): "HNLU", u32 version, u32 header length, header JSON (UTF-8);
 * then per block the vocabulary (u16 byte length + UTF-8, in feature order); idf as fp16 [F];
 * scale fp32 [C]; bias fp32 [C]; weights int8 [C][F].
 */
class IntentModel private constructor(
    val labels: List<String>,
    val options: TextNorm.Options,
    val blocks: List<FeatureBlock>,
    val nFeatures: Int,
    private val w: ByteArray,
    private val scale: FloatArray,
    private val bias: FloatArray,
    val header: JSONObject,
) {
    fun features(text: String): Pair<String, Map<Int, Double>> {
        val norm = TextNorm.forClassifier(text, options)
        val x = HashMap<Int, Double>()
        for (b in blocks) b.featurize(norm, x)
        return norm to x
    }

    fun predict(text: String): Prediction {
        val (norm, x) = features(text)
        val c = labels.size
        val logits = DoubleArray(c)
        for (k in 0 until c) {
            var s = 0.0
            val base = k * nFeatures
            for ((i, v) in x) s += w[base + i].toDouble() * v
            logits[k] = bias[k].toDouble() + scale[k].toDouble() * s
        }
        val m = logits.maxOrNull() ?: 0.0
        var z = 0.0
        val p = DoubleArray(c) { exp(logits[it] - m).also { e -> z += e } }
        for (k in 0 until c) p[k] /= z
        return Prediction(labels, p, norm)
    }

    companion object {
        fun load(input: InputStream): IntentModel {
            val bytes = input.readBytes()
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val magic = ByteArray(4).also { bb.get(it) }
            require(String(magic, Charsets.US_ASCII) == "HNLU") { "not a HNLU model" }
            val version = bb.int
            require(version == 1) { "unsupported model version $version" }
            val hlen = bb.int
            val hbytes = ByteArray(hlen).also { bb.get(it) }
            val header = JSONObject(String(hbytes, Charsets.UTF_8))
            val labelsJ = header.getJSONArray("labels")
            val labels = (0 until labelsJ.length()).map { labelsJ.getString(it) }
            val nj = header.getJSONObject("normalize")
            val options = TextNorm.Options(nj.getBoolean("num_words"), nj.getBoolean("mask_digits"))
            val nFeatures = header.getInt("n_features")
            val blocksJ = header.getJSONArray("blocks")
            val vocabs = ArrayList<HashMap<String, Int>>()
            for (bi in 0 until blocksJ.length()) {
                val size = blocksJ.getJSONObject(bi).getInt("size")
                val v = HashMap<String, Int>(size * 2)
                for (k in 0 until size) {
                    val len = bb.short.toInt() and 0xffff
                    val tb = ByteArray(len).also { bb.get(it) }
                    v[String(tb, Charsets.UTF_8)] = k
                }
                vocabs.add(v)
            }
            val idfAll = FloatArray(nFeatures) { halfToFloat(bb.short.toInt() and 0xffff) }
            val c = labels.size
            val scale = FloatArray(c) { bb.float }
            val bias = FloatArray(c) { bb.float }
            val w = ByteArray(c * nFeatures).also { bb.get(it) }
            require(!bb.hasRemaining()) { "trailing bytes in model file" }
            val blocks = ArrayList<FeatureBlock>()
            var off = 0
            for (bi in 0 until blocksJ.length()) {
                val bj = blocksJ.getJSONObject(bi)
                val size = bj.getInt("size")
                val ng = bj.getJSONArray("ngram_range")
                blocks.add(
                    FeatureBlock(
                        bj.getString("analyzer"), ng.getInt(0), ng.getInt(1), bj.optBoolean("sublinear_tf", true),
                        vocabs[bi], idfAll.copyOfRange(off, off + size), off,
                    )
                )
                off += size
            }
            require(off == nFeatures) { "block sizes do not add up to n_features" }
            return IntentModel(labels, options, blocks, nFeatures, w, scale, bias, header)
        }

        /** IEEE 754 half precision → float, exact. */
        fun halfToFloat(h: Int): Float {
            val sign = (h and 0x8000) shl 16
            var exp = (h ushr 10) and 0x1f
            var mant = h and 0x3ff
            if (exp == 0) {
                if (mant == 0) return Float.fromBits(sign)
                while (mant and 0x400 == 0) { mant = mant shl 1; exp-- }
                exp++
                mant = mant and 0x3ff
            } else if (exp == 31) {
                return Float.fromBits(sign or 0x7f800000 or (mant shl 13))
            }
            return Float.fromBits(sign or ((exp + 112) shl 23) or (mant shl 13))
        }
    }
}
