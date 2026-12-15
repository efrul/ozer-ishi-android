package il.ozer.assistant.dicta

import il.ozer.assistant.nlu.Nlu
import java.io.File

/** המודל הזעיר בבדיקות ה-JVM: נטען פעם אחת מתיקיית המודל שבמאגר (הבדיקות רצות מתוך ozer13/app). */
object TinyTesting {
    @JvmField val DIR = File("../nlu/dictabert-tiny-massive")

    val model: DictaModel by lazy { DictaModel.load(DIR) }

    private val scorer = object : Nlu.Scorer {
        override val name = "tiny"
        override fun probs(text: String): DoubleArray = model.probs(text)
    }

    /** מתקין את המודל הזעיר במקום המסווג הקטן, כמו באפליקציה. חובה [reset] בסוף המחלקה - כל הבדיקות באותו JVM. */
    @JvmStatic
    fun install() {
        Nlu.scorer = scorer
    }

    @JvmStatic
    fun reset() {
        Nlu.scorer = null
        Nlu.transitSplit = true
    }
}
