package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/**
 * Pure span-list editing helpers shared by paragraph, fragment, split and
 * merge operations. All offsets are UTF-16 [String] indices into the
 * concatenated [TextSpan.text] values.
 */
object TextSpanPolicy {

    fun text(spans: List<TextSpan>): String = spans.joinToString("") { it.text }

    fun length(spans: List<TextSpan>): Int = spans.sumOf { it.text.length }

    fun splitSpans(
        spans: List<TextSpan>,
        splitCharPosition: Int
    ): Pair<List<TextSpan>, List<TextSpan>> {
        val position = splitCharPosition.coerceIn(0, length(spans))
        val first = mutableListOf<TextSpan>()
        val second = mutableListOf<TextSpan>()
        var charCount = 0
        spans.forEach { span ->
            val spanEnd = charCount + span.text.length
            when {
                spanEnd <= position -> first += span
                charCount >= position -> second += span
                else -> {
                    val splitInSpan = position - charCount
                    first += span.copy(text = span.text.substring(0, splitInSpan))
                    second += span.copy(text = span.text.substring(splitInSpan))
                }
            }
            charCount = spanEnd
        }
        return first to second
    }

    fun removeRange(
        spans: List<TextSpan>,
        start: Int,
        end: Int
    ): List<TextSpan> {
        val from = start.coerceIn(0, length(spans))
        val to = end.coerceIn(from, length(spans))
        if (from == to) return spans
        val result = mutableListOf<TextSpan>()
        var offset = 0
        spans.forEach { span ->
            val spanStart = offset
            val spanEnd = offset + span.text.length
            offset = spanEnd
            if (spanEnd <= from || spanStart >= to) {
                result += span
                return@forEach
            }
            val keepStart = (from - spanStart).coerceIn(0, span.text.length)
            val keepEnd = (to - spanStart).coerceIn(0, span.text.length)
            if (keepStart > 0) result += span.copy(text = span.text.substring(0, keepStart))
            if (keepEnd < span.text.length) result += span.copy(text = span.text.substring(keepEnd))
        }
        return concat(result)
    }

    fun concat(vararg spanLists: List<TextSpan>): List<TextSpan> {
        val merged = mutableListOf<TextSpan>()
        spanLists.forEach { spans ->
            spans.forEach { span ->
                if (span.text.isEmpty()) return@forEach
                val previous = merged.lastOrNull()
                if (previous != null && sameStyle(previous, span)) {
                    merged[merged.lastIndex] = previous.copy(text = previous.text + span.text)
                } else {
                    merged += span
                }
            }
        }
        return merged.ifEmpty { listOf(TextSpan("")) }
    }

    fun insertText(
        spans: List<TextSpan>,
        offset: Int,
        text: String,
        style: TextSpan? = null
    ): List<TextSpan> {
        if (text.isEmpty()) return spans
        val position = offset.coerceIn(0, length(spans))
        val (prefix, suffix) = splitSpans(spans, position)
        val insertionStyle = style
            ?: CaretStylePolicy.typingSpan(spans, position)
        return concat(prefix, listOf(insertionStyle.copy(text = text)), suffix)
    }

    fun spanAt(spans: List<TextSpan>, index: Int): TextSpan? {
        var current = 0
        spans.forEach { span ->
            val end = current + span.text.length
            if (index < end) return span
            current = end
        }
        return spans.lastOrNull()
    }

    fun sameStyle(first: TextSpan, second: TextSpan): Boolean =
        first.copy(text = "") == second.copy(text = "")
}
