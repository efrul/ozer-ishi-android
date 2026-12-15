"""מדידה בלבד: משנה את Nlu.kt בעותק מקומי (לא ל-commit) כך שהמסווג קורא הסתברויות מוכנות מקובץ, לפי המשפט
המדויק שהמוח מעביר, במקום ה-LR - וכך CorpusEval מודד את המוח עם מודל אחר בלי לשלב אותו באפליקציה.
שימוש: python3 hook_nlu.py ozer13/app/src/main/java/il/ozer/assistant/nlu/Nlu.kt, ואז coretest.sh CorpusEval עם JOPTS:
-Dnlu.override=<tsv: טקסט<TAB>22 הסתברויות, מ-predict_onnx.py>
-Dnlu.misses=<קובץ: משפטים שלא נמצאו ב-override - נחזים ב-LR ונרשמים, לסבב הבא>
-Dnlu.execute=<סף ביצוע במקום 0.56>
בלי שני הראשונים - בדיוק המסווג של היום."""
import sys
p = sys.argv[1]
s = open(p, encoding='utf-8').read()
rep = [
    ('    fun classify(text: String): Prediction = model.predict(text)',
     '    fun classify(text: String): Prediction = predict(text)'),
    ('        val p = model.predict(text)\n        return Parse(text, p, extractor.extract(text, p.intent, today))',
     '        val p = predict(text)\n        return Parse(text, p, extractor.extract(text, p.intent, today))'),
    ('    val executeAt: Double get() = model.header.optJSONObject("thresholds")?.optDouble("execute", 0.56) ?: 0.56',
     '    val executeAt: Double get() = System.getProperty("nlu.execute")?.toDoubleOrNull()\n'
     '        ?: model.header.optJSONObject("thresholds")?.optDouble("execute", 0.56) ?: 0.56'),
]
for a, b in rep:
    assert s.count(a) == 1, a
    s = s.replace(a, b)
hook = '''
    // ---- מדידה בלבד (hook_nlu.py, מקומי) ----
    private val overrideFile: String? = System.getProperty("nlu.override")?.takeIf { it.isNotEmpty() }
    private val missFile: String? = System.getProperty("nlu.misses")?.takeIf { it.isNotEmpty() }
    private val override: Map<String, DoubleArray> by lazy {
        val m = HashMap<String, DoubleArray>()
        overrideFile?.let { f ->
            java.io.File(f).takeIf { it.exists() }?.forEachLine(Charsets.UTF_8) { line ->
                val parts = line.split('\\t')
                if (parts.size > 1) m[parts[0]] = DoubleArray(parts.size - 1) { parts[it + 1].toDouble() }
            }
        }
        m
    }
    private val missed = HashSet<String>()

    private fun predict(text: String): Prediction {
        val base = model.predict(text)
        if (overrideFile == null && missFile == null) return base
        val p = override[text]
        if (p == null) {
            if (missFile != null && missed.add(text)) java.io.File(missFile).appendText(text.replace('\\n', ' ') + "\\n", Charsets.UTF_8)
            return base
        }
        return Prediction(base.labels, p, base.normalized)
    }
}

class Parse('''
a = '}\n\nclass Parse('
assert s.count(a) == 1
s = s.replace(a, hook, 1)
open(p, 'w', encoding='utf-8').write(s)
print('hooked')
