package il.ozer.assistant.dicta

import java.text.Normalizer
import java.util.Locale

/**
 * הטוקנייזר של המודל הזעיר (ozer13/nlu/dictabert-tiny-massive/model.int8.onnx), כמו באימון (tokenizer.json שם, לא
 * המקורי של DictaBERT): BertNormalizer (ניקוי, CJK, NFD בלי סימני Mn - בלי ניקוד, אותיות קטנות) -> BertPreTokenizer
 * (רווחים, וכל תו פיסוק לבד) -> WordPiece על vocab.txt -> [CLS] ... [SEP], עד maxLen מזהים. Kotlin טהור, בלי ספריות.
 * DictaTokenizerTest בודק אותו מול tokenizer_tests.jsonl; במחקר (15.12.2026) נבדק מול 56,534 מחרוזות שהטוקנייזר של
 * Python הוציא, 0 הבדלים (JVM 17). באנדרואיד טבלאות ה-Unicode הן של המערכת - שם זה עוד לא נבדק.
 */
class DictaTokenizer(vocab: List<String>, private val maxLen: Int = 48) {
    private val ids = HashMap<String, Int>(vocab.size * 2).apply { vocab.forEachIndexed { i, t -> put(t, i) } }
    private val unk = ids.getValue("[UNK]")
    private val cls = ids.getValue("[CLS]")
    private val sep = ids.getValue("[SEP]")

    /** input_ids; ה-attention_mask = אחדים באותו אורך. */
    fun encode(text: String): IntArray {
        val out = ArrayList<Int>()
        out.add(cls)
        all@ for (w in words(normalize(text))) {
            for (id in wordPiece(w)) {
                if (out.size >= maxLen - 1) break@all
                out.add(id)
            }
        }
        out.add(sep)
        return out.toIntArray()
    }

    /** BertNormalizer: clean_text, handle_chinese_chars, strip_accents (= lowercase), lowercase - בסדר הזה. */
    fun normalize(text: String): String {
        val a = StringBuilder(text.length)
        for (cp in text.codePoints()) {
            if (cp == 0 || cp == 0xFFFD || isControl(cp)) continue
            if (isWhitespace(cp)) a.append(' ')
            else if (isCjk(cp)) a.append(' ').appendCodePoint(cp).append(' ')
            else a.appendCodePoint(cp)
        }
        val b = StringBuilder(a.length)
        for (cp in Normalizer.normalize(a, Normalizer.Form.NFD).codePoints()) {
            if (Character.getType(cp) != Character.NON_SPACING_MARK.toInt()) b.appendCodePoint(cp)
        }
        // אותיות קטנות לכל תו בנפרד, כמו char::to_lowercase (בלי ההקשר של סיגמה סופית)
        val c = StringBuilder(b.length)
        for (cp in b.codePoints()) c.append(String(Character.toChars(cp)).lowercase(Locale.ROOT))
        return c.toString()
    }

    /** BertPreTokenizer: פיצול ברווחים (שנמחקים), וכל תו פיסוק - מילה לבד. מילה = מערך של code points. */
    fun words(s: String): List<IntArray> {
        val out = ArrayList<IntArray>()
        val cur = ArrayList<Int>()
        fun flush() {
            if (cur.isNotEmpty()) out.add(cur.toIntArray())
            cur.clear()
        }
        for (cp in s.codePoints()) {
            when {
                isWhitespace(cp) -> flush()
                isPunct(cp) -> { flush(); out.add(intArrayOf(cp)) }
                else -> cur.add(cp)
            }
        }
        flush()
        return out
    }

    /** WordPiece: החלק הארוך ביותר שקיים, "##" להמשך; מילה ארוכה מ-100 תווים או בלי פירוק מלא = [UNK]. */
    fun wordPiece(w: IntArray): List<Int> {
        if (w.size > 100) return listOf(unk)
        val out = ArrayList<Int>()
        var start = 0
        while (start < w.size) {
            var end = w.size
            var found = -1
            while (start < end) {
                val sub = String(w, start, end - start)
                val id = ids[if (start > 0) "##$sub" else sub]
                if (id != null) { found = id; break }
                end--
            }
            if (found < 0) return listOf(unk)
            out.add(found)
            start = end
        }
        return out
    }

    companion object {
        fun load(vocabTxt: java.io.File, maxLen: Int = 48) = DictaTokenizer(vocabTxt.readLines(Charsets.UTF_8), maxLen)

        /** vocab.txt מזרם (למשל מתוך ה-APK): שורה לטוקן, המזהה = מספר השורה. */
        fun load(vocabTxt: java.io.InputStream, maxLen: Int = 48) =
            DictaTokenizer(vocabTxt.bufferedReader(Charsets.UTF_8).use { it.readLines() }, maxLen)

        /** כמו is_control של tokenizers: Cc, Cf, Cs, Co, חוץ מ-\t \n \r. תו שלא מוגדר ב-Unicode (Cn) נשאר - נבדק מול Python. */
        fun isControl(cp: Int): Boolean {
            if (cp == '\t'.code || cp == '\n'.code || cp == '\r'.code) return false
            return when (Character.getType(cp).toByte()) {
                Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE -> true
                else -> false
            }
        }

        /** רווח לבן של Unicode (White_Space) אחרי שתווי הבקרה כבר נמחקו: \t \n \r ו-Zs/Zl/Zp. */
        fun isWhitespace(cp: Int): Boolean =
            cp == ' '.code || cp == '\t'.code || cp == '\n'.code || cp == '\r'.code || Character.isSpaceChar(cp)

        /** פיסוק: ASCII (33-47, 58-64, 91-96, 123-126) או קטגוריה P* (כולל מקף, גרש וגרשיים עבריים). */
        fun isPunct(cp: Int): Boolean {
            if (cp in 33..47 || cp in 58..64 || cp in 91..96 || cp in 123..126) return true
            return when (Character.getType(cp).toByte()) {
                Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
                Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
                Character.OTHER_PUNCTUATION -> true
                else -> false
            }
        }

        fun isCjk(cp: Int): Boolean =
            cp in 0x4E00..0x9FFF || cp in 0x3400..0x4DBF || cp in 0x20000..0x2A6DF || cp in 0x2A700..0x2B73F ||
                cp in 0x2B740..0x2B81F || cp in 0x2B920..0x2CEAF || cp in 0xF900..0xFAFF || cp in 0x2F800..0x2FA1F
    }
}
