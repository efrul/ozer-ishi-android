// משותף לאפליקציה ולאימון: ozer13/nlu/cli מקמפל את הקובץ הזה עצמו, כך שהנרמול, התכונות והמשבצות באימון הם הקוד שבטלפון.
// אחרי שינוי: eval_slots.py על קובצי ה-dev ו-NluTest; שינוי בנרמול או בתכונות מחייב אימון מחדש (ozer13/nlu/README.md).
package il.ozer.assistant.nlu

import org.json.JSONObject
import java.time.LocalDate

/** Slot values (strings; booleans are "true") plus alternative readings, e.g. a stop with and without ה. */
class SlotResult {
    val values = LinkedHashMap<String, String>()
    val alts = LinkedHashMap<String, MutableList<String>>()
    /** Facts about the values that are not slots themselves, e.g. time_ambiguous = "true" when AM/PM was not said. */
    val meta = LinkedHashMap<String, String>()
    operator fun set(k: String, v: String) { values[k] = v }
    operator fun get(k: String): String? = values[k]
    fun has(k: String) = k in values
    fun alt(k: String, v: String) {
        if (v.isBlank() || v == values[k]) return
        val l = alts.getOrPut(k) { mutableListOf() }
        if (v !in l) l.add(v)
    }
    /** Primary value first, then alternatives. */
    fun candidates(k: String): List<String> = listOfNotNull(values[k]) + (alts[k] ?: emptyList())
    fun toJson(): JSONObject {
        val o = JSONObject()
        val s = JSONObject(); values.forEach { (k, v) -> s.put(k, v) }
        val a = JSONObject(); alts.forEach { (k, v) -> a.put(k, v) }
        o.put("slots", s).put("alts", a)
        if (meta.isNotEmpty()) o.put("meta", JSONObject(meta as Map<*, *>))
        return o
    }
}

/**
 * Rule-based slot extraction for every intent. It runs after the classifier and is conditioned on the intent.
 * Order inside an intent matters: dates, times, numbers and fixed phrases are taken first and marked as used,
 * so that free-text slots (stop, place, contact, task, message, query) are built from what is left.
 */
class SlotExtractor {

    fun extract(text: String, intent: String, ref: LocalDate = LocalDate.now()): SlotResult {
        val u = Utt(text)
        val r = SlotResult()
        when (intent) {
            "GET_DEPARTURES" -> departures(u, r, ref)
            "FIND_ROUTE" -> route(u, r, ref)
            "NEARBY_STOPS" -> nearby(u, r)
            "SEARCH_STOP" -> searchStop(u, r)
            "LINE_INFO" -> lineInfo(u, r)
            "LINE_SCHEDULE" -> schedule(u, r, ref)
            "TRANSIT_DIAL" -> dial(u, r)
            "OPEN_APP" -> openApp(u, r)
            "MAKE_CALL" -> call(u, r)
            "SEND_SMS" -> sms(u, r)
            "SET_ALARM" -> alarm(u, r, ref)
            "SET_REMINDER" -> reminder(u, r, ref)
            "SET_TIMER" -> u.findDuration()?.let { r["duration"] = it.value.toString(); u.mark(it) }
            "GET_TIME_DATE" -> timeDate(u, r, ref)
            "TOGGLE_WIFI", "TOGGLE_BLUETOOTH", "FLASHLIGHT" -> toggle(u, r)
            "SET_VOLUME" -> volume(u, r)
            "WEATHER_QUERY" -> weather(u, r, ref)
            "WEB_SEARCH" -> webSearch(u, r)
        }
        return r
    }

    // =================================================================== shared pieces

    private fun putTime(r: SlotResult, t: Span<TimeVal>) {
        r["time"] = t.value.format()
        if (!t.value.known) r.meta["time_ambiguous"] = "true" else r.meta.remove("time_ambiguous")
    }

    /** Text of words [a, b) with [prefix] removed from the first word; ל/ב/כ swallow ה, so "ה"+stem is an alternative. */
    private fun putName(u: Utt, r: SlotResult, slot: String, a: Int, b: Int, prefix: String) {
        if (b <= a) return
        val first = u.w[a].removePrefix(prefix).trimStart('-')
        val rest = if (b > a + 1) " " + u.text(a + 1, b) else ""
        val v = first + rest
        r[slot] = v
        if (prefix.isNotEmpty() && prefix.last() in "לבכ" && !first.startsWith("ה")) r.alt(slot, "ה$v")
        if (prefix.isEmpty() && first.startsWith("ה") && first.length > 3) r.alt(slot, v.substring(1))
        u.mark(a, b)
    }

    private fun isNameStem(stem: String): Boolean =
        stem.length >= 2 && stem !in NOT_NAME_STEMS && !HebrewNumbers.isNumberWord(stem) && !stem.all { it.isDigit() || it == '-' }

    /** End of a name starting at [start]. */
    private fun nameEnd(
        u: Utt, start: Int, max: Int = 5, stopAtLamed: Boolean = false, stopAtMem: Boolean = false,
        allowNumbers: Boolean = false, extraStops: Set<String> = emptySet(),
    ): Int {
        var e = start
        while (e < u.n && e - start < max && u.free(e)) {
            val w = u.w[e]
            if (e > start) {
                if (w in BOUNDARY || w in extraStops || isClauseStart(w) || w in CONSTRUCT_HEADS || w in DEF_HEADS) break
                val num = u.nums[e]
                if (num != null && !(allowNumbers && !num.fromWords && num.digits.length <= 3) && w !in NAME_LETTERS) break
                if (stopAtLamed && w.length >= 3 && w[0] == 'ל' && w !in LAMED_NAME_WORDS) break
                if (stopAtMem && w.length >= 3 && w[0] == 'מ' && w !in MEM_NAME_WORDS) break
            }
            e++
            val p = u.punct(e - 1)
            if (p != null && p != '\'' && p != '"' && p != '-') break
        }
        return e
    }

    private fun isClauseStart(w: String): Boolean =
        w in CLAUSE_STARTS || (w.length >= 5 && w.startsWith("שת") && w !in SHIN_WORDS) || (w.length >= 4 && w.startsWith("ות"))

    /** The prefix ([prefixes]) of word [i] if the rest of it starts a name: לבית וגן → ל; but בית (a name word), לוקחים (a verb) → null. */
    private fun namePrefixAt(u: Utt, i: Int, prefixes: List<String>): String? {
        if (!u.free(i)) return null
        val w = u.w[i]
        for (p in prefixes) {
            if (w.length < p.length + 2 || !w.startsWith(p)) continue
            val stem = w.substring(p.length).trimStart('-')
            if (stem == "תחנת" && u.word(i + 1) == "הרכבת") return p
            if ((stem == "התחנה" || stem == "תחנה") && u.word(i + 1) in setOf("המרכזית", "מרכזית")) return p
        }
        if (w in NOT_NAME_TOKENS || w in ROOT_WORDS) return null
        if (w == "מהר" && (u.word(i + 1) == null || !u.free(i + 1) || u.word(i + 1) in BOUNDARY || u.word(i - 1) == "הכי")) return null
        for (p in prefixes) {
            if (w.length < p.length + 2 || !w.startsWith(p)) continue
            val stem = w.substring(p.length).trimStart('-')
            if (u.isProtected(i)) return p
            if (u.nums[i] != null) continue
            if (isNameStem(stem)) return p
        }
        return null
    }

    /** True if word [k] (no prefix) can begin a name. */
    private fun nameStartsAt(u: Utt, k: Int): Boolean {
        val w = u.word(k) ?: return false
        if (!u.free(k)) return false
        if (u.isProtected(k)) return true
        if (w == "תחנת" && u.word(k + 1) == "הרכבת") return true
        if (w == "התחנה" && u.word(k + 1) in setOf("המרכזית", "מרכזית")) return true
        return isNameStem(w) && w !in NOT_NAME_TOKENS && w !in BOUNDARY && !isClauseStart(w)
    }

    /** First free word in [from, until), in sentence order, carrying one of [prefixes] and starting a name. */
    private fun prefixed(u: Utt, prefixes: List<String>, from: Int = 0, until: Int = u.n): Pair<Int, String>? {
        for (i in from until minOf(until, u.n)) namePrefixAt(u, i, prefixes)?.let { return i to it }
        return null
    }

    private fun phraseAt(u: Utt, phrases: List<List<String>>): Pair<Int, Int>? {
        for (i in 0 until u.n) for (p in phrases) if (u.at(i, p) && (i until i + p.size).all { u.free(it) }) return i to i + p.size
        return null
    }

    private fun display(u: Utt, r: SlotResult) {
        var screen = false
        for (i in 0 until u.n) {
            val w = u.w[i]
            if (w in SCREEN_WORDS) { screen = true; u.mark(i, i + 1) }
            if (w == "על" && u.word(i + 1) in setOf("המפה", "המסך")) { screen = true; u.mark(i, i + 2) }
            if (w in OPEN_VERBS) { screen = true; u.mark(i, i + 1) }
            if (w == "קח" && u.word(i + 1) == "אותי") { screen = true; u.mark(i, i + 2) }
            if (w in NAV_VERBS && u.word(i + 1)?.let { it in SCREEN_WORDS || it == "אותי" } == true) { screen = true; u.mark(i, i + 1) }
        }
        if (screen) r["display"] = "screen"
    }

    private fun realtime(u: Utt, r: SlotResult) {
        val rt = u.containsPhrase("כבר עבר") >= 0 || u.containsPhrase("עבר כבר") >= 0 || u.containsPhrase("בזמן אמת") >= 0 ||
            u.containsPhrase("כבר יצא") >= 0 || u.containsPhrase("יצא כבר") >= 0 || u.has(*REALTIME_WORDS)
        if (rt) r["realtime"] = "true"
    }

