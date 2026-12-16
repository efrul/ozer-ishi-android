package il.ozer.assistant.dicta

import il.ozer.assistant.nlu.Nlu
import org.json.JSONObject
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** המודל הזעיר כפי שהאפליקציה מריצה אותו (טוקנייזר + ONNX Runtime), מול הסתברויות שחושבו ב-Python על אותו קובץ. */
class DictaModelTest {
    companion object {
        @AfterClass
        @JvmStatic
        fun reset() = TinyTesting.reset()
    }

    private val model = TinyTesting.model

    @Test
    fun sameLabelsAsTheSmallClassifier() {
        assertEquals(Nlu.model.labels, model.labels)
        assertEquals(22, model.labels.size)
    }

    /**
     * reference.tsv: שורה לכל שורה של tokenizer_tests.jsonl, 22 הסתברויות (onnxruntime 1.22.0 ב-Python, אותם מזהים, חוט
     * אחד כמו באפליקציה). בקשות ארוכות מאוד (יותר מ-32 מזהים) לא מושוות: שם התשובה של מודל ה-int8 תלויה במעבד ובמספר
     * החוטים (נמדד: 21 מ-4,000 משפטים ארוכים זזו ביותר מ-0.01 בין חוט אחד לארבעה), ובקשות אמיתיות קצרות מזה.
     */
    @Test
    fun sameProbabilitiesAsPython() {
        val texts = File(TinyTesting.DIR, "tokenizer_tests.jsonl").readLines(Charsets.UTF_8).filter { it.isNotBlank() }
            .map { JSONObject(it).getString("text") }
        val ref = javaClass.getResourceAsStream("reference.tsv")!!.bufferedReader().readLines().filter { it.isNotBlank() }
            .map { l -> l.split('\t').map { it.toDouble() } }
        assertEquals(texts.size, ref.size)
        val tok = DictaTokenizer.load(File(TinyTesting.DIR, DictaModel.VOCAB), DictaModel.MAX_LEN)
        var compared = 0
        for ((i, t) in texts.withIndex()) {
            val p = model.probs(t)
            assertEquals(1.0, p.sum(), 1e-3)
            if (tok.encode(t).size > 32) continue
            compared++
            // מודל int8: מעבדים שונים מעגלים קצת אחרת, ולכן לא שוויון מדויק
            for (k in p.indices) assertTrue("$t [${model.labels[k]}]: ${p[k]} מול ${ref[i][k]}", abs(p[k] - ref[i][k]) < 0.05)
            val want = ref[i].indices.maxByOrNull { ref[i][it] }!!
            if (ref[i][want] > 0.7) assertEquals(t, model.labels[want], model.labels[p.indices.maxByOrNull { p[it] }!!])
        }
        assertTrue("מעט מדי שורות להשוואה: $compared", compared >= 35)
    }

    /** ניסוחים משלנו (לא מהאימון): הכוונה הברורה, בביטחון גבוה - ובקשות שאינן אחת מ-21 הכוונות נשארות מחוץ לתחום. */
    @Test
    fun plainRequests() {
        val want = linkedMapOf(
            "מתי מגיע האוטובוס הבא לתחנה שלי" to "GET_DEPARTURES",
            "איך מגיעים מחיפה לבאר שבע באוטובוס" to "FIND_ROUTE",
            "תתקשר בבקשה לדודה שלי" to "MAKE_CALL",
            "תעיר אותי מחר בשש וחצי בבוקר" to "SET_ALARM",
            "תזכיר לי בערב להוציא את הכביסה" to "SET_REMINDER",
            "שים טיימר לעשרים דקות" to "SET_TIMER",
            "מה מזג האוויר מחר בצפון" to "WEATHER_QUERY",
            "תזמין לי פיצה משפחתית" to "OUT_OF_SCOPE",
            "תזמין לי מונית לשדה התעופה" to "OUT_OF_SCOPE",
            "תספר לי בדיחה על חתולים" to "OUT_OF_SCOPE",
        )
        val bad = ArrayList<String>()
        for ((t, intent) in want) {
            val p = model.probs(t)
            val best = p.indices.maxByOrNull { p[it] }!!
            if (model.labels[best] != intent || p[best] < 0.8) bad.add("$t -> ${model.labels[best]} ${"%.2f".format(p[best])}")
        }
        assertTrue("$bad", bad.isEmpty())
    }

    /** דרך Nlu: כשהמודל מותקן ההסתברויות שלו, המקור רשום, והמשבצות עדיין מהכללים; כשהוא נכשל או מחזיר זבל - המסווג הקטן. */
    @Test
    fun scorerReplacesTheSmallClassifierAndFailsSafe() {
        val t = "תעיר אותי מחר בשש וחצי בבוקר"
        val lr = Nlu.classify(t)
        assertEquals("lr", lr.source)
        try {
            TinyTesting.install()
            val p = Nlu.classify(t)
            assertEquals("tiny", p.source)
            assertEquals("SET_ALARM", p.intent)
            assertEquals(model.probs(t).toList(), p.probs.toList())
            assertEquals(lr.normalized, p.normalized)
            assertNotNull(Nlu.parse(t, java.time.LocalDate.of(2026, 12, 9)).slots)
            // תחבורה: לפי ההגדרה
            Nlu.transitSplit = true
            assertEquals("lr", Nlu.classifyTransitIntent(t).source)
            Nlu.transitSplit = false
            assertEquals("tiny", Nlu.classifyTransitIntent(t).source)
            Nlu.transitSplit = true

            Nlu.scorer = object : Nlu.Scorer {
                override val name = "broken"
                override fun probs(text: String): DoubleArray = throw IllegalStateException("no model")
            }
            assertEquals(lr.probs.toList(), Nlu.classify(t).probs.toList())
            assertEquals("lr", Nlu.classify(t).source)
            Nlu.scorer = object : Nlu.Scorer {
                override val name = "short"
                override fun probs(text: String): DoubleArray = doubleArrayOf(1.0)
            }
            assertEquals("lr", Nlu.classify(t).source)
            Nlu.scorer = object : Nlu.Scorer {
                override val name = "off"
                override fun probs(text: String): DoubleArray? = null
            }
            assertEquals("lr", Nlu.classify(t).source)
        } finally {
            TinyTesting.reset()
        }
    }

    @Test
    fun cachedAnswerIsTheSame() {
        val t = "מה השעה עכשיו בבקשה"
        val a = model.probs(t)
        val runs = model.runs
        val b = model.probs(t)
        assertEquals(runs, model.runs)
        assertEquals(a.toList(), b.toList())
        b[0] = 7.0 // עותק: שינוי בחוץ לא נוגע במטמון
        assertEquals(a.toList(), model.probs(t).toList())
    }
}
