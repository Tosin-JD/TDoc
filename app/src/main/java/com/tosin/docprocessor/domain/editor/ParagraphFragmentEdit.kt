package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement

/** Merges an edited fragment back into the master paragraph span list. */
object ParagraphFragmentEdit {

    fun mergeFragmentEdit(
        masterSpans: List<TextSpan>,
        charStart: Int,
        charEnd: Int,
        fragmentSpans: List<TextSpan>
    ): List<TextSpan> {
        val start = charStart.coerceIn(0, TextSpanPolicy.length(masterSpans))
        val end = charEnd.coerceIn(start, TextSpanPolicy.length(masterSpans))
        val (prefix, fromStart) = TextSpanPolicy.splitSpans(masterSpans, start)
        val fragmentLength = (end - start).coerceAtLeast(0)
        val (_, suffix) = TextSpanPolicy.splitSpans(fromStart, fragmentLength)
        return TextSpanPolicy.concat(prefix, fragmentSpans, suffix)
    }
}
