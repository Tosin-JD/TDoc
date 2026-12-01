package com.tosin.docprocessor.domain.editor

import java.text.BreakIterator

/**
 * Unicode-aware word and sentence boundary lookups (WF-C11) backed by
 * [BreakIterator]. Pure JVM — identical behaviour on Android, so the policy
 * is fully unit-testable.
 *
 * Ranges are UTF-16 [String] offsets, consistent with [TextSpanPolicy].
 */
object WordBoundaryPolicy {

    /**
     * The word containing [offset], or null when the offset is not inside a
     * word (whitespace, punctuation-only run, or empty text). Offsets on a
     * segment boundary prefer the left-hand word segment.
     */
    fun wordRangeAt(text: String, offset: Int): IntRange? {
        if (text.isEmpty()) return null
        return segmentAt(text, offset.coerceIn(0, text.length), BreakIterator.getWordInstance()) { segment ->
            segment.any(::isWordChar)
        }?.let { (start, end) -> trimToWordChars(text, start, end) }
    }

    /**
     * The sentence containing [offset]. Sentence boundaries follow UAX#29;
     * the returned range is trimmed of leading/trailing whitespace.
     */
    fun sentenceRangeAt(text: String, offset: Int): IntRange? {
        if (text.isEmpty()) return null
        return segmentAt(text, offset.coerceIn(0, text.length), BreakIterator.getSentenceInstance()) { true }
            ?.let { (start, end) ->
                var s = start
                var e = end
                while (s < e && text[s].isWhitespace()) s++
                while (e > s && text[e - 1].isWhitespace()) e--
                if (s < e) s..(e - 1) else null
            }
    }

    /** Expands [range] to the word boundaries covering it (union of words touched). */
    fun expandToWord(text: String, range: IntRange): IntRange? {
        if (text.isEmpty()) return null
        val start = wordRangeAt(text, range.first) ?: return null
        val end = wordRangeAt(text, range.last) ?: return null
        return minOf(start.first, end.first)..maxOf(start.last, end.last)
    }

    /** Expands [range] to the sentence boundaries covering it. */
    fun expandToSentence(text: String, range: IntRange): IntRange? {
        if (text.isEmpty()) return null
        val start = sentenceRangeAt(text, range.first) ?: return null
        val end = sentenceRangeAt(text, range.last) ?: return null
        return minOf(start.first, end.first)..maxOf(start.last, end.last)
    }

    /**
     * Finds the BreakIterator segment containing [offset]. A boundary offset
     * matches both adjacent segments; the first (leftmost) match whose
     * predicate holds wins.
     */
    private inline fun segmentAt(
        text: String,
        offset: Int,
        prototype: BreakIterator,
        predicate: (String) -> Boolean
    ): Pair<Int, Int>? {
        val iterator = prototype.clone() as BreakIterator
        iterator.setText(text)
        var segmentStart = iterator.first()
        var segmentEnd = iterator.next()
        var candidate: Pair<Int, Int>? = null
        while (segmentEnd != BreakIterator.DONE) {
            if (offset in segmentStart..segmentEnd) {
                val segment = text.substring(segmentStart, segmentEnd)
                if (predicate(segment)) {
                    candidate = segmentStart to segmentEnd
                    break
                }
                // Boundary position also belongs to the next segment; keep
                // scanning only when the offset sits exactly on this edge.
                if (offset != segmentEnd && offset != segmentStart) return null
            }
            segmentStart = segmentEnd
            segmentEnd = iterator.next()
        }
        return candidate
    }

    private fun trimToWordChars(text: String, start: Int, end: Int): IntRange? {
        var s = start
        var e = end
        while (s < e && !isWordChar(text[s])) s++
        while (e > s && !isWordChar(text[e - 1])) e--
        return if (s < e) s..(e - 1) else null
    }

    private fun isWordChar(c: Char): Boolean =
        c.isLetterOrDigit() || c == '_' || c == '\'' || c == '’'
}
