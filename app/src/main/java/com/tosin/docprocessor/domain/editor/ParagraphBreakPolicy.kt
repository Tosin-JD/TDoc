package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Editable-model contract for explicit breaks.
 *
 * `DocumentElement.Paragraph` boundaries are the only paragraph breaks.
 * A `\n` inside [TextSpan.text] is reserved for a soft line break (Shift+Enter,
 * pasted line breaks, or imported `w:br`/ODT line-break nodes). Writers split
 * span text on `\n` and emit real break markup instead of literal newlines.
 */
object ParagraphBreakPolicy {

    fun countSoftBreaks(spans: List<TextSpan>): Int =
        spans.sumOf { span -> span.text.count { it == '\n' } }

    fun containsSoftBreak(spans: List<TextSpan>): Boolean = countSoftBreaks(spans) > 0

    fun insertSoftBreak(spans: List<TextSpan>, offset: Int): List<TextSpan> =
        TextSpanPolicy.insertText(spans, offset, "\n")

    fun removeSoftBreak(spans: List<TextSpan>, offset: Int): List<TextSpan> {
        val text = TextSpanPolicy.text(spans)
        val length = text.length
        val position = offset.coerceIn(0, length)
        val breakIndex = when {
            position > 0 && text[position - 1] == '\n' -> position - 1
            position < length && text[position] == '\n' -> position
            else -> return spans
        }
        return TextSpanPolicy.removeRange(spans, breakIndex, breakIndex + 1)
    }
}
