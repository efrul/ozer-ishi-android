// משותף לאפליקציה ולאימון: ozer13/nlu/cli מקמפל את הקובץ הזה עצמו, כך שהנרמול, התכונות והמשבצות באימון הם הקוד שבטלפון.
// אחרי שינוי: eval_slots.py על קובצי ה-dev ו-NluTest; שינוי בנרמול או בתכונות מחייב אימון מחדש (ozer13/nlu/README.md).
package il.ozer.assistant.nlu

import java.text.Normalizer

/** One word of an utterance as the slot extractor sees it. [w] keeps word-internal marks (ג'ימייל, אחה"צ, 7:30, 050-1234567, ל-71). */
class Tok(val w: String, val start: Int, val end: Int, val punctAfter: Char?) {
    override fun toString() = w
}

/** Text normalisation. The classifier and the slot extractor both start from [surface]. */
object TextNorm {
    private val WS = Regex("\\s+")

    fun isHeb(c: Char) = c in 'א'..'ת'
    fun isDigit(c: Char) = c in '0'..'9'
    fun isLatin(c: Char) = c in 'a'..'z' || c in 'A'..'Z'
    fun isWordChar(c: Char) = isHeb(c) || isDigit(c) || isLatin(c)

    /**
     * Unicode clean-up that never changes the words: NFC, no niqqud or cantillation, no bidi marks,
     * one kind of quote / dash, Latin lower-cased, single spaces.
     */
    fun surface(s: String): String {
        val t = Normalizer.normalize(s, Normalizer.Form.NFC)
        val sb = StringBuilder(t.length)
        for (ch in t) {
            when (ch) {
                '־', '‐', '‑', '‒', '–', '—', '−' -> sb.append('-')
                '׳', '‘', '’', '‛', '`', '´' -> sb.append('\'')
                '״', '“', '”', '„', '«', '»' -> sb.append('"')
                ' ', '\t', '\n', '\r', ' ', ' ' -> sb.append(' ')
                else -> when {
                    ch in '֑'..'ׇ' -> {}
                    ch in '​'..'‏' || ch in '‪'..'‮' || ch in '⁦'..'⁩' || ch == '﻿' -> {}
                    else -> sb.append(ch.lowercaseChar())
                }
            }
        }
        return WS.replace(sb, " ").trim()
    }

    /** Options of the classifier normalisation; they are stored in the model file so training and runtime agree. */
    data class Options(val numWords: Boolean = true, val maskDigits: Boolean = true) {
        val key: String get() = "nw${if (numWords) 1 else 0}md${if (maskDigits) 1 else 0}"
    }

    /**
     * Classifier input: letters, digits and single spaces only. Geresh/gershayim are dropped (ג'ימייל → גימייל),
     * '%' becomes the word אחוז, a Hebrew prefix is split from a number (ל-71, ל71 → ל 71), number words become
     * digits (שבעים ואחת → 71) and digits are optionally masked to 0 (71 → 00).
     */
    fun forClassifier(text: String, o: Options): String {
        val s = surface(text)
        val sb = StringBuilder(s.length + 8)
        for (i in s.indices) {
            val ch = s[i]
            when {
                isHeb(ch) -> {
                    sb.append(ch)
                    if (i + 1 < s.length && isDigit(s[i + 1])) sb.append(' ')
                }
                isLatin(ch) || isDigit(ch) -> sb.append(ch)
                ch == ':' && i > 0 && isDigit(s[i - 1]) && i + 1 < s.length && isDigit(s[i + 1]) -> sb.append(':')
                ch == '\'' || ch == '"' -> {}
                ch == '%' -> sb.append(" אחוז ")
                else -> sb.append(' ')
            }
        }
        var words = sb.split(' ').filter { it.isNotEmpty() }
        if (o.numWords) words = HebrewNumbers.wordsToDigits(words)
        val out = words.joinToString(" ")
        return if (o.maskDigits) maskDigits(out) else out
    }

    fun maskDigits(s: String): String {
        val c = s.toCharArray()
        for (i in c.indices) if (isDigit(c[i])) c[i] = '0'
        return String(c)
    }

    /**
     * Words of a surface string for the slot extractor. Leading/trailing punctuation is removed from each word and the
     * punctuation mark that followed it is remembered (':' starts an SMS body, ',' and '?' end a name).
     */
    fun tokens(surface: String): List<Tok> {
        val out = ArrayList<Tok>()
        var i = 0
        val s = surface
        while (i < s.length) {
            if (s[i] == ' ') { i++; continue }
            var j = i
            while (j < s.length && s[j] != ' ' && s[j] !in SPLIT) j++
            var a = i
            var b = j
            while (a < b && !isWordChar(s[a])) a++
            var punct: Char? = null
            while (b > a && !isWordChar(s[b - 1])) {
                // keep an abbreviation geresh right after a Hebrew letter: א' , ג'
                if (s[b - 1] == '\'' && b - 2 >= a && isHeb(s[b - 2])) break
                punct = s[b - 1]; b--
            }
            if (j < s.length && s[j] in SPLIT) punct = s[j]
            if (a < b) out.add(Tok(s.substring(a, b), a, b, punct))
            else if (punct != null && out.isNotEmpty() && out.last().punctAfter == null) {
                val l = out.removeAt(out.size - 1); out.add(Tok(l.w, l.start, l.end, punct))
            }
            i = if (j < s.length && s[j] in SPLIT) j + 1 else j
        }
        return out
    }

    private val SPLIT = setOf(',', '?', '!', ';', '(', ')', '[', ']', '{', '}', '…')
}
