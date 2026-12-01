package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/**
 * Clear-formatting policy (WF-D27).
 *
 * Removes *direct* character formatting while preserving document content
 * and non-formatting metadata:
 *
 * Cleared: bold/italic/underline/strike, super/subscript, hidden, fonts,
 * size, colour, highlight, shading, spacing/kerning/position, caps,
 * small caps, text effects, named character style.
 *
 * Preserved: [TextSpan.text], [TextSpan.hyperlink], [TextSpan.revision],
 * [TextSpan.language] (language is document metadata, not styling).
 */
object ClearFormattingPolicy {

    fun isClearableField(field: String): Boolean = field in CLEARABLE

    private val CLEARABLE = setOf(
        "bold", "italic", "underline", "strikethrough", "superscript",
        "subscript", "hidden", "font", "fontSize", "color", "highlight",
        "shading", "spacing", "kerning", "position", "caps", "smallCaps",
        "effects", "characterStyle"
    )

    fun clearedSpan(span: TextSpan): TextSpan =
        CharacterFormatPolicy.clearedSpan(span).copy(language = span.language)

    fun apply(
        spans: List<TextSpan>,
        start: Int,
        end: Int
    ): List<TextSpan> {
        val from = start.coerceIn(0, TextSpanPolicy.length(spans))
        val to = end.coerceIn(from, TextSpanPolicy.length(spans))
        if (from == to) return spans
        val result = mutableListOf<TextSpan>()
        var offset = 0
        spans.forEach { span ->
            val spanStart = offset
            val spanEnd = offset + span.text.length
            offset = spanEnd
            if (spanEnd <= from || spanStart >= to || span.text.isEmpty()) {
                result += span
                return@forEach
            }
            val keepStart = (from - spanStart).coerceIn(0, span.text.length)
            val keepEnd = (to - spanStart).coerceIn(0, span.text.length)
            if (keepStart > 0) result += span.copy(text = span.text.substring(0, keepStart))
            if (keepEnd > keepStart) {
                result += clearedSpan(span.copy(text = span.text.substring(keepStart, keepEnd)))
            }
            if (keepEnd < span.text.length) result += span.copy(text = span.text.substring(keepEnd))
        }
        return TextSpanPolicy.concat(result)
    }
}
