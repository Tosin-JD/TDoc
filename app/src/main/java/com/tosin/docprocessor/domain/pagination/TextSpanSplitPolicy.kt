package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/** Pure UTF-16 character-offset split of a styled run list. */
internal object TextSpanSplitPolicy {

    fun split(
        spans: List<TextSpan>,
        splitCharPosition: Int
    ): Pair<List<TextSpan>, List<TextSpan>> {
        val first = mutableListOf<TextSpan>()
        val second = mutableListOf<TextSpan>()
        var consumed = 0
        for (span in spans) {
            val end = consumed + span.text.length
            when {
                end <= splitCharPosition -> first += span
                consumed >= splitCharPosition -> second += span
                else -> {
                    val at = splitCharPosition - consumed
                    first += span.copy(text = span.text.substring(0, at))
                    second += span.copy(text = span.text.substring(at))
                }
            }
            consumed = end
        }
        return first to second
    }
}
