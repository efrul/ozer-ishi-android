package il.ozer.assistant.sys

import ai.onnxruntime.OrtEnvironment
import android.content.Context
import android.util.Log
import il.ozer.assistant.dicta.DictaModel
import il.ozer.assistant.nlu.Nlu
import java.io.FileInputStream
import java.nio.channels.FileChannel
import java.util.Locale

/**
 * המודל הזעיר בטלפון: DictaBERT-tiny מכוונן לכוונות של העוזר ([DictaModel]), ארוז ב-APK (assets/nlu, 45MB, לא דחוס -
 * ממופה לזיכרון ישר מה-APK כמו מודל ההכתבה). כשהוא פעיל, ההסתברויות שלו באות במקום אלה של המסווג הקטן ([Nlu.scorer]):
 * אותן כוונות, אותם ספים, אותם כללים לפניו ואחריו. נטען ברקע כשהמסך נפתח, ואם בקשה מגיעה קודם - בבקשה עצמה (פעם
 * אחת). אם הטעינה או החישוב נכשלים, או שכיבו אותו בהגדרות - המסווג הקטן, כמו לפני כן. משתחרר כשהזיכרון נמוך.
 */
object TinyModel : Nlu.Scorer {
    private const val TAG = "TinyModel"
    private const val DIR = "nlu/"

    override val name = "tiny"

    @Volatile private var app: Context? = null
    @Volatile private var model: DictaModel? = null
    @Volatile private var failed: String? = null
    @Volatile private var loadMs = -1L
    private val lock = Any()

    /** האם המודל ארוז בגרסה הזאת. */
    @JvmStatic
    fun bundled(c: Context): Boolean = try {
        c.assets.openFd(DIR + DictaModel.MODEL).use { it.length > 1_000_000 }
    } catch (e: Exception) {
        false
    }

    /** האם המודל פעיל: ארוז, ולא כובה בהגדרות. */
    @JvmStatic
    fun enabled(c: Context) = Prefs.on(c, Prefs.TINY, true) && bundled(c)

    /** מחבר את המודל למסווג (או מנתק, לפי ההגדרה). נקרא כשהעוזר עולה וכשההגדרה משתנה. */
    @JvmStatic
    fun install(c: Context) {
        val a = c.applicationContext
        app = a
        if (enabled(a)) {
            failed = null
            Nlu.scorer = this
        } else {
            Nlu.scorer = null
            release()
        }
    }

    /** טעינה ברקע, אם המודל פעיל ועוד לא טעון. */
    @JvmStatic
    fun preload() {
        if (Nlu.scorer !== this || model != null || failed != null) return
        Thread({ loaded() }, "tiny-load").start()
    }

    /** שחרור מהזיכרון (זיכרון נמוך או כיבוי). הטעינה הבאה - בבקשה הבאה. */
    @JvmStatic
    fun release() {
        synchronized(lock) {
            try {
                model?.close()
            } catch (t: Throwable) {
                Log.w(TAG, "close failed", t)
            }
            model = null
        }
    }

    private fun loaded(): DictaModel? {
        model?.let { return it }
        if (failed != null) return null
        synchronized(lock) {
            model?.let { return it }
            val c = app ?: return null
            if (failed != null) return null
            val t0 = System.currentTimeMillis()
            return try {
                val env = OrtEnvironment.getEnvironment()
                val session = c.assets.openFd(DIR + DictaModel.MODEL).use { afd ->
                    FileInputStream(afd.fileDescriptor).use { fis ->
                        val mb = fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
                        DictaModel.options().use { env.createSession(mb, it) }
                    }
                }
                val labels = c.assets.open(DIR + DictaModel.LABELS).use { it.readBytes().toString(Charsets.UTF_8) }
                val m = c.assets.open(DIR + DictaModel.VOCAB).use { DictaModel.open(env, session, it, labels) }
                if (m.labels != Nlu.model.labels) {
                    m.close()
                    throw IllegalStateException("labels differ from the small classifier")
                }
                loadMs = System.currentTimeMillis() - t0
                Log.i(TAG, "model loaded from apk in " + loadMs + "ms")
                model = m
                m
            } catch (t: Throwable) {
                // לא מנסים שוב בכל בקשה; ניסיון חדש - כשהעוזר עולה שוב או כשמפעילים מחדש בהגדרות
                failed = t.javaClass.simpleName + ": " + t.message
                Log.w(TAG, "load failed", t)
                try {
                    Logs.w(c, "המודל הזעיר לא נטען: $failed")
                } catch (ignored: Throwable) {
                }
                null
            }
        }
    }

    /** ההסתברויות של המודל, או null (לא טעון ולא נטען) - ואז [Nlu] ממשיך עם המסווג הקטן. */
    override fun probs(text: String): DoubleArray? {
        val m = loaded() ?: return null
        return try {
            m.probs(text)
        } catch (t: Throwable) {
            Log.w(TAG, "run failed", t)
            null
        }
    }

    /** שורה ליומן האבחון: המצב, זמן הטעינה וזמן החישוב. */
    @JvmStatic
    fun status(c: Context): String {
        if (!bundled(c)) return "לא ארוז בגרסה הזאת"
        if (!Prefs.on(c, Prefs.TINY, true)) return "ארוז, כבוי בהגדרות"
        failed?.let { return "ארוז, הטעינה נכשלה ($it) - המסווג הקטן במקומו" }
        val m = model ?: return "ארוז ופעיל, לא טעון כרגע"
        val avg = if (m.runs > 0) String.format(Locale.ROOT, "%.1f", m.totalMs.toDouble() / m.runs) else "-"
        return "ארוז, פעיל וטעון (טעינה " + loadMs + " מ\"ש; " + m.runs + " חישובים, ממוצע " + avg + " מ\"ש, אחרון " + m.lastMs + " מ\"ש)"
    }
}
