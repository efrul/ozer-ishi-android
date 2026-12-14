package il.ozer.assistant.nlu.cli

import il.ozer.assistant.nlu.IntentModel
import il.ozer.assistant.nlu.SlotExtractor
import il.ozer.assistant.nlu.TextNorm
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Command line used by the Python training / evaluation scripts and for manual testing. Input is UTF-8 on stdin.
 * It runs the app's own nlu package (compiled from app/src/main/java/il/ozer/assistant/nlu, see build.gradle.kts).
 *
 *   normalize            one text per line → JSON per line with every classifier normalisation variant
 *   predict  MODEL       one text per line → {"intent","conf","probs":[..]}
 *   slots    [REF_DATE]  JSON per line {"text","intent"} → {"slots":{..},"alts":{..}}
 */
fun main(args: Array<String>) {
    val cmd = args.firstOrNull() ?: usage()
    val out = System.out.bufferedWriter(Charsets.UTF_8)
    val lines = generateSequence { readLine() }
    when (cmd) {
        "normalize" -> {
            val variants = listOf(
                TextNorm.Options(true, true), TextNorm.Options(true, false),
                TextNorm.Options(false, true), TextNorm.Options(false, false),
            )
            for (line in lines) {
                val o = JSONObject()
                for (v in variants) o.put(v.key, TextNorm.forClassifier(line, v))
                out.write(o.toString()); out.newLine()
            }
        }
        "predict" -> {
            val model = File(args.getOrNull(1) ?: usage()).inputStream().use { IntentModel.load(it) }
            for (line in lines) {
                val p = model.predict(line)
                val o = JSONObject().put("intent", p.intent).put("conf", p.confidence).put("norm", p.normalized)
                    .put("probs", JSONArray(p.probs.toList()))
                out.write(o.toString()); out.newLine()
            }
        }
        "slots" -> {
            val ref = args.getOrNull(1)?.let { LocalDate.parse(it) } ?: LocalDate.now()
            val ex = SlotExtractor()
            for (line in lines) {
                val j = JSONObject(line)
                out.write(ex.extract(j.getString("text"), j.getString("intent"), ref).toJson().toString()); out.newLine()
            }
        }
        else -> usage()
    }
    out.flush()
}

private fun usage(): Nothing {
    System.err.println("usage: nlu-cli normalize | predict MODEL | slots [REF_DATE]")
    kotlin.system.exitProcess(2)
}