    /** A line id at word [i]: digits (71, 5א), words (שבעים ואחת) and a separately spoken letter (חמש א). */
    private fun lineAt(u: Utt, i: Int, prefixes: Set<String>): Pair<String, Int>? {
        if (!u.free(i)) return null
        val x = u.nums[i] ?: return null
        if (x.prefix !in prefixes) return null
        if (x.value <= 0 || x.value > 999 || (!x.fromWords && x.digits.length > 3)) return null
        if (u.word(x.end) in NOT_AFTER_LINE) return null
        var v = x.value.toString() + x.suffix
        var end = x.end
        if (x.suffix.isEmpty()) when (u.word(end)) {
            "א", "א'", "אלף" -> { v += "א"; end++ }
            "ב'", "בית" -> if (u.word(end) == "ב'" || x.fromWords) { v += "ב"; end++ }
        }
        return v to end
    }

    /** Finds the line; returns the index after it, or -1. */
    private fun findLine(u: Utt, r: SlotResult, bare: Boolean = true): Int {
        phraseAt(u, CONTEXT_LINE)?.let { (a, b) -> r["line"] = "@CONTEXT"; u.mark(a, b); return b }
        for (i in 0 until u.n) {
            if (!u.free(i) || u.w[i] !in LINE_HEADS) continue
            var k = i + 1
            if (u.word(k) in setOf("מספר", "מס'", "מס")) k++
            lineAt(u, k, setOf("", "ה"))?.let { (v, e) -> r["line"] = v; u.mark(i, e); return e }
        }
        for (i in 0 until u.n) {
            val x = u.nums[i]
            if (x != null && x.fromWords && x.value <= 2) continue // השני, האחד: ordinals, not lines
            lineAt(u, i, setOf("ה", "וה", "שה", "מה"))?.let { (v, e) -> r["line"] = v; u.mark(i, e); return e }
        }
        if (bare) for (i in 0 until u.n) lineAt(u, i, setOf("", "ו", "ש", "כש"))?.let { (v, e) -> r["line"] = v; u.mark(i, e); return e }
        return -1
    }

    /** Digits of a code or phone written with digits or spoken one digit at a time. */
    private fun digitRun(u: Utt, k: Int): Pair<String, Int>? {
        val x = u.nums.getOrNull(k) ?: return null
        if (!u.free(k)) return null
        if (!x.fromWords) {
            var digits = x.digits
            var e = x.end
            // 050 123 4567
            while (e < u.n && u.free(e) && u.nums[e]?.let { !it.fromWords && it.prefix.isEmpty() && it.suffix.isEmpty() } == true &&
                digits.length < 10) { digits += u.nums[e]!!.digits; e = u.nums[e]!!.end }
            return digits to e
        }
        val sb = StringBuilder()
        var e = k
        while (e < u.n && u.free(e)) {
            val y = u.nums[e] ?: break
            if (e > k && y.prefix.isNotEmpty() && y.prefix != "ו") break
            if (y.value > 99) break
            sb.append(y.value)
            e = y.end
        }
        return if (sb.length >= 2) sb.toString() to e else null
    }

    private fun findStopCode(u: Utt, r: SlotResult): Boolean {
        for (i in 0 until u.n) {
            if (!u.free(i) || u.w[i] !in CODE_CUES) continue
            var k = i + 1
            while (u.word(k) in setOf("מספר", "מס'", "מס", "קוד", "תחנה", "שמספרה", "שהקוד", "עם")) k++
            val d = digitRun(u, k) ?: continue
            if (d.first.length in 2..6) {
                r["stop_code"] = d.first; u.mark(i, d.second); return true
            }
        }
        for (i in 0 until u.n) {
            val x = u.nums[i] ?: continue
            if (u.free(i) && !x.fromWords && x.digits.length in 4..6 && x.suffix.isEmpty() && x.prefix in setOf("", "ב", "ל", "מ", "ה")) {
                r["stop_code"] = x.digits; u.mark(i, x.end); return true
            }
        }
        return false
    }

    private fun findCount(u: Utt, r: SlotResult) {
        for (i in 0 until u.n) {
            val x = u.nums[i] ?: continue
            if (!u.free(i) || x.value !in 1..10 || x.suffix.isNotEmpty() || x.prefix.isNotEmpty()) continue
            if (u.word(x.end) in COUNT_NOUNS) { r["count"] = x.value.toString(); u.mark(i, x.end + 1); return }
        }
    }

    // ---------------------------------------------------------------- stops

    /** תחנת X, התחנה של/בשם/שנקראת X, בתחנה ב-X, התחנה המרכזית. */
    private fun stopByHead(u: Utt, r: SlotResult, allowBareHead: Boolean = false): Boolean {
        for (i in 0 until u.n) {
            if (!u.free(i)) continue
            val w = u.w[i]
            if (w in CONSTRUCT_HEADS) {
                val e = nameEnd(u, i + 1, stopAtLamed = true)
                if (e > i + 1 && nameStartsAt(u, i + 1)) { putName(u, r, "stop", i + 1, e, ""); u.mark(i, i + 1); return true }
            }
            if (w in DEF_HEADS) {
                val nx = u.word(i + 1) ?: continue
                if (nx in setOf("המרכזית", "מרכזית")) {
                    r["stop"] = "התחנה המרכזית"; r.alt("stop", "תחנה מרכזית"); u.mark(i, i + 2)
                    if (u.word(i + 2) == "החדשה") u.mark(i + 2, i + 3)
                    return true
                }
                var k = i + 1
                if (nx in NAMING_WORDS) {
                    k++
                    if (u.word(k) in setOf("לה", "לו")) k++
                    if (u.word(k) == "של") k++
                    val e = nameEnd(u, k, stopAtLamed = true)
                    if (e > k && u.free(k)) { putName(u, r, "stop", k, e, ""); u.mark(i, k); return true }
                    continue
                }
                if (nx == "ליד" || nx == "על" && u.word(i + 2) == "יד") {
                    k = if (nx == "ליד") i + 2 else i + 3
                    val e = nameEnd(u, k, stopAtLamed = true)
                    if (e > k && u.free(k) && isNameStem(u.w[k])) { putName(u, r, "stop", k, e, ""); u.mark(i, k); return true }
                    continue
                }
                if (namePrefixAt(u, i + 1, listOf("ב")) != null) {
                    val e = nameEnd(u, i + 1, stopAtLamed = true)
                    putName(u, r, "stop", i + 1, e, "ב"); u.mark(i, i + 1); return true
                }
                if (allowBareHead && u.free(i + 1) && isNameStem(nx) && nx !in NOT_NAME_TOKENS && nx !in BOUNDARY && !isClauseStart(nx)) {
                    val e = nameEnd(u, i + 1, stopAtLamed = true)
                    putName(u, r, "stop", i + 1, e, ""); u.mark(i, i + 1); return true
                }
            }
        }
        return false
    }

    private fun stopRef(u: Utt, r: SlotResult): Boolean {
        phraseAt(u, CONTEXT_STOP)?.let { (a, b) -> r["stop"] = "@CONTEXT"; u.mark(a, b); return true }
        phraseAt(u, HERE_STOP)?.let { (a, b) -> r["stop"] = "@HERE"; u.mark(a, b); return true }
        for (i in 0 until u.n) {
            if (u.free(i) && u.w[i] in BARE_STOP) {
                val nx = u.word(i + 1)
                if (nx == null || !u.free(i + 1) || nx in BOUNDARY || u.punct(i) != null || isClauseStart(nx)) {
                    r["stop"] = "@HERE"; u.mark(i, i + 1); return true
                }
            }
        }
        return false
    }

    /** "מ X", "ב X", "ל X" (first in sentence order) after the rest has been taken. */
    private fun stopByPrefix(u: Utt, r: SlotResult, order: List<String> = listOf("מ", "ב", "ל")): Boolean {
        val (i, pre) = prefixed(u, order) ?: return false
        val e = nameEnd(u, i, stopAtLamed = pre == "מ")
        putName(u, r, "stop", i, e, pre)
        if (pre == "מ" && !r.has("direction")) {
            // "מסילבר לגילה": the rest is the direction
            val d = prefixed(u, listOf("ל"), e, e + 1)
            if (d != null) putName(u, r, "direction", d.first, nameEnd(u, d.first), "ל")
        }
        return true
    }

    /** "עוד כמה דקות 480 להדסה עין כרם", "עד איזה שעה יש 21 להר נוף": a destination right after the line, no arrival verb. */
    private fun directionAfterLine(u: Utt, r: SlotResult, lineEnd: Int) {
        if (r.has("direction") || lineEnd < 0 || u.w.any { it in ARRIVE_VERBS }) return
        prefixed(u, listOf("ל"), lineEnd, lineEnd + 1)?.let { (i, p) -> putName(u, r, "direction", i, nameEnd(u, i), p) }
    }

    private fun findDirection(u: Utt, r: SlotResult) {
        for (i in 0 until u.n) {
            if (!u.free(i)) continue
            val w = u.w[i]
            if (w in DIRECTION_HEADS) {
                var k = i + 1
                if (u.word(k) == "של") k++
                val e = nameEnd(u, k)
                if (e > k && u.free(k)) { putName(u, r, "direction", k, e, ""); u.mark(i, k); return }
            }
            if (w in DIRECTION_VERBS) {
                val d = prefixed(u, listOf("ל"), i + 1, i + 2) ?: continue
                putName(u, r, "direction", d.first, nameEnd(u, d.first), "ל"); u.mark(i, i + 1); return
            }
        }
    }

    // =================================================================== transit intents

    private fun departures(u: Utt, r: SlotResult, ref: LocalDate) {
        display(u, r); realtime(u, r)
        findStopCode(u, r)
        u.findDate(ref)?.let { r["date"] = it.value; u.mark(it) }
        findCount(u, r)
        u.findTime(allowBare = false, allowLamed = false)?.let { putTime(r, it); u.mark(it) }
        findDirection(u, r)
        directionAfterLine(u, r, findLine(u, r))
        if (!stopByHead(u, r) && !stopRef(u, r)) stopByPrefix(u, r)
    }

