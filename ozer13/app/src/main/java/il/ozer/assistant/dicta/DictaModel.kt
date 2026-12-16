package il.ozer.assistant.dicta

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.io.InputStream
import java.nio.LongBuffer

/**
 * המודל הזעיר: DictaBERT-tiny מכוונן לכוונות של העוזר (ONNX int8, 45MB; ozer13/nlu/dictabert-tiny-massive). מקבל את
 * הטקסט שהמוח מעביר למסווג (Txt.normalize של הבקשה) ומחזיר הסתברות לכל אחת מ-22 הכוונות, באותו סדר כמו המסווג הקטן.
 * כאן רק החישוב (JVM טהור + ONNX Runtime, נבדק ב-DictaModelTest); הטעינה מהקובץ שיובא וההגדרה - ב-sys/TinyModel.
 * קלט: input_ids ו-attention_mask (int64, [1, n]), פלט: probs ([1, 22], אחרי softmax).
 */
class DictaModel(
    private val env: OrtEnvironment,
    private val session: OrtSession,
    private val tokenizer: DictaTokenizer,
    val labels: List<String>,
) : AutoCloseable {
    private val cache = object : LinkedHashMap<String, DoubleArray>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DoubleArray>?): Boolean = size > CACHE
    }

    /** כמה חישובים רצו (בלי המטמון) וכמה זמן לקחו - ליומן האבחון. */
    @Volatile var runs: Int = 0
        private set
    @Volatile var totalMs: Long = 0
        private set
    @Volatile var lastMs: Long = 0
        private set

    /** הסתברות לכל כוונה. אותה בקשה נשאלת כמה פעמים ברצף (תחבורה, ניסוח מחדש) - התשובה נשמרת. */
    @Synchronized
    fun probs(text: String): DoubleArray {
        cache[text]?.let { return it.copyOf() }
        val t0 = System.nanoTime()
        val ids = tokenizer.encode(text)
        val shape = longArrayOf(1, ids.size.toLong())
        val out = OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ids.size) { ids[it].toLong() }), shape).use { a ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(ids.size) { 1L }), shape).use { m ->
                session.run(mapOf(INPUT_IDS to a, ATTENTION_MASK to m)).use { r ->
                    @Suppress("UNCHECKED_CAST")
                    val row = (r.get(0).value as Array<FloatArray>)[0]
                    DoubleArray(row.size) { row[it].toDouble() }
                }
            }
        }
        check(out.size == labels.size) { "the model returned ${out.size} classes, expected ${labels.size}" }
        lastMs = (System.nanoTime() - t0) / 1_000_000
        totalMs += lastMs
        runs++
        cache[text] = out
        return out.copyOf()
    }

    @Synchronized
    override fun close() {
        cache.clear()
        session.close()
    }

    companion object {
        const val MODEL = "model.int8.onnx"
        const val VOCAB = "vocab.txt"
        const val LABELS = "labels.json"
        const val INPUT_IDS = "input_ids"
        const val ATTENTION_MASK = "attention_mask"
        const val MAX_LEN = 48
        private const val CACHE = 64

        /** מודל קטן ושאלה אחת בכל פעם: חוט אחד, בלי זירת זיכרון שנשארת תפוסה. */
        fun options(): OrtSession.SessionOptions = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(1)
            setInterOpNumThreads(1)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            setCPUArenaAllocator(false)
            setMemoryPatternOptimization(false)
        }

        /** הכוונות מתוך labels.json ({"labels": [...]}) - בלי ספריית JSON, כדי שהחבילה תלויה רק ב-ONNX Runtime. */
        fun labels(json: String): List<String> {
            val at = json.indexOf("\"labels\"")
            require(at >= 0) { "labels.json: no labels" }
            val open = json.indexOf('[', at)
            val close = json.indexOf(']', open)
            require(open >= 0 && close > open) { "labels.json: no list" }
            return Regex("\"([A-Z_]+)\"").findAll(json.substring(open, close)).map { it.groupValues[1] }.toList()
        }

        /** מתיקייה (בדיקות, מדידה): model.int8.onnx, vocab.txt, labels.json. */
        fun load(dir: File): DictaModel {
            val env = OrtEnvironment.getEnvironment()
            val session = options().use { env.createSession(File(dir, MODEL).path, it) }
            return DictaModel(
                env, session, DictaTokenizer.load(File(dir, VOCAB), MAX_LEN),
                labels(File(dir, LABELS).readText(Charsets.UTF_8)),
            )
        }

        /** מסשן שכבר נפתח (באנדרואיד: מהקובץ שיובא, ממופה לזיכרון). */
        fun open(env: OrtEnvironment, session: OrtSession, vocab: InputStream, labelsJson: String): DictaModel =
            DictaModel(env, session, DictaTokenizer.load(vocab, MAX_LEN), labels(labelsJson))
    }
}
