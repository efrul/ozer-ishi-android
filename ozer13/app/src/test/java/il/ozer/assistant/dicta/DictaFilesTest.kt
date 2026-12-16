package il.ozer.assistant.dicta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** ייבוא מודל דיקטה מקובץ zip: רק הקבצים הידועים נכתבים, לתיקייה שקיבלנו, וקובץ חסר או קטוע נדחה עם הסבר. */
class DictaFilesTest {
    private fun zip(vararg files: Pair<String, Int>): ByteArrayInputStream {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z ->
            for ((name, size) in files) {
                z.putNextEntry(ZipEntry(name))
                z.write(ByteArray(size) { 7 })
                z.closeEntry()
            }
        }
        return ByteArrayInputStream(bo.toByteArray())
    }

    private fun tmp(): File = Files.createTempDirectory("dicta-files").toFile()

    @Test
    fun goodZip() {
        val d = tmp()
        assertFalse(DictaFiles.complete(d))
        val err = DictaFiles.extract(zip("x/model.int8.onnx" to 1_200_000, "x/vocab.txt" to 150_000, "labels.json" to 300, "MODEL-LICENSE.txt" to 50, "readme.md" to 10), d)
        assertNull(err)
        assertTrue(DictaFiles.complete(d))
        assertEquals(setOf("model.int8.onnx", "vocab.txt", "labels.json", "MODEL-LICENSE.txt"), d.list()!!.toSet())
        DictaFiles.delete(d)
        assertFalse(d.exists())
    }

    @Test
    fun pathsInsideTheZipAreNotUsed() {
        val d = tmp()
        DictaFiles.extract(zip("../../evil/vocab.txt" to 150_000, "..\\up\\labels.json" to 300, "../other.txt" to 10), d)
        assertEquals(setOf("vocab.txt", "labels.json"), d.list()!!.toSet())
        assertFalse(File(d.parentFile, "other.txt").exists())
    }

    /** zip שנפתח עם העוזר: מודל דיקטה מזוהה לפי הקובץ הראשון, ומודל ההכתבה (או סתם zip) - לא. */
    @Test
    fun tellsDictaZipFromDictationZip() {
        assertTrue(DictaFiles.looksLike(zip("model.int8.onnx" to 10, "vocab.txt" to 10)))
        assertTrue(DictaFiles.looksLike(zip("MODEL-LICENSE.txt" to 10, "x/labels.json" to 10)))
        assertFalse(DictaFiles.looksLike(zip("encoder.int8.onnx" to 10, "decoder.int8.onnx" to 10, "tokens.txt" to 10)))
        assertFalse(DictaFiles.looksLike(zip("readme.txt" to 10)))
        assertFalse(DictaFiles.looksLike(ByteArrayInputStream("לא zip".toByteArray())))
    }

    @Test
    fun missingOrCutFiles() {
        assertTrue(DictaFiles.extract(zip("vocab.txt" to 150_000, "labels.json" to 300), tmp())!!.contains("model.int8.onnx"))
        assertTrue(DictaFiles.extract(zip("model.int8.onnx" to 500, "vocab.txt" to 150_000, "labels.json" to 300), tmp())!!.contains("קטן מדי"))
        assertEquals("זה לא קובץ zip", DictaFiles.extract(ByteArrayInputStream("לא zip".toByteArray()), tmp()))
        assertTrue(DictaFiles.extract(zip("a/vocab.txt" to 150_000, "b/vocab.txt" to 150_000), tmp())!!.contains("פעמיים"))
    }
}