    private fun lineInfo(u: Utt, r: SlotResult) {
        display(u, r)
        findDirection(u, r)
        findLine(u, r)
        for (i in 0 until u.n) {
            if (u.w[i] !in VIA_VERBS) continue
            var k = i + 1
            while (k < u.n && u.w[k] in setOf("גם", "בכלל", "גם כן", "בסוף")) k++
            val nx = u.word(k) ?: continue
            when {
                nx in setOf("דרך", "ליד", "עד", "אל") -> {
                    val e = nameEnd(u, k + 1)
                    if (e > k + 1) { putName(u, r, "via", k + 1, e, ""); return }
                }
                else -> {
                    val p = prefixed(u, listOf("ל", "ב"), k, k + 1)
                    if (p != null) { putName(u, r, "via", p.first, nameEnd(u, p.first), p.second); return }
                }
            }
        }
    }

    private fun schedule(u: Utt, r: SlotResult, ref: LocalDate) {
        display(u, r)
        u.findDate(ref)?.let { r["date"] = it.value; u.mark(it) }
        val which = when {
            FIRST_PHRASES.any { u.containsPhrase(it) >= 0 } || u.w.withIndex().any { (i, w) -> u.free(i) && w in FIRST_WORDS } -> "first"
            LAST_PHRASES.any { u.containsPhrase(it) >= 0 } || u.w.withIndex().any { (i, w) -> u.free(i) && w in LAST_WORDS } -> "last"
            ALL_PHRASES.any { u.containsPhrase(it) >= 0 } || u.w.any { it in ALL_WORDS } -> "all"
            else -> null
        }
        which?.let { r["which"] = it }
        for (i in 0 until u.n) if (u.w[i] in FIRST_WORDS || u.w[i] in LAST_WORDS || u.w[i] in ALL_WORDS) u.mark(i, i + 1)
        for (ph in FIRST_PHRASES + LAST_PHRASES + ALL_PHRASES) {
            val a = u.containsPhrase(ph); if (a >= 0) u.mark(a, a + ph.split(' ').size)
        }
        findStopCode(u, r)
        findDirection(u, r)
        directionAfterLine(u, r, findLine(u, r))
        if (!stopByHead(u, r) && !stopRef(u, r)) stopByPrefix(u, r, listOf("מ", "ב"))
        // "האוטובוס האחרון הלילה לגילה": in a timetable question ל X is the direction
        if (!r.has("direction")) prefixed(u, listOf("ל"))?.let { (i, p) -> putName(u, r, "direction", i, nameEnd(u, i), p) }
    }

    private fun dial(u: Utt, r: SlotResult) {
        for (i in 0 until u.n) if (u.w[i] in DIAL_NOISE) u.mark(i, i + 1)
        findStopCode(u, r)
        findLine(u, r)
        if (!stopByHead(u, r) && !stopRef(u, r)) stopByPrefix(u, r, listOf("ל", "ב", "מ"))
    }

    private fun searchStop(u: Utt, r: SlotResult) {
        display(u, r)
        if (findStopCode(u, r)) return
        if (stopByHead(u, r, allowBareHead = true)) return
        if (stopRef(u, r)) return
        // "איפה נמצא X", "תמצא לי את X", "מה הקוד של X"
        for (i in 0 until u.n) {
            if (u.w[i] !in SEARCH_VERBS) continue
            var k = i + 1
            while (k < u.n && u.w[k] in SEARCH_FILLERS) k++
            if (k < u.n && u.free(k)) {
                val e = nameEnd(u, k)
                if (e > k && isNameStem(u.w[k])) { putName(u, r, "stop", k, e, ""); return }
            }
        }
        stopByPrefix(u, r, listOf("ב", "ל", "מ"))
    }

    private fun route(u: Utt, r: SlotResult, ref: LocalDate) {
        display(u, r)
        u.findDate(ref)?.let { r["date"] = it.value; u.mark(it) }
        val t = u.findTime(allowBare = false, allowLamed = false)
        if (t != null) {
            putTime(r, t); u.mark(t)
            val arriveVerb = u.w.any { it in ARRIVE_BY_VERBS }
            val departVerb = u.w.any { it in DEPART_VERBS }
            if (t.cue == "by" || (arriveVerb && !departVerb)) r["arrive_by"] = "true"
        }
        phraseAt(u, HERE_FROM)?.let { (a, b) -> r["from"] = "@HERE"; u.mark(a, b) }
        phraseAt(u, HOME_FROM)?.let { (a, b) -> r["from"] = "@HOME"; u.mark(a, b) }
        phraseAt(u, WORK_FROM)?.let { (a, b) -> r["from"] = "@WORK"; u.mark(a, b) }
        phraseAt(u, HOME_TO)?.let { (a, b) -> r["to"] = "@HOME"; u.mark(a, b) }
        phraseAt(u, WORK_TO)?.let { (a, b) -> r["to"] = "@WORK"; u.mark(a, b) }
        for (i in 0 until u.n) {
            if (u.free(i) && u.w[i] == "לבית" && (u.word(i + 1) == null || u.word(i + 1) in BOUNDARY || !u.free(i + 1))) {
                if (!r.has("to")) { r["to"] = "@HOME"; u.mark(i, i + 1) }
            }
        }
        for (i in 0 until u.n) if (u.free(i) && u.w[i] in ROUTE_NOISE) u.mark(i, i + 1)
        // "להיות ב X": the destination
        if (!r.has("to")) for (i in 0 until u.n) {
            if (u.w[i] in setOf("להיות", "אהיה", "שאהיה", "נהיה")) {
                prefixed(u, listOf("ב"), i + 1, i + 2)?.let { (k, p) -> putName(u, r, "to", k, nameEnd(u, k, stopAtMem = true, allowNumbers = true), p) }
                if (r.has("to")) break
            }
        }
        // "מ X ל Y" and "ל Y מ X", in sentence order
        var i = 0
        while (i < u.n && (!r.has("from") || !r.has("to"))) {
            val want = listOfNotNull(if (!r.has("from")) "מ" else null, if (!r.has("to")) "ל" else null)
            val pre = namePrefixAt(u, i, want)
            if (pre == null) { i++; continue }
            if (pre == "מ") {
                val e = nameEnd(u, i, stopAtLamed = true, allowNumbers = true)
                putName(u, r, "from", i, e, pre); i = e
            } else {
                val e = nameEnd(u, i, stopAtMem = true, allowNumbers = true)
                putName(u, r, "to", i, e, pre); i = e
            }
        }
        if (!r.has("to")) for (k in 0 until u.n) {
            if (u.free(k) && u.w[k] in setOf("אל", "עד") && nameStartsAt(u, k + 1)) {
                putName(u, r, "to", k + 1, nameEnd(u, k + 1, stopAtMem = true, allowNumbers = true), ""); u.mark(k, k + 1); break
            }
        }
    }

    private fun nearby(u: Utt, r: SlotResult) {
        display(u, r)
        phraseAt(u, NEAR_HOME)?.let { (a, b) -> r["place"] = "@HOME"; u.mark(a, b); return }
        phraseAt(u, NEAR_WORK)?.let { (a, b) -> r["place"] = "@WORK"; u.mark(a, b); return }
        for (i in 0 until u.n) {
            if (!u.free(i)) continue
            val w = u.w[i]
            var k = -1
            when {
                w in NEAR_HEADS -> k = i + 1
                w == "על" && u.word(i + 1) == "יד" -> k = i + 2
                w in setOf("קרוב", "קרובות", "קרובה", "קרובים", "הקרוב", "הקרובה", "הקרובות", "הקרובים", "סמוך", "צמוד") &&
                    namePrefixAt(u, i + 1, listOf("ל")) != null -> {
                    val e = nameEnd(u, i + 1, allowNumbers = true)
                    putName(u, r, "place", i + 1, e, "ל"); u.mark(i, i + 1); return
                }
            }
            if (k < 0) continue
            if (u.word(k) == "של") k++
            val nx = u.word(k)
            if (nx == null || nx in HERE_WORDS || !nameStartsAt(u, k)) continue
            putName(u, r, "place", k, nameEnd(u, k, allowNumbers = true), ""); u.mark(i, k); return
        }
        phraseAt(u, HERE_NEAR)?.let { (a, b) -> r["place"] = "@HERE"; u.mark(a, b); return }
        if (u.w.withIndex().any { (i, w) -> u.free(i) && w in HERE_WORDS }) { r["place"] = "@HERE"; return }
        // "אילו תחנות יש ברמות"
        val ti = (0 until u.n).firstOrNull { u.w[it] in setOf("תחנות", "התחנות", "תחנה") }
        if (ti != null) prefixed(u, listOf("ב"), ti + 1)?.let { (i, p) -> putName(u, r, "place", i, nameEnd(u, i, allowNumbers = true), p) }
    }

    // =================================================================== device intents

    private fun alarm(u: Utt, r: SlotResult, ref: LocalDate) {
        u.findRelative()?.let { r["in"] = it.value.toString(); u.mark(it) }
        u.findDate(ref)?.let { r["date"] = it.value; u.mark(it) }
        if (!r.has("in")) u.findTime(allowBare = true)?.let { putTime(r, it); u.mark(it) }
    }

    private fun reminder(u: Utt, r: SlotResult, ref: LocalDate) {
        u.findRelative()?.let { r["in"] = it.value.toString(); u.mark(it) }
        u.findDate(ref, allowLamed = false)?.let { r["date"] = it.value; u.mark(it) }
        if (!r.has("in")) u.findTime(allowBare = false, allowLamed = false)?.let { putTime(r, it); u.mark(it) }
        // the task starts after the last reminder cue word ("תזכיר לי", "שלא אשכח", "תזכורת"), else after the lead words
        val cue = (0 until minOf(u.n, 8)).lastOrNull { u.w[it] in REMINDER_CUES || (u.w[it].startsWith("ש") && u.w[it].substring(1) in REMINDER_CUES) }
        var i = if (cue != null) cue + 1 else 0
        if (cue != null) while (i < u.n && (u.used[i] || u.w[i] in setOf("לי", "לנו", "בבקשה", "ש", "על", "חדשה"))) i++
        if (cue != null && i < u.n && u.w[i] == "על") i++
        if (cue == null) while (i < u.n && (u.used[i] || u.w[i] in REMINDER_LEAD)) i++
        val words = (i until u.n).filter { u.free(it) && !(it == u.n - 1 && u.w[it] in TRAILING_POLITE) }.map { u.w[it] }.toMutableList()
        if (words.isEmpty()) return
        var task = words.joinToString(" ")
        val first = words[0]
        when {
            first == "על" || first == "את" -> { r["task"] = words.drop(1).joinToString(" "); r.alt("task", task); return }
            first.length >= 3 && first[0] == 'ש' && first !in SHIN_WORDS -> {
                r["task"] = (listOf(first.substring(1)) + words.drop(1)).joinToString(" "); r.alt("task", task); return
            }
        }
        r["task"] = task
    }

