package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/**
 * Pure helpers to splice span lists at a content offset (WF-C16).
 * Offsets are UTF-16 indices into the concatenated [TextSpan.text] values.
 */
object SpanSplicer {

    /**
     * Inserts [insertion] into [spans] at [offset], merging adjacent runs that
     * share style via [TextSpanPolicy.concat].
     */
    fun splice(
        spans: List<TextSpan>,
        offset: Int,
        insertion: List<TextSpan>
    ): List<TextSpan> {
        if (insertion.isEmpty() || insertion.all { it.text.isEmpty() }) {
            return TextSpanPolicy.concat(spans)
        }
        val (prefix, suffix) = TextSpanPolicy.splitSpans(spans, offset)
        return TextSpanPolicy.concat(prefix, insertion, suffix)
    }
}
