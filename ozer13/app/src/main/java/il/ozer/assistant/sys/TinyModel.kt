package il.ozer.assistant.sys

import ai.onnxruntime.OrtEnvironment
import android.content.Context
import android.util.Log
import il.ozer.assistant.dicta.DictaFiles
import il.ozer.assistant.dicta.DictaModel
import il.ozer.assistant.nlu.Nlu
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.channels.FileChannel
import java.util.Locale

/**
 * מודל דיקטה בטלפון: DictaBERT-tiny מכוונן לכוונות של העוזר ([DictaModel]). לא ארוז באפליקציה - מיובא בהגדרות מקובץ
 * zip (ozer13-dicta-model.zip, 45MB) אל files/tiny, וממופה משם לזיכרון, כמו מודל ההכתבה שיובא. כשהוא נבחר בהגדרות,
 * ההסתברויות שלו באות במקום אלה של המסווג הקטן ([Nlu.scorer]): אותן כוונות, אותם ספים, אותם כללים. נטען ברקע כשהמסך
 * נפתח, ואם בקשה מגיעה קודם - בבקשה עצמה (פעם אחת). אם הטעינה או החישוב נכשלים, או שהוא לא נבחר - המסווג הקטן, כמו
 * בלי מודל. משתחרר כשהזיכרון נמוך.
 */
object TinyModel : Nlu.Scorer {
    private const val TAG = "TinyModel"
    private const val DIR = "tiny"

    override val name = "tiny"

    @Volatile private var app: Context? = null
    @Volatile private var model: DictaModel? = null
    @Volatile private var failed: String? = null
    @Volatile private var loadMs = -1L
    private val lock = Any()

    private fun dir(c: Context) = File(c.filesDir, DIR)

    /** האם יובא מודל מקובץ. */
    @JvmStatic
    fun available(c: Context): Boolean = DictaFiles.complete(dir(c))

    /** האם המודל פעיל: יובא, ונבחר בהגדרות. */
    @JvmStatic
    fun enabled(c: Context) = Prefs.on(c, Prefs.TINY, true) && available(c)

    /** מחבר את המודל למסווג (או מנתק, לפי ההגדרה). נקרא כשהעוזר עולה, כשההגדרה משתנה ואחרי ייבוא או מחיקה. */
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

    /** שחרור מהזיכרון (זיכרון נמוך, כיבוי, החלפה או מחיקה). הטעינה הבאה - בבקשה הבאה. */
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

    /** פותח את המודל מתיקייה: קובץ ה-onnx ממופה לזיכרון (בלי עותק נוסף), והתוויות נבדקות מול המסווג הקטן. */
    private fun open(d: File): DictaModel {
        val env = OrtEnvironment.getEnvironment()
        val session = FileInputStream(File(d, DictaModel.MODEL)).use { fis ->
            val ch = fis.channel
            DictaModel.options().use { env.createSession(ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size()), it) }
        }
        val labels = File(d, DictaModel.LABELS).readText(Charsets.UTF_8)
        val m = FileInputStream(File(d, DictaModel.VOCAB)).use { DictaModel.open(env, session, it, labels) }
        if (m.labels != Nlu.model.labels) {
            m.close()
            throw IllegalStateException("labels differ from the small classifier")
        }
        return m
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
                val m = open(dir(c))
                loadMs = System.currentTimeMillis() - t0
                Log.i(TAG, "model loaded in " + loadMs + "ms")
                model = m
                m
            } catch (t: Throwable) {
                // לא מנסים שוב בכל בקשה; ניסיון חדש - כשהעוזר עולה שוב, כשבוחרים אותו מחדש בהגדרות או אחרי ייבוא
                failed = t.javaClass.simpleName + ": " + t.message
                Log.w(TAG, "load failed", t)
                try {
                    Logs.w(c, "מודל דיקטה לא נטען: $failed")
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

    /**
     * ייבוא מקובץ zip: חילוץ לתיקייה זמנית, טעינת ניסיון ובקשת ניסיון, ורק אז החלפת המודל הקודם - כך שקובץ לא תקין
     * לא פוגע במה שכבר עובד. ברקע בלבד. null = הצליח (והמודל נבחר); אחרת - הסבר למשתמש.
     */
    @JvmStatic
    @Synchronized
    fun importFile(c: Context, zip: InputStream): String? {
        val base = c.filesDir
        val tmp = File(base, "$DIR-new")
        val old = File(base, "$DIR-old")
        val d = dir(c)
        DictaFiles.delete(tmp)
        DictaFiles.delete(old)
        if (base.usableSpace < (120L shl 20)) return "אין מספיק מקום פנוי במכשיר (צריך כ-120MB)"
        var err: String?
        try {
            err = DictaFiles.extract(zip, tmp)
            if (err == null) open(tmp).use { it.probs("מה השעה") }
        } catch (t: Throwable) {
            Log.w(TAG, "import failed", t)
            err = "הקובץ פגום או שהוא לא מודל דיקטה (" + (t.message ?: t.toString()) + ")"
        }
        if (err == null) {
            release()
            if (d.exists() && !d.renameTo(old)) err = "לא הצלחתי להחליף את המודל הקודם"
        }
        if (err == null && !tmp.renameTo(d)) {
            old.renameTo(d)
            err = "לא הצלחתי לשמור את המודל"
        }
        DictaFiles.delete(tmp)
        DictaFiles.delete(old)
        if (err == null) {
            Prefs.set(c, Prefs.TINY, true)   // מי שייבא את המודל רוצה בו
            install(c)
        }
        return err
    }

    /** מחיקת המודל שיובא; המסווג הקטן חוזר למקומו. */
    @JvmStatic
    @Synchronized
    fun delete(c: Context) {
        Nlu.scorer = null
        release()
        DictaFiles.delete(dir(c))
        install(c)
    }

    /** שורה ליומן האבחון: המצב, זמן הטעינה וזמן החישוב. */
    @JvmStatic
    fun status(c: Context): String {
        if (!available(c)) return "לא יובא"
        if (!Prefs.on(c, Prefs.TINY, true)) return "יובא, לא נבחר בהגדרות"
        failed?.let { return "יובא, הטעינה נכשלה ($it) - המסווג הקטן במקומו" }
        val m = model ?: return "יובא ופעיל, לא טעון כרגע"
        val avg = if (m.runs > 0) String.format(Locale.ROOT, "%.1f", m.totalMs.toDouble() / m.runs) else "-"
        return "יובא, פעיל וטעון (טעינה " + loadMs + " מ\"ש; " + m.runs + " חישובים, ממוצע " + avg + " מ\"ש, אחרון " + m.lastMs + " מ\"ש)"
    }
}