    private fun timeDate(u: Utt, r: SlotResult, ref: LocalDate) {
        val what = when {
            u.w.any { it in setOf("עברי", "העברי", "עברית", "בעברית") } -> "hebrew_date"
            u.w.any { it in setOf("תאריך", "התאריך", "בתאריך", "תאריכים") } -> "date"
            u.containsPhrase("איזה יום") >= 0 || u.containsPhrase("איזו יום") >= 0 || u.containsPhrase("יום בשבוע") >= 0 ||
                u.containsPhrase("היום בשבוע") >= 0 -> "weekday"
            u.w.any { it in setOf("השעה", "שעה", "שעון", "השעון", "שעות") } -> "time"
            else -> null
        }
        what?.let { r["what"] = it }
        val d = u.findDate(ref)
        if (d != null && !(d.value == "today" && u.w[d.start] == "היום" && what == "weekday" && u.containsPhrase("איזה יום היום") >= 0)) r["date"] = d.value
    }

    private fun toggle(u: Utt, r: SlotResult) {
        for (w in u.w) {
            if (w in ON_WORDS) { r["state"] = "on"; return }
            if (w in OFF_WORDS) { r["state"] = "off"; return }
        }
        if (listOf("תעשה אור", "תעשי אור", "תן אור", "תני אור", "תנו אור", "צריך אור", "צריכה אור").any { u.containsPhrase(it) >= 0 }) r["state"] = "on"
    }

    private fun volume(u: Utt, r: SlotResult) {
        for (i in 0 until u.n) {
            val x = u.nums[i] ?: continue
            if (x.value !in 0..100 || x.suffix.isNotEmpty()) continue
            val nx = u.word(x.end)
            if (nx in setOf("אחוז", "אחוזים", "%") || u.w[i].endsWith("%")) { r["level"] = x.value.toString(); u.mark(i, x.end + 1); break }
            if (u.word(i - 1) in setOf("לרמה", "לעוצמה", "רמה", "עוצמה", "לשלב") || (x.prefix == "ל" && nx == null && x.value <= 15)) {
                r["level"] = x.value.toString(); u.mark(i, x.end); break
            }
        }
        if (!r.has("level") && (u.containsPhrase("לחצי") >= 0 || u.has("לחצי"))) r["level"] = "50"
        val downPhrase = listOf("יותר חלש", "חלש יותר", "יותר בשקט", "יותר נמוך", "נמוך יותר", "פחות חזק", "פחות רועש").any { u.containsPhrase(it) >= 0 }
        val upPhrase = listOf("יותר חזק", "חזק יותר", "יותר רועש", "יותר גבוה", "גבוה יותר").any { u.containsPhrase(it) >= 0 }
        val dir = when {
            r.has("level") -> "set"
            u.w.any { it in MUTE_WORDS } || u.containsPhrase("בלי קול") >= 0 || u.containsPhrase("מצב שקט") >= 0 -> "mute"
            u.w.any { it in VIBRATE_WORDS } -> "vibrate"
            u.w.any { it in MAX_WORDS } || u.containsPhrase("הכי חזק") >= 0 || u.containsPhrase("עד הסוף") >= 0 -> "max"
            downPhrase -> "down"
            upPhrase -> "up"
            u.w.any { it in DOWN_WORDS } -> "down"
            u.w.any { it in UP_WORDS } -> "up"
            else -> null
        }
        dir?.let { r["vol_dir"] = it }
        for ((stream, words) in STREAMS) if (u.w.any { it in words } || words.any { it.contains(' ') && u.containsPhrase(it) >= 0 }) { r["stream"] = stream; break }
    }

    private fun weather(u: Utt, r: SlotResult, ref: LocalDate) {
        val now = phraseAt(u, listOf(listOf("עכשיו"), listOf("כרגע"), listOf("בחוץ", "עכשיו")))
        val d = u.findDate(ref)
        when {
            d != null -> {
                u.mark(d)
                r["when"] = when (d.value) {
                    "today" -> if (u.w[d.start] in setOf("הלילה", "הערב")) "tonight" else "today"
                    "day_after" -> Utt.weekdayCode(ref.plusDays(2).dayOfWeek)
                    else -> if (d.value.length == 10) runCatching { Utt.weekdayCode(LocalDate.parse(d.value).dayOfWeek) }.getOrDefault(d.value) else d.value
                }
            }
            u.has("בלילה", "בערב") -> r["when"] = "tonight"
            now != null -> r["when"] = "now"
        }
        now?.let { (a, b) -> u.mark(a, b) }
        for (i in 0 until u.n) if (u.w[i] in WEATHER_NOISE) u.mark(i, i + 1)
        val p = prefixed(u, listOf("ב", "ל")) ?: return
        putName(u, r, "place", p.first, nameEnd(u, p.first), p.second)
    }

    private fun webSearch(u: Utt, r: SlotResult) {
        var i = 0
        var cue = false
        while (i < u.n && (u.w[i] in SEARCH_LEAD || (i > 0 && u.w[i] in SEARCH_LEAD_LATE && cue))) {
            if (u.w[i] in SEARCH_CUE_VERBS) cue = true
            i++
        }
        if (!cue) i = 0
        val words = (i until u.n).map { u.w[it] }.toMutableList()
        while (words.isNotEmpty() && (words.last() in TRAILING_POLITE || words.last() in SEARCH_TRAIL)) words.removeAt(words.size - 1)
        if (words.isEmpty()) return
        r["query"] = words.joinToString(" ")
    }

    private fun openApp(u: Utt, r: SlotResult) {
        var best: Triple<Int, Int, String>? = null
        for (i in 0 until u.n) for ((alias, id) in APP_ALIASES) {
            val parts = alias.split(' ')
            if (i + parts.size > u.n) continue
            var ok = true
            for (k in parts.indices) {
                val w = u.w[i + k]
                val a0 = parts[0]
                val m = if (k == 0) (w == a0 || (w.length > a0.length && w.endsWith(a0) &&
                    w.substring(0, w.length - a0.length) in setOf("ל", "ב", "ה", "את", "ול", "וה")) ||
                    (a0.startsWith("ה") && a0.length > 3 && (w == "ל" + a0.substring(1) || w == "ב" + a0.substring(1)))) else w == parts[k]
                if (!m) { ok = false; break }
            }
            if (ok && (best == null || parts.size > best.second - best.first)) best = Triple(i, i + parts.size, id)
        }
        if (best != null) { r["app"] = best.third; return }
        for (i in 0 until u.n) {
            if (u.w[i] !in APP_VERBS) continue
            var k = i + 1
            while (k < u.n && u.w[k] in APP_FILLERS) k++
            if (k >= u.n) return
            val e = nameEnd(u, k, max = 3)
            val w = u.w[k]
            val pre = if (u.w[i] in setOf("תיכנס", "להיכנס", "תכנס", "תיכנסי", "תעבור", "תעבור") && w.startsWith("ל") && w.length > 3) "ל" else ""
            putName(u, r, "app", k, maxOf(e, k + 1), pre)
            r.alts.remove("app")
            return
        }
    }

    // ---------------------------------------------------------------- calls and messages

    private val PHONE_RE = Regex("^(ל|למספר|ב|מ)?-?(0\\d{1,2})-?(\\d{3})-?(\\d{4})$")

    private fun findPhone(u: Utt, r: SlotResult): Boolean {
        for (i in 0 until u.n) {
            if (!u.free(i)) continue
            PHONE_RE.matchEntire(u.w[i])?.let { m ->
                r["phone"] = m.groupValues[2] + m.groupValues[3] + m.groupValues[4]; u.mark(i, i + 1)
                if (u.word(i - 1) in setOf("למספר", "מספר", "המספר", "במספר")) u.mark(i - 1, i)
                return true
            }
            val d = digitRun(u, i) ?: continue
            val digits = d.first
            if (digits.length in 9..10 && digits.startsWith("0") || digits.length in 3..5 && u.word(i - 1) in setOf("למספר", "מספר", "המספר")) {
                r["phone"] = digits; u.mark(i, d.second)
                if (u.word(i - 1) in setOf("למספר", "מספר", "המספר", "במספר")) u.mark(i - 1, i)
                return true
            }
        }
        return false
    }

