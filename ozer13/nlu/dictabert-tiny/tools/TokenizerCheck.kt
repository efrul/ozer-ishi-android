import il.ozer.assistant.dicta.DictaTokenizer
import org.json.JSONObject
import java.io.File

/**
 * בדיקה של DictaTokenizer.kt: לכל שורה ב-jsonl ({"text", "input_ids"}) - האם המזהים זהים.
 * שימוש: java -cp <out>:<kotlin-stdlib>:<json> TokenizerCheckKt <vocab.txt> <tests.jsonl> [...]
 */
fun main(args: Array<String>) {
    val tok = DictaTokenizer.load(File(args[0]))
    var n = 0
    var bad = 0
    for (path in args.drop(1)) {
        File(path).forEachLine(Charsets.UTF_8) { line ->
            if (line.isBlank()) return@forEachLine
            val o = JSONObject(line)
            val want = o.getJSONArray("input_ids").let { a -> IntArray(a.length()) { a.getInt(it) } }
            val got = tok.encode(o.getString("text"))
            n++
            if (!got.contentEquals(want)) {
                bad++
                if (bad <= 10) println("DIFF ${JSONObject.quote(o.getString("text"))}\n  want ${want.toList()}\n  got  ${got.toList()}")
            }
        }
    }
    println("$n texts, $bad different")
    if (bad > 0) kotlin.system.exitProcess(1)
}
