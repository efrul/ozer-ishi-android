package il.ozer.assistant.dicta

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** הטוקנייזר שבאפליקציה מול המזהים שהטוקנייזר של האימון הוציא (tokenizer_tests.jsonl שליד המודל). */
class DictaTokenizerTest {
    private val tok = DictaTokenizer.load(File(TinyTesting.DIR, DictaModel.VOCAB), DictaModel.MAX_LEN)

    @Test
    fun sameIdsAsTraining() {
        var n = 0
        File(TinyTesting.DIR, "tokenizer_tests.jsonl").forEachLine(Charsets.UTF_8) { line ->
            if (line.isBlank()) return@forEachLine
            val o = JSONObject(line)
            val want = o.getJSONArray("input_ids").let { a -> IntArray(a.length()) { a.getInt(it) } }
            assertArrayEquals(o.getString("text"), want, tok.encode(o.getString("text")))
            n++
        }
        assertTrue("מעט מדי שורות בדיקה: $n", n >= 40)
    }

    @Test
    fun edges() {
        // ריק: רק [CLS] [SEP]; ארוך: נחתך ל-48 מזהים ונגמר ב-[SEP]
        assertArrayEquals(intArrayOf(1, 2), tok.encode(""))
        val long = tok.encode("מה השעה עכשיו ".repeat(40))
        assertEquals(DictaModel.MAX_LEN, long.size)
        assertEquals(1, long.first())
        assertEquals(2, long.last())
        // ניקוד נמחק, פיסוק נפרד, אותיות לטיניות קטנות
        assertArrayEquals(tok.encode("שלום"), tok.encode("שָׁלוֹם"))
        assertArrayEquals(tok.encode("wifi ?"), tok.encode("WiFi?"))
        // מילה שאין לה פירוק - [UNK] אחד
        assertArrayEquals(intArrayOf(1, 0, 2), tok.encode("😀"))
    }
}