    /** The contact: first ל/אל-word after the verb (or את after תעדכן / תשאל); a title keeps the next words. */
    private fun findContact(u: Utt, r: SlotResult, verbs: Set<String>, until: Int = u.n): Int {
        phraseAt(u, CONTACT_CONTEXT)?.let { (a, b) -> r["contact"] = "@CONTEXT"; u.mark(a, b); return b }
        val vi = (0 until u.n).firstOrNull { u.w[it] in verbs } ?: -1
        for (i in maxOf(vi + 1, 0) until minOf(until, u.n)) {
            if (!u.free(i)) continue
            val w = u.w[i]
            if (w in CONTACT_SKIP) continue
            if (w == "לבית" && (u.word(i + 1) == null || u.word(i + 1) in BOUNDARY)) { r["contact"] = "@HOME"; u.mark(i, i + 1); return i + 1 }
            var a = i
            var pre = ""
            when {
                w == "אל" || (w == "את" && vi >= 0 && u.w[vi] in ACC_VERBS) -> a = i + 1
                w.length >= 3 && w[0] == 'ל' && w !in NOT_NAME_TOKENS -> pre = "ל"
                else -> continue
            }
            if (a >= u.n || !u.free(a)) continue
            val stem = u.w[a].removePrefix(pre)
            if (stem.length < 2 || stem in NOT_NAME_STEMS || HebrewNumbers.isNumberWord(stem)) continue
            val titled = stem in TITLES
            val maxLen = if (titled) 3 else 2
            var e = a + 1
            while (e < u.n && e - a < maxLen && u.free(e) && u.punct(e - 1) == null) {
                val nx = u.w[e]
                if (nx in CONTACT_STOP || isClauseStart(nx)) break
                if (nx == "שלי" || nx == "שלנו") { e++; break }
                if (nx.length > 2 && nx[0] == 'ש' && nx !in SHIN_WORDS) break
                if (nx == "של") { if (e + 1 < u.n && u.free(e + 1)) { e += 2; continue } else break }
                if (u.nums[e] != null) break
                if (!titled && nx.length >= 2 && nx[0] in "למבו" && nx !in SURNAMES) break
                e++
            }
            if (e < u.n && u.free(e) && (u.w[e] == "שלי" || u.w[e] == "שלנו") && u.punct(e - 1) == null) e++
            putName(u, r, "contact", a, e, pre)
            val v = r["contact"]!!
            for (poss in listOf(" שלי", " שלנו")) if (v.endsWith(poss)) {
                val base = v.removeSuffix(poss)
                r.alt("contact", base)
                if (!base.startsWith("ה")) r.alt("contact", "ה$v")
            }
            return e
        }
        return -1
    }

    /** "לאיש קשר בשם אורית", "לדבר עם עמית". */
    private fun namedContact(u: Utt, r: SlotResult): Boolean {
        for (i in 0 until u.n - 1) {
            val named = u.w[i] in setOf("בשם", "שנקרא", "שנקראת", "שקוראים") ||
                (u.w[i] == "עם" && u.word(i - 1) in setOf("לדבר", "מדבר", "לשוחח", "שיחה", "להתקשר", "קשר"))
            if (!named) continue
            var k = i + 1
            if (u.word(k) in setOf("לו", "לה")) k++
            if (k >= u.n || !u.free(k)) continue
            var e = k + 1
            if (u.w[k] in TITLES && e < u.n && u.free(e) && u.w[e] !in CONTACT_STOP) e++
            putName(u, r, "contact", k, e, "")
            for (j in 0 until i) if (u.w[j] in setOf("לאיש", "איש", "קשר")) u.mark(j, j + 1)
            return true
        }
        return false
    }

    private fun call(u: Utt, r: SlotResult) {
        findPhone(u, r)
        val home = phraseAt(u, listOf(listOf("הביתה")))
        if (home != null) { r["contact"] = "@HOME"; u.mark(home.first, home.second); return }
        if (namedContact(u, r)) return
        findContact(u, r, CALL_VERBS)
    }

    private fun sms(u: Utt, r: SlotResult) {
        findPhone(u, r)
        var ms = -1
        var strip = false
        for (i in 0 until u.n) if (u.punct(i) == ':' && i + 1 < u.n) { ms = i + 1; break }
        if (ms < 0) for (i in 0 until u.n - 1) {
            if (u.at(i, listOf("את", "המילים")) || u.at(i, listOf("את", "ההודעה")) || u.at(i, listOf("עם", "הטקסט")) ||
                u.at(i, listOf("את", "הטקסט")) || u.at(i, listOf("את", "המשפט"))) { u.mark(i, i + 2); ms = i + 2; break }
            if (u.w[i] in setOf("ותכתוב", "ותגיד", "ותכתבי", "ותגידי", "ותרשום")) {
                var k = i + 1
                if (u.word(k) in setOf("לו", "לה", "להם")) k++
                u.mark(i, k); ms = k
                strip = u.word(k)?.let { it.length > 2 && it[0] == 'ש' && it !in SHIN_WORDS } == true
                break
            }
        }
        val contactEnd = if (r.has("phone")) -1 else if (namedContact(u, r)) -1 else findContact(u, r, SMS_VERBS, if (ms >= 0) ms else u.n)
        if (ms < 0) {
            val vi = (0 until u.n).firstOrNull { u.w[it] in SMS_VERBS } ?: -1
            val from = maxOf(contactEnd, vi + 1, 0)
            for (i in from until u.n) {
                if (!u.free(i)) continue
                val w = u.w[i]
                if (w in SMS_FILLERS) continue
                if (w.length > 2 && w[0] == 'ש' && w !in SHIN_WORDS) { ms = i; strip = true; break }
                if (contactEnd >= 0 || r.has("phone")) { ms = i; break }
            }
        }
        if (ms !in 0 until u.n) return
        val words = (ms until u.n).filter { u.free(it) }.map { u.w[it] }.toMutableList()
        if (words.isEmpty()) return
        if (strip) words[0] = words[0].substring(1)
        while (words.isNotEmpty() && words.last() == "בבקשה") words.removeAt(words.size - 1)
        if (words.isEmpty()) return
        r["message"] = words.joinToString(" ")
        if (strip) r.alt("message", "ש" + r["message"])
    }

