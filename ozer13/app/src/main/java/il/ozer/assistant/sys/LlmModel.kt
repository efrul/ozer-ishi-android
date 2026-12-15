package il.ozer.assistant.sys

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import il.ozer.assistant.core.LlmCalls
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * מודל ההבנה במכשיר: Gemma 3 270M שכוונן על הפעולות של העוזר, בקובץ .litertlm שמייבאים בהגדרות
 * (כמו מודל ההכתבה בגרסה הקלה). רץ ב-LiteRT-LM על המעבד, בלי אינטרנט. הטעינה (כמה שניות) ברקע;
 * עד שהמודל טעון - אין תשובה, והעוזר ממשיך בלעדיו. כל בקשה בשיחה חדשה, בפענוח חמדני (topK=1), עם מגבלת זמן.
 */
object LlmModel {
    private const val TAG = "LlmModel"
    private const val DIR = "llm"
    private const val FILE = "model.litertlm"

    /** ההוראה שהמודל אומן איתה (fmt.SYS בפרויקט האימון) - בדיוק כך. */
    private const val SYS = "המר את הבקשה לקריאות לפעולות של העוזר, שורה לכל פעולה."

    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "llm").apply { priority = Thread.NORM_PRIORITY } }

    @Volatile private var engine: Engine? = null
    @Volatile private var loading = false
    @Volatile private var current: Conversation? = null

    private fun dir(c: Context) = File(c.filesDir, DIR)

    @JvmStatic
    fun file(c: Context) = File(dir(c), FILE)

    /** האם יובא מודל. */
    @JvmStatic
    fun available(c: Context) = file(c).length() > (50L shl 20)

    /** האם המודל פעיל: יובא, ולא כובה בהגדרות. */
    @JvmStatic
    fun enabled(c: Context) = available(c) && Prefs.on(c, Prefs.LLM, true)

    private fun open(c: Context, f: File): Engine {
        val e = Engine(EngineConfig(modelPath = f.path, backend = Backend.CPU(), maxNumTokens = 256, cacheDir = c.cacheDir.path))
        e.initialize()
        return e
    }

    /** טעינה ברקע, אם המודל פעיל ועוד לא טעון. */
    @JvmStatic
    fun preload(c: Context) {
        val app = c.applicationContext
        if (engine != null || loading || !enabled(app)) return
        loading = true
        exec.execute {
            try {
                if (engine == null) engine = open(app, file(app))
            } catch (t: Throwable) {
                Log.w(TAG, "load failed", t)
            } finally {
                loading = false
            }
        }
    }

    /** שחרור מהזיכרון (זיכרון נמוך, החלפה או מחיקה). הטעינה הבאה - בבקשה הבאה. */
    @JvmStatic
    fun release() {
        exec.execute {
            try {
                engine?.close()
            } catch (t: Throwable) {
                Log.w(TAG, "close failed", t)
            }
            engine = null
        }
    }

    private fun run(e: Engine, text: String): String {
        val conv = e.createConversation(ConversationConfig(samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 1.0)))
        current = conv
        try {
            return conv.sendMessage(SYS + "\n" + text).toString().trim()
        } finally {
            current = null
            conv.close()
        }
    }

    /**
     * הפלט של המודל לבקשה, או null: המודל כבוי או עוד נטען (הטעינה מתחילה כאן), שגיאה, או שלא סיים תוך timeoutMs.
     * חוסם - לא מהתהליכון הראשי.
     */
    @JvmStatic
    fun ask(c: Context, text: String, timeoutMs: Long): String? {
        if (!enabled(c)) return null
        val e = engine
        if (e == null) {
            preload(c)
            return null
        }
        val t0 = System.nanoTime()
        val job = exec.submit(Callable { run(e, text) })
        return try {
            job.get(timeoutMs, TimeUnit.MILLISECONDS).also { Log.i(TAG, "answered in " + (System.nanoTime() - t0) / 1000000 + " ms") }
        } catch (t: TimeoutException) {
            try {
                current?.cancelProcess()
            } catch (x: Throwable) {
                Log.w(TAG, "cancel failed", x)
            }
            Log.w(TAG, "timeout")
            null
        } catch (t: Throwable) {
            Log.w(TAG, "ask failed", t)
            null
        }
    }

    /**
     * ייבוא מקובץ .litertlm: העתקה לקובץ זמני, טעינת ניסיון ובקשת ניסיון, ורק אז החלפת הקודם.
     * ברקע בלבד. null = הצליח; אחרת - הסבר למשתמש.
     */
    @JvmStatic
    @Synchronized
    fun importFile(c: Context, input: InputStream): String? {
        val d = dir(c)
        d.mkdirs()
        val tmp = File(d, "new.litertlm")
        tmp.delete()
        if (c.filesDir.usableSpace < (400L shl 20)) return "אין מספיק מקום פנוי במכשיר (צריך כ-400MB)"
        try {
            FileOutputStream(tmp).use { input.copyTo(it, 1 shl 16) }
            val head = ByteArray(8)
            tmp.inputStream().use { it.read(head) }
            if (String(head, Charsets.US_ASCII) != "LITERTLM") {
                tmp.delete()
                return "זה לא קובץ של מודל ההבנה (צריך קובץ .litertlm)"
            }
            release()
            val out = exec.submit(Callable {
                val e = open(c, tmp)
                try {
                    run(e, "מה השעה")
                } finally {
                    e.close()
                }
            }).get(120, TimeUnit.SECONDS)
            if (LlmCalls.parseAll(out) == null) {
                tmp.delete()
                return "המודל נטען אבל לא ענה כמו שצריך (\"$out\")"
            }
        } catch (t: Throwable) {
            Log.w(TAG, "import failed", t)
            tmp.delete()
            return "הקובץ פגום או שהוא לא מודל ההבנה (" + (t.message ?: t.toString()) + ")"
        }
        val f = file(c)
        f.delete()
        if (!tmp.renameTo(f)) {
            tmp.delete()
            return "לא הצלחתי לשמור את המודל"
        }
        Prefs.set(c, Prefs.LLM, true)
        return null
    }

    /** מחיקת המודל שיובא. */
    @JvmStatic
    fun delete(c: Context) {
        release()
        exec.execute { dir(c).listFiles()?.forEach { it.delete() } }
    }
}
