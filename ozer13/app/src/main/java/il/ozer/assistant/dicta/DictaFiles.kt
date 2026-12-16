package il.ozer.assistant.dicta

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * מודל דיקטה מקובץ: הוא לא ארוז באפליקציה, אלא מיובא בהגדרות מקובץ zip (ozer13-dicta-model.zip מדף הגרסאות), כמו
 * מודל ההכתבה בגרסה הקלה. כאן החילוץ והבדיקה שהקבצים שלמים - JVM טהור, בלי אנדרואיד (נבדק ב-DictaFilesTest).
 * הנתיבים שבתוך ה-zip לא משמשים לכתיבה: רק השמות הידועים, מכל תיקייה שבתוכו, נכתבים לתיקייה שקיבלנו.
 */
object DictaFiles {
    const val LICENSE = "MODEL-LICENSE.txt"

    /** הקבצים שהמודל צריך, וקובץ הרישיון שמגיע איתו (לא חובה לטעינה, נשמר לצד המודל). */
    private val NAMES = arrayOf(DictaModel.MODEL, DictaModel.VOCAB, DictaModel.LABELS, LICENSE)
    private const val REQUIRED = 3

    /** גודל מינימלי ומקסימלי לכל קובץ, בבתים (המודל הנוכחי: 45MB, 1.5MB, פחות מ-1KB, 3KB). */
    private val MIN = longArrayOf(1_000_000, 100_000, 20, 1)
    private val MAX = longArrayOf(400L shl 20, 20L shl 20, 1L shl 20, 1L shl 20)

    /** האם בתיקייה יש את שלושת קובצי המודל, בגודל סביר. */
    @JvmStatic
    fun complete(dir: File): Boolean {
        for (i in 0 until REQUIRED) {
            val n = File(dir, NAMES[i]).length()   // 0 כשהקובץ חסר
            if (n < MIN[i] || n > MAX[i]) return false
        }
        return true
    }

    /**
     * מחלץ מה-zip את קובצי המודל לתוך dir (שנוצרת אם צריך). null = הצליח; אחרת - הסבר קצר למשתמש.
     * קובץ פגום או קטוע זורק IOException. לא סוגר את input.
     */
    @JvmStatic
    @Throws(IOException::class)
    fun extract(input: InputStream, dir: File): String? {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("mkdir $dir")
        val got = BooleanArray(NAMES.size)
        var any = false
        val zip = ZipInputStream(input)
        val buf = ByteArray(65536)
        while (true) {
            val e = zip.nextEntry ?: break
            any = true
            if (e.isDirectory) continue
            val i = NAMES.indexOf(base(e.name))
            if (i < 0) continue
            if (got[i]) return "בקובץ יש פעמיים את " + NAMES[i]
            var total = 0L
            FileOutputStream(File(dir, NAMES[i])).use { out ->
                while (true) {
                    val n = zip.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX[i]) return NAMES[i] + " גדול מדי"
                    out.write(buf, 0, n)
                }
            }
            if (total < MIN[i]) return NAMES[i] + " קטן מדי - כנראה שהקובץ לא הורד עד הסוף"
            got[i] = true
        }
        if (!any) return "זה לא קובץ zip"
        val missing = (0 until REQUIRED).filter { !got[it] }.map { NAMES[it] }
        return if (missing.isEmpty()) null else "חסר בקובץ: " + missing.joinToString(", ")
    }

    /**
     * zip שנפתח עם העוזר: האם זה מודל דיקטה (ולא מודל ההכתבה) - לפי שם הקובץ הראשון המוכר שבתוכו. קורא רק עד
     * הקובץ הזה (בשני הקבצים הוא הראשון). לא סוגר את input.
     */
    @JvmStatic
    fun looksLike(input: InputStream): Boolean {
        try {
            val zip = ZipInputStream(input)
            for (n in 0 until 8) {
                val e = zip.nextEntry ?: break
                if (e.isDirectory) continue
                val i = NAMES.indexOf(base(e.name))
                if (i in 0 until REQUIRED) return true
                if (base(e.name) in ASR_NAMES) return false
            }
        } catch (e: IOException) {
            // לא zip תקין - שהייבוא הרגיל יסביר
        }
        return false
    }

    private val ASR_NAMES = setOf("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt")

    /** שם הקובץ בלי התיקיות שלפניו (גם עם '\' של Windows). */
    private fun base(name: String): String = name.substring(maxOf(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1)

    /** מחיקת תיקיית המודל (שטוחה) עם הקבצים שבתוכה. */
    @JvmStatic
    fun delete(dir: File) {
        dir.listFiles()?.forEach { it.delete() }
        dir.delete()
    }
}