    companion object {
        // ------------------------------------------------------------ general lexicons
        val BOUNDARY = setOf(
            "בבקשה", "עכשיו", "כרגע", "היום", "מחר", "מחרתיים", "הלילה", "הערב", "הבוקר", "בבוקר", "בערב", "בלילה", "בצהריים",
            "בצהרים", "הבא", "הבאה", "הבאים", "הבאות", "הקרוב", "הקרובה", "הקרובים", "הקרובות", "לכיוון", "בכיוון", "כיוון",
            "לכוון", "עם", "או", "אני", "אתה", "את", "הוא", "היא", "אנחנו", "הם", "לי", "לנו", "לו", "לה", "להם", "בשבילי",
            "עבורי", "מתי", "כמה", "איזה", "איזו", "אילו", "איפה", "למה", "לאן", "מאיפה", "דחוף", "תודה", "אם", "כי", "גם", "רק",
            "עוד", "כבר", "שוב", "בדיוק", "בערך", "בסביבות", "בעוד", "תוך", "עד", "לפני", "אחרי", "בשעה", "לשעה", "קו", "הקו",
            "בקו", "לקו", "מקו", "קווים", "הקווים", "אוטובוס", "האוטובוס", "באוטובוס", "לאוטובוס", "מספר", "מגיע", "מגיעה",
            "מגיעים", "יוצא", "יוצאת", "יוצאים", "עובר", "עוברת", "עוברים", "יש", "אין", "נוסע", "נוסעת", "נוסעים", "עוצר",
            "עוצרת", "עוצרים", "ומה", "ואיך", "ואז", "וגם", "זה", "זאת", "הזה", "הזאת", "הזו", "ההוא", "ההיא", "שלי", "שלנו",
            "שלו", "שלה", "ליד", "סביב", "באזור", "קרוב", "במובידוס", "באפליקציה", "במפה", "על", "של", "בתחנה", "לתחנה",
            "מהתחנה", "התחנה", "מפה", "מכאן", "פה", "כאן", "לפה", "לכאן", "ממני", "בזמן", "ברגע", "הכי", "מהר", "בשבילנו",
            "להגיע", "לנסוע", "ללכת", "לצאת", "לחזור", "יגיע", "תגיע", "אגיע", "נגיע", "מגיעות", "שיגיע", "שמגיע", "אם",
        )
        /** Single letters that belong to a name: רמות א, גילה ב'. */
        val NAME_LETTERS = setOf("א", "ב", "ג", "ד", "א'", "ב'", "ג'", "ד'")
        val LAMED_NAME_WORDS = setOf(
            "לוי", "לב", "לאומי", "לאומית", "לחם", "לבנון", "לציון", "לאה", "ליבנה", "לונדון", "לוד", "לימון", "ליאו", "לבונה",
            "לכיש", "לנדאו", "לחי", "לה", "ליד",
        )
        val MEM_NAME_WORDS = setOf(
            "מרדכי", "משה", "מאיר", "מלכי", "מעלה", "מעלות", "מרכז", "מגדל", "מגדלי", "מוצא", "מזרח", "מערב", "מחנה", "מלחה",
            "מאה", "מודיעין", "מבשרת", "מירון", "מנחם", "מלך", "משכנות", "מכבים", "מושב", "מלון", "מכללת", "מוזיאון", "משרד",
            "משטרת", "מתחם", "מסוף", "מרכזית", "מרכזי", "מנדלי", "מוריה", "מגן", "מזכרת", "מבוא", "מגרש", "מכון",
            "מאוחדת", "מכבי", "מזרחי", "מערבי", "מקומי", "מדעי", "מיוחד", "מחוזי", "מלכותי", "משותף", "מאוחד", "מלאכי",
            "מוצקין", "מיתר", "מטולה", "מצפה", "מיכאל", "מונטיפיורי", "מאפו", "מצדה", "מלכה", "מוסררה", "מנורה", "מגידו",
            "מעיין", "משה", "מאיר", "מרדכי", "מנחם", "מלאכים", "מערבית", "מזרחית", "מרכז", "מסחרי", "מסחרית", "מודיעין",
        )
        val CLAUSE_STARTS = setOf(
            "שאני", "שאתה", "שאת", "שהוא", "שהיא", "שאנחנו", "שאתם", "שהם", "שהן", "שיש", "שאין", "שיביא", "שיתקשר", "שיחזור",
            "שאגיע", "שנפגש", "שנגיע", "שהגעתי", "שאחזור", "שאאחר", "שאני", "שכבר", "שלא", "שזה", "שהכל", "שהגיע",
        )
        /** Words that start with ש but are not ש + clause. */
        val SHIN_WORDS = setOf(
            "שלום", "שבת", "שבוע", "שנה", "שמח", "שמחה", "שעה", "שלי", "שלו", "שלה", "שלך", "שלנו", "שם", "שוב", "שתי", "שתיים",
            "שלוש", "שש", "שבע", "שמונה", "שאלה", "שולחן", "שמש", "שמיים", "שמן", "שוק", "שער", "שערי", "שבטי", "שמואל", "שדרות",
            "שכונת", "שרה", "שמעון", "שלמה", "שולה", "שירה", "שני", "שקד", "שגיא", "שחר", "שי", "שיר", "שירות", "שלומית",
            "שבתאי", "שמשון", "שפירא", "שטראוס", "שמגר", "שופרסל", "שיעור", "שיעורי", "שמחות", "שקט", "שתיה", "שקית", "שבתות",
        )
        val NOT_NAME_TOKENS = setOf(
            "לי", "לך", "לו", "לה", "לנו", "לכם", "להם", "להן", "בי", "בו", "בה", "בנו", "בהם", "מתי", "מה", "מי", "מאיפה",
            "מאיזה", "מאיזו", "למה", "לאן", "לשם", "לפה", "לכאן", "מכאן", "מפה", "משם", "מעט", "מספר", "מספיק", "לפני",
            "לפי", "לגבי", "לכיוון", "לכוון", "בכיוון", "לבד", "ביחד", "בבקשה", "בדיוק", "בערך", "בסביבות", "בעוד", "בזמן",
            "ברגע", "בכלל", "בטוח", "בסדר", "בשביל", "בשבילי", "בשבילך", "מאוד", "ממש", "מעכשיו", "לגמרי", "בעצם", "כמה", "כמו",
            "כאן", "כבר", "כל", "כרגע", "בחוץ", "ביום", "לשעה", "בשעה", "ממני", "להגיע", "לנסוע", "ללכת", "לצאת", "לחזור",
            "לעלות", "לרדת", "לתפוס", "להיות", "לדעת", "לבדוק", "לראות", "לשמוע", "לברר", "לקבל", "לחפש", "למצוא", "להתקשר",
            "לחייג", "להזמין", "לקנות", "לשלוח", "לכתוב", "לעבור", "להחליף", "לשאול", "להספיק", "לחכות", "להמתין", "לקחת",
            "לשים", "להוריד", "להעלות", "להדליק", "לכבות", "לפתוח", "לסגור", "להפעיל", "לכוון", "להזכיר", "לתכנן", "לנוח",
            "להתחיל", "לסיים", "לעשות", "לנסות", "לדבר", "להגביר", "להנמיך", "לשמור", "לבטל", "להוסיף", "לעצור", "להיכנס",
            "לצלצל", "לסמס", "להודיע", "לבוא", "לקום", "להשכים", "לעבוד", "ללמוד", "להתפלל", "לאכול", "לשתות", "לישון",
            "להתעורר", "לבירור", "לשירות", "למוקד", "למספר", "לטלפון", "לפרטים", "לזמנים", "לשאלה", "בבירור", "בתחנה",
            "מהתחנה", "לתחנה", "בתחנת", "לתחנת", "מתחנת", "במובידוס", "באפליקציה", "במפה", "במסך", "לפנות", "בבוקר", "בערב",
            "בלילה", "בצהריים", "בצהרים", "לפנה\"צ", "מהבית", "מהעבודה", "לעבודה", "ממקום", "מהמקום", "מהמיקום",
            "לוקח", "לוקחת", "לוקחים", "לוקחות", "מהיר", "מהירה", "מהירים", "מהירות", "מוקדם", "מאוחר", "מעדיף", "מעדיפה",
            "מחכה", "מחפש", "מחפשת", "מבקש", "מבקשת", "מתכנן", "מתכננת", "מנסה", "מעוניין", "מעוניינת", "מתכוון", "מספיק",
            "מאיזה", "מאיזו", "מתחיל", "מתחילה", "מסתיים", "מגיעות", "לכו", "לך", "לכי", "בא", "באה", "באים", "ברור",
            "בשבילנו", "מאחר", "מאחרת", "מגיע", "מגיעה", "מגיעים", "לכם", "לתת", "לשמע", "בקו", "לקו", "מקו", "באוטובוס",
            "לאוטובוס", "מאוטובוס", "בתור", "לתור", "לגלות", "לחשב", "לעדכן", "ליד", "לידי", "לידך", "בסביבה", "באזור",
            "בעיר", "לעיר", "מהעיר", "בעבודה", "ממוקד", "במוקד", "בטלפון", "בווטסאפ", "בוואטסאפ", "בסמס", "בהודעה",
            "לנייד", "בנייד", "מהנייד", "לפלאפון", "בפלאפון", "בתחנות", "לתחנות", "מתחנות", "לראשונה", "לאחרונה", "בסוף",
            "בהתחלה", "כרגיל", "באמת", "בסך", "לגבי", "לשעות", "בשעות", "מהשעה", "משעה",
        )
        val NOT_NAME_STEMS = setOf(
            "כיוון", "כוון", "מוקד", "בירור", "זמנים", "שירות", "מספר", "טלפון", "תחנה", "תחנות", "קו", "קווים", "אוטובוס",
            "שעה", "יד", "פני", "גבי", "פי", "מה", "אן", "שם", "פה", "כאן", "בד", "יחד", "עצמי", "תי", "ך", "ו", "נו", "הם",
            "אוטובוסים", "רכבת", "נסיעה", "מסלול", "כתובת", "מקום", "מיקום", "עכשיו", "זה", "זאת", "כך", "כן", "לא",
            "זמן", "רגע", "עבודה", "יציאה", "יציאות", "הגעה", "שאלה", "פרטים", "מידע", "אפליקציה", "מפה", "מסך",
            "הודעה", "מסר", "שיחה", "חיוג", "תחנת", "התחנה", "הקו", "האוטובוס", "כל", "פעם", "מישהו", "משהו", "שום",
        )
        /** Words that begin with ב/ל/מ but are not prefixed: בית, בר, מאיר, מחנה, לב. */
        val ROOT_WORDS = setOf(
            "בית", "בני", "בר", "באר", "בת", "בנימין", "ביאליק", "בגין", "בורוכוב", "בלפור", "בזל", "ביג", "בורסה", "בנק",
            "בנייני", "ברזיל", "בוכרים", "ברוך", "מאיר", "משה", "מרדכי", "מנחם", "מלכי", "מעלה", "מעלות", "מגדל", "מגדלי",
            "מרכז", "מוצא", "מחנה", "מלחה", "מבשרת", "מודיעין", "מאה", "משכנות", "מוריה", "מירון", "מזרח", "מערב", "מכבים",
            "מגן", "מסוף", "מוזיאון", "מלון", "משרד", "משטרת", "מתחם", "מכללת", "מכון", "מרים", "מיכל", "לב", "לוד", "לוי",
            "לחם", "ליפתא", "לונדון", "לאה",
        )
        val CONSTRUCT_HEADS = setOf("תחנת", "בתחנת", "לתחנת", "מתחנת", "ותחנת", "שתחנת", "כתחנת")
        val DEF_HEADS = setOf("התחנה", "בתחנה", "לתחנה", "מהתחנה", "תחנה", "והתחנה")
        val NAMING_WORDS = setOf("של", "בשם", "שנקראת", "שנקרא", "שקוראים", "שמה", "ששמה", "שנקראית", "הנקראת")
        val LINE_HEADS = setOf(
            "קו", "הקו", "בקו", "לקו", "מקו", "שקו", "וקו", "אוטובוס", "האוטובוס", "באוטובוס", "לאוטובוס", "מאוטובוס", "קווים",
            "הקווים", "בקווים", "והקו", "שהקו", "אוטובוסים", "קוו",
        )
        val NOT_AFTER_LINE = setOf("דקות", "דקה", "שעות", "שעה", "שניות", "אחוז", "היציאות", "יציאות", "האוטובוסים", "אוטובוסים", "פעמים", "תחנות")
        val CONTEXT_LINE = listOf(
            listOf("הקו", "הזה"), listOf("הקו", "הזאת"), listOf("הקו", "הזו"), listOf("אותו", "קו"), listOf("באותו", "קו"),
            listOf("לאותו", "קו"), listOf("הקו", "ההוא"), listOf("הקו", "הקודם"), listOf("בקו", "הזה"), listOf("לקו", "הזה"),
            listOf("האוטובוס", "הזה"), listOf("אותו", "אוטובוס"),
        )
        val CODE_CUES = setOf("תחנה", "בתחנה", "לתחנה", "מתחנה", "התחנה", "קוד", "בקוד", "הקוד", "וקוד", "מהתחנה", "לתחנת", "תחנת")
        val COUNT_NOUNS = setOf("היציאות", "יציאות", "האוטובוסים", "אוטובוסים", "הנסיעות", "נסיעות", "זמנים", "הזמנים", "זמני", "הבאים", "הבאות", "הקרובים", "הקרובות")
        val HERE_STOP = listOf(
            "בתחנה הזאת", "בתחנה הזו", "בתחנה הזה", "לתחנה הזאת", "לתחנה הזו", "מהתחנה הזאת", "מהתחנה הזו", "התחנה הזאת",
            "התחנה הזו", "בתחנה שלי", "לתחנה שלי", "מהתחנה שלי", "התחנה שלי", "בתחנה פה", "לתחנה פה", "מהתחנה פה", "בתחנה כאן",
            "לתחנה כאן", "מהתחנה כאן", "בתחנה הכי קרובה", "לתחנה הכי קרובה", "מהתחנה הכי קרובה", "התחנה הכי קרובה",
            "בתחנה הקרובה", "לתחנה הקרובה", "מהתחנה הקרובה", "התחנה הקרובה", "בתחנה שלידי", "לתחנה שלידי", "התחנה שלידי",
            "בתחנה שאני", "התחנה שאני", "לידי", "פה", "כאן", "מפה", "מכאן", "לפה", "לכאן", "ממני", "אצלי", "בתחנה ליד הבית",
        ).map { it.split(' ') }.sortedByDescending { it.size }
        val CONTEXT_STOP = listOf(
            "באותה תחנה", "לאותה תחנה", "מאותה תחנה", "אותה תחנה", "בתחנה ההיא", "לתחנה ההיא", "מהתחנה ההיא", "התחנה ההיא",
            "בתחנה הקודמת", "התחנה הקודמת", "לתחנה הקודמת", "שם",
        ).map { it.split(' ') }.sortedByDescending { it.size }
        val BARE_STOP = setOf("בתחנה", "לתחנה", "מהתחנה", "התחנה")
        val DIRECTION_HEADS = setOf("לכיוון", "בכיוון", "כיוון", "לכוון", "בכוון", "כוון")
        val DIRECTION_VERBS = setOf("שנוסע", "שנוסעת", "שנוסעים", "שהולך", "שהולכת", "שיוצא", "שיוצאת", "שמגיע", "שמגיעה", "שנוסעים")
        val ARRIVE_VERBS = setOf("מגיע", "מגיעה", "מגיעים", "יגיע", "תגיע", "עובר", "עוברת", "יעבור", "עוצר", "עוצרת", "יעצור", "יוצא", "יוצאת", "יצא")
        val VIA_VERBS = setOf(
            "מגיע", "מגיעה", "מגיעים", "עובר", "עוברת", "עוברים", "עוצר", "עוצרת", "עוצרים", "נוסע", "נוסעת", "נוסעים", "יגיע",
            "יעבור", "יעצור", "מגיעות", "עוברות", "עוצרות",
        )
        val REALTIME_WORDS = arrayOf("מתעכב", "מתעכבת", "באיחור", "פספסתי", "התעכב", "מאחר", "מאחרת", "יאחר", "תקוע", "בדרך?")
        val SCREEN_WORDS = setOf(
            "במובידוס", "מובידוס", "למובידוס", "באפליקציה", "האפליקציה", "באפליקציית", "אפליקציית", "במפה", "במסך", "מסך",
            "המסך", "למסך", "עמוד", "העמוד", "לעמוד", "בעמוד", "בתוך", "לפרטי",
        )
        val OPEN_VERBS = setOf("תפתח", "פתח", "תפתחי", "פתחי", "לפתוח")
        val NAV_VERBS = setOf("תעבור", "לעבור", "עבור", "תעביר", "תעבירי", "תעברי")
        val FIRST_PHRASES = listOf("מאיזה שעה", "מאיזו שעה", "מאיזה שעה", "הכי מוקדם", "באיזה שעה מתחיל", "באיזו שעה מתחיל", "מתי מתחיל", "מתי מתחילים")
        val FIRST_WORDS = setOf("הראשון", "הראשונה", "ראשון", "ראשונה", "מתחיל", "מתחילים", "מתחילה", "תחילת", "המוקדם", "הראשונים")
        val LAST_PHRASES = listOf("עד איזה שעה", "עד איזו שעה", "עד מתי", "הכי מאוחר", "עד כמה מאוחר", "מתי נגמר", "מתי מסתיים")
        val LAST_WORDS = setOf("האחרון", "האחרונה", "אחרון", "אחרונה", "נגמר", "נגמרים", "מסתיים", "מסיים", "המאוחר", "האחרונים")
        val ALL_PHRASES = listOf(
            "לוח הזמנים", "לוח זמנים", "כל הזמנים", "כל היום", "כל השעות", "מערכת שעות", "כל היציאות", "זמני היציאה",
            "זמני הנסיעות", "כל הנסיעות", "הזמנים של", "מה הזמנים", "כל כמה זמן", "כל כמה דקות", "באיזה תדירות", "באיזו תדירות",
        )
        val ALL_WORDS = setOf("לו\"ז", "לוז", "תדירות", "לוחות", "הלו\"ז", "הלוז")
        val DIAL_NOISE = setOf(
            "למוקד", "המוקד", "מוקד", "לבירור", "לברר", "לשמוע", "לדעת", "לשאול", "חיוג", "לחייג", "תחייג", "חייג", "תתקשר",
            "תחייגי", "תתקשרי", "התקשר", "תחייג", "טלפון", "בטלפון", "זמנים", "זמני", "הקווים", "מידע", "קולי", "הקולי",
        )
        val SEARCH_VERBS = setOf("איפה", "תמצא", "מצא", "תמצאי", "תחפש", "חפש", "תחפשי", "תאתר", "אתר", "תאתרי", "תראה", "הראה", "תראי", "חיפוש", "מה")
        val SEARCH_FILLERS = setOf("לי", "את", "נמצא", "נמצאת", "נמצאות", "יש", "זה", "הקוד", "של", "בבקשה", "מיקום", "המיקום", "קוד", "ה")
        val ROUTE_NOISE = setOf("מסלול", "נסיעה", "דרך", "הדרך", "המסלול", "תחבורה", "ציבורית", "בתחבורה", "הוראות", "הגעה")
        val ARRIVE_BY_VERBS = setOf("להגיע", "אגיע", "נגיע", "שאגיע", "שנגיע", "להיות", "אהיה", "שאהיה", "נהיה")
        val DEPART_VERBS = setOf("לצאת", "אצא", "נצא", "יוצא", "יוצאת", "שאצא", "לעזוב", "לזוז")
        val HERE_FROM = listOf(
            "מהמקום שלי", "מהמיקום שלי", "מהמקום הנוכחי", "מהמיקום הנוכחי", "מאיפה שאני", "מהמקום שאני", "מפה", "מכאן", "ממני",
            "מהנקודה הזאת",
        ).map { it.split(' ') }.sortedByDescending { it.size }
        val HOME_FROM = listOf("מהבית שלי", "מהבית").map { it.split(' ') }
        val WORK_FROM = listOf("מהעבודה שלי", "מהעבודה", "ממקום העבודה").map { it.split(' ') }
        val HOME_TO = listOf("לבית שלי", "הביתה", "אל הבית").map { it.split(' ') }
        val WORK_TO = listOf("לעבודה שלי", "למקום העבודה", "לעבודה").map { it.split(' ') }
        val NEAR_HOME = listOf("ליד הבית", "קרוב לבית", "באזור הבית", "בסביבת הבית", "ליד הבית שלי", "קרוב לבית שלי").map { it.split(' ') }.sortedByDescending { it.size }
        val NEAR_WORK = listOf("ליד העבודה", "קרוב לעבודה", "באזור העבודה", "בסביבת העבודה").map { it.split(' ') }
        val NEAR_HEADS = setOf("ליד", "סביב", "בסביבת", "באזור", "באיזור", "בקרבת", "סמוך", "צמוד", "בסמוך", "בסביבה")
        val HERE_NEAR = listOf(
            "קרוב אליי", "קרוב אלי", "קרובה אליי", "קרובות אליי", "הכי קרובה", "הכי קרוב", "הכי קרובות", "במרחק הליכה",
            "בקרבת מקום", "איפה שאני", "במקום שלי", "ליד המקום שלי",
        ).map { it.split(' ') }.sortedByDescending { it.size }
        val HERE_WORDS = setOf(
            "לידי", "בסביבה", "באזור", "באיזור", "בסביבתי", "סביבי", "בקרבתי", "פה", "כאן", "קרוב", "קרובה", "קרובות", "הקרובה",
            "הקרובות", "הקרוב", "הקרובים", "בשכונה", "ממני", "אליי", "קרובים",
        )

        // ------------------------------------------------------------ device lexicons
        val REMINDER_LEAD = setOf(
            "שים", "תשים", "שימי", "תשימי", "לשים", "תזכיר", "תזכירי", "להזכיר", "הזכר", "תזכורת", "תזכורות", "לי", "לנו", "תוסיף", "תוסיפי", "להוסיף", "הוסף", "תרשום",
            "תרשמי", "לרשום", "רשום", "תקבע", "תקבעי", "לקבוע", "קבע", "תכין", "תיצור", "צור", "תעשה", "תעשי", "שלא", "אשכח",
            "נשכח", "אל", "תשכח", "תשכחי", "תדאג", "תדאגי", "בבקשה", "אני", "רוצה", "צריך", "צריכה", "תוכל", "תוכלי", "אפשר",
            "ש", "חדשה", "חדש", "תזכורת:", "תכניס", "תכניסי",
        )
        val REMINDER_CUES = setOf(
            "תזכירו", "יזכיר", "תזכיר", "תזכירי", "להזכיר", "הזכר", "תזכורת", "תזכורות", "תזכורת:", "אשכח", "נשכח", "אשכחי", "תזכור", "תזכרי", "זכור",
        )
        val TRAILING_POLITE = setOf("בבקשה", "תודה", "עכשיו", "בדחיפות")
        val ON_WORDS = setOf(
            "תדליק", "הדלק", "להדליק", "תדליקי", "הדליקי", "תפעיל", "הפעל", "להפעיל", "תפעילי", "הפעילי", "תחבר", "חבר", "לחבר",
            "תחברי", "חברי", "תתחבר", "להתחבר", "תתחברי", "התחבר", "תפתח", "פתח", "לפתוח", "תפתחי", "תאפשר", "תאפשרי", "תאיר",
            "תאירי", "דלוק", "on", "און", "תחזיר", "תחזירי", "להחזיר", "תדליקו", "תפעילו", "הדלקה", "הפעלה", "חיבור",
        )
        val OFF_WORDS = setOf(
            "תכבה", "כבה", "לכבות", "תכבי", "כבי", "תנתק", "נתק", "לנתק", "תנתקי", "נתקי", "תבטל", "בטל", "לבטל", "תבטלי", "בטלי",
            "תסגור", "סגור", "לסגור", "תסגרי", "סגרי", "תשבית", "השבת", "להשבית", "תשביתי", "כבוי", "off", "אוף", "תוריד",
            "תורידי", "להוריד", "תפסיק", "הפסק", "להפסיק", "תפסיקי", "כיבוי", "ניתוק", "תכבו",
        )
        val MUTE_WORDS = setOf("השתק", "תשתיק", "להשתיק", "תשתיקי", "השתיקי", "השתקה", "mute", "מיוט", "שקט", "בשקט", "לשקט", "תשתקי")
        val VIBRATE_WORDS = setOf("רטט", "ברטט", "לרטט", "רטטי", "ויברציה", "לויברציה")
        val MAX_WORDS = setOf("למקסימום", "מקסימום", "מקסימלי", "המקסימום", "מקסימאלי", "לגמרי")
        val UP_WORDS = setOf(
            "תגביר", "להגביר", "הגבר", "תגבירי", "הגבירי", "תעלה", "להעלות", "העלה", "תעלי", "העלי", "חזק", "תחזק", "הגברה",
        )
        val DOWN_WORDS = setOf(
            "תנמיך", "להנמיך", "הנמך", "תנמיכי", "הנמיכי", "תוריד", "להוריד", "הורד", "תורידי", "הורידי", "תחליש", "להחליש",
            "החלש", "תחלישי", "הנמכה", "חלש", "נמוך",
        )
        val STREAMS = listOf(
            "media" to setOf("מדיה", "המדיה", "מוזיקה", "המוזיקה", "השיר", "שיר", "הסרטון", "סרטון", "וידאו", "הווידאו", "המוסיקה", "מוסיקה", "יוטיוב"),
            "ring" to setOf("צלצול", "הצלצול", "צלצולים", "הצלצולים", "רינגטון", "הרינגטון", "השיחות", "שיחות", "הצלצל"),
            "notification" to setOf("התראות", "ההתראות", "התראה", "ההתראה", "נוטיפיקציות", "הודעות", "ההודעות"),
            "alarm" to setOf("השעון המעורר", "שעון מעורר", "ההשכמה", "המעורר", "השעון", "השכמה", "שעון"),
        )
        val WEATHER_NOISE = setOf(
            "בחוץ", "במעלות", "מעלות", "בשבוע", "בעוד", "בבוקר", "בצהריים", "בערב", "בלילה", "בסביבה", "באזור", "ביום", "בכלל",
            "לבש", "ללבוש", "לקחת", "להביא", "לצאת", "לי", "לנו", "בבקשה",
        )
        val SEARCH_CUE_VERBS = setOf(
            "תחפש", "חפש", "תחפשי", "חפשי", "לחפש", "תגגל", "גגל", "תגגלי", "לגגל", "תבדוק", "תבדקי", "בדוק", "תמצא", "מצא",
            "תמצאי", "חיפוש", "תברר", "תבררי", "תסתכל", "תחפשו",
        )
        val SEARCH_LEAD = SEARCH_CUE_VERBS + setOf(
            "לי", "באינטרנט", "ברשת", "בגוגל", "בגוגל:", "באתר", "בבקשה", "אני", "רוצה", "תוכל", "תוכלי", "אפשר", "תעשה", "תעשי",
            "את", "מידע", "על", "בויקיפדיה", "בוויקיפדיה", "חיפוש", "אינטרנט", "גוגל", "בדפדפן", "באינטרנט:", "ברשת:",
        )
        val SEARCH_TRAIL = setOf("באינטרנט", "ברשת", "בגוגל", "בבקשה", "בוויקיפדיה", "בויקיפדיה")
        val SEARCH_LEAD_LATE = setOf("על", "את", "מידע", "לי")
        val APP_VERBS = setOf(
            "תפתח", "פתח", "תפתחי", "פתחי", "לפתוח", "תפעיל", "הפעל", "תפעילי", "להפעיל", "תיכנס", "להיכנס", "תכנס", "תיכנסי",
            "תריץ", "הרץ", "תעלה", "תעבור", "עבור", "תעברי", "תביא", "תקפיץ",
        )
        val APP_FILLERS = setOf("לי", "את", "האפליקציה", "אפליקציית", "אפליקציה", "של", "האפליקציית", "היישום", "יישום", "בבקשה", "התוכנה", "תוכנת")
        val APP_ALIASES: List<Pair<String, String>> = listOf(
            "וואטסאפ" to "whatsapp", "ווטסאפ" to "whatsapp", "וואצאפ" to "whatsapp", "ווצאפ" to "whatsapp", "הווטסאפ" to "whatsapp",
            "הוואטסאפ" to "whatsapp", "whatsapp" to "whatsapp", "מובידוס" to "moovidos", "moovidos" to "moovidos",
            "מצלמה" to "camera", "המצלמה" to "camera", "גלריה" to "gallery", "הגלריה" to "gallery", "התמונות" to "gallery",
            "תמונות" to "gallery", "הגדרות" to "settings", "ההגדרות" to "settings", "מחשבון" to "calculator",
            "המחשבון" to "calculator", "השעון" to "clock", "שעון" to "clock", "היומן" to "calendar", "יומן" to "calendar",
            "לוח השנה" to "calendar", "אנשי הקשר" to "contacts", "אנשי קשר" to "contacts", "החייגן" to "phone", "חייגן" to "phone",
            "ההודעות" to "messages", "הודעות" to "messages", "כרום" to "chrome", "chrome" to "chrome", "הדפדפן" to "chrome",
            "דפדפן" to "chrome", "יוטיוב" to "youtube", "youtube" to "youtube", "ג'ימייל" to "gmail", "גימייל" to "gmail",
            "gmail" to "gmail", "המייל" to "gmail", "מייל" to "gmail", "הדואר האלקטרוני" to "gmail", "גוגל מפות" to "maps",
            "המפות" to "maps", "מפות" to "maps", "ווייז" to "waze", "וייז" to "waze", "waze" to "waze", "חנות האפליקציות" to "play_store",
            "פליי סטור" to "play_store", "הקבצים" to "files", "קבצים" to "files", "הרשמקול" to "recorder", "רשמקול" to "recorder",
            "ההקלטות" to "recorder", "הקלטות" to "recorder", "הפתקים" to "notes", "פתקים" to "notes", "המוזיקה" to "music",
            "מוזיקה" to "music", "הרדיו" to "radio", "רדיו" to "radio", "טלגרם" to "telegram", "telegram" to "telegram",
            "זום" to "zoom", "zoom" to "zoom", "ספוטיפיי" to "spotify", "spotify" to "spotify", "פייסבוק" to "facebook",
            "אינסטגרם" to "instagram", "מוביט" to "moovit", "גט" to "gett", "פנגו" to "pango", "ביט" to "bit",
        )
        val CALL_VERBS = setOf(
            "תתקשר", "התקשר", "להתקשר", "תתקשרי", "התקשרי", "תחייג", "חייג", "לחייג", "תחייגי", "חייגי", "תצלצל", "צלצל",
            "לצלצל", "תצלצלי", "שיחה", "תוציא", "תוציאי", "תרים", "תעשה", "תתקשרו",
        )
        val SMS_VERBS = setOf(
            "תשלח", "שלח", "לשלוח", "תשלחי", "שלחי", "תכתוב", "כתוב", "לכתוב", "תכתבי", "כתבי", "תסמס", "סמס", "לסמס", "תסמסי",
            "תודיע", "להודיע", "תודיעי", "תגיד", "תגידי", "להגיד", "תעביר", "תעבירי", "להעביר", "תעדכן", "תעדכני", "לעדכן",
            "תשאל", "תשאלי", "לשאול", "תענה", "תעני", "תמסור", "תמסרי",
        )
        val ACC_VERBS = setOf("תעדכן", "תעדכני", "לעדכן", "תשאל", "תשאלי", "לשאול")
        val CONTACT_SKIP = setOf("לי", "לו", "לה", "להם", "לנו", "למספר", "לטלפון", "לנייד", "לפלאפון", "בבקשה", "עכשיו", "שיחה", "הודעה", "מסר")
        val CONTACT_STOP = setOf(
            "בבקשה", "עכשיו", "דחוף", "בוואטסאפ", "בווטסאפ", "בטלפון", "במספר", "לנייד", "בנייד", "בבית", "בעבודה", "הודעה", "מסר",
            "שיחה", "את", "עם", "ותגיד", "ותכתוב", "אני", "הוא", "היא", "אנחנו", "לו", "לה", "להם", "שוב", "מהר", "תודה", "בסמס",
            "כי", "אם", "ש", "לפני", "אחרי", "ב", "מחר", "היום", "הערב", "הלילה", "לי",
        )
        val SURNAMES = setOf(
            "לוי", "מזרחי", "ביטון", "מלכה", "ברק", "ברגר", "בן", "בר", "מימון", "מורד", "לנדאו", "ליברמן", "ברמן", "בלום",
            "ברנר", "לביא", "מאיר", "מנחם", "ובר", "וולף", "וייס", "ויסמן", "בירנבאום", "מוסקוביץ", "לייבוביץ", "ליבוביץ",
        )
        val SMS_FILLERS = setOf(
            "הודעה", "מסר", "הודעת", "סמס", "וואטסאפ", "בוואטסאפ", "בווטסאפ", "ווטסאפ", "הודעה:", "לו", "לה", "להם", "לי", "בבקשה",
            "קצרה", "טקסט", "במסרון", "מסרון", "sms", "בסמס",
        ) + SMS_VERBS
        val CONTACT_CONTEXT = listOf("אליו", "אליה", "אליהם", "אותו", "אותה").map { listOf(it) }
        val TITLES = setOf(
            "דוד", "דודה", "הדוד", "הדודה", "הרב", "רב", "הרבנית", "רבנית", "המורה", "מורה", "ד\"ר", "דוקטור", "הדוקטור", "פרופסור",
            "סבא", "סבתא", "אמא", "אבא", "הגננת", "גננת", "השכן", "השכנה", "החבר", "החברה", "הבן", "הבת", "בן", "בת", "אח", "אחות",
            "האח", "האחות", "מר", "גברת", "הגבאי", "המנהל", "המנהלת", "הבוס", "עורך", "רופא", "הרופא", "הרופאה",
        )
        val PRONOUNS = setOf("אני", "אנחנו", "אתה", "את", "הוא", "היא", "אתם", "הם", "תביא", "תקנה", "תתקשר", "תחזור", "תבוא")
    }
}
