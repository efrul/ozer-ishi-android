package il.ozer.assistant.nlu

import java.time.LocalDate

/**
 * שכבת ההבנה הסטטיסטית: מסווג כוונות קטן (רגרסיה לוגיסטית על n-גרמים של תווים, 245KB, בלי ONNX) וחילוץ משבצות
 * בכללים לפי הכוונה. רצה אחרי הכללים של המוח, לא במקומם: מנתבת שאלות תחבורה ל-TransitSkills, ומציעה ניסוח מובן
 * כשאף כלל לא תפס. המודל נטען פעם אחת מהמשאבים (il/ozer/assistant/nlu/intent_v2.bin), בפעם הראשונה שצריך אותו.
 *
 * האימון, הנתונים, הבדיקות והדוח - ב-ozer13/nlu (README.md, REPORT.md). קובץ המודל הוא הפלט של
 * python/train_export.py שם, ובדיקת NluTest מוודאת שההסתברויות כאן זהות לאלה שחושבו באימון.
 */
object Nlu {
    const val MODEL_RESOURCE = "intent_v2.bin"

    val TRANSIT = setOf(
        "GET_DEPARTURES", "FIND_ROUTE", "NEARBY_STOPS", "SEARCH_STOP", "LINE_INFO", "LINE_SCHEDULE", "TRANSIT_DIAL",
    )

    val model: IntentModel by lazy {
        val input = Nlu::class.java.getResourceAsStream(MODEL_RESOURCE)
            ?: throw IllegalStateException("missing NLU model resource $MODEL_RESOURCE")
        input.use { IntentModel.load(it) }
    }

    private val extractor = SlotExtractor()

    /** סף לביצוע בלי לשאול (נקבע באימון: דיוק 97% ומעלה בתחזיות out-of-fold). */
    val executeAt: Double get() = model.header.optJSONObject("thresholds")?.optDouble("execute", 0.56) ?: 0.56

    /** מתחת לזה - לא להציע בכלל. */
    val askAt: Double get() = model.header.optJSONObject("thresholds")?.optDouble("ask", 0.2) ?: 0.2

    fun classify(text: String): Prediction = model.predict(text)

    fun slots(text: String, intent: String, today: LocalDate): SlotResult = extractor.extract(text, intent, today)

    /** סיווג וחילוץ משבצות לכוונה המובילה. */
    fun parse(text: String, today: LocalDate): Parse {
        val p = model.predict(text)
        return Parse(text, p, extractor.extract(text, p.intent, today))
    }
}

class Parse(val text: String, val prediction: Prediction, val slots: SlotResult) {
    val intent: String get() = prediction.intent
    val confidence: Double get() = prediction.confidence

    /** סך ההסתברות של כוונות התחבורה. */
    val transitMass: Double get() = Nlu.TRANSIT.sumOf { prediction.prob(it) }

    /** כוונת התחבורה הסבירה ביותר והסתברותה. */
    val bestTransit: Pair<String, Double>
        get() = Nlu.TRANSIT.map { it to prediction.prob(it) }.maxByOrNull { it.second }!!

    override fun toString(): String = "$intent(${"%.2f".format(java.util.Locale.ROOT, confidence)}) ${slots.values}"
}
