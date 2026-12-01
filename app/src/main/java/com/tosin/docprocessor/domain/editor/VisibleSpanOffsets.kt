package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.formatting.HiddenTextPolicy

/**
 * Offset mapping between a span list's *visible* text (what the editable
 * field contains when hidden runs do not occupy layout, WF-D16) and the full
 * span text (what the document model stores).
 *
 * Hidden spans keep their document offsets but contribute no visible
 * characters, so edits reported in field coordinates must be translated
 * before touching the model (TODO6 RC-g).
 */
object VisibleSpanOffsets {

    /** Spans whose text appears in the editable field for [showHiddenText]. */
    fun visibleSpans(spans: List<TextSpan>, showHiddenText: Boolean): List<TextSpan> =
        if (showHiddenText) {
            spans
        } else {
            spans.filter { HiddenTextPolicy.occupiesLayout(it.isHidden, showHiddenText) }
        }

    /** Builds the visible→full offset map for [spans]. */
    fun offsetMap(spans: List<TextSpan>, showHiddenText: Boolean): VisibleOffsetMap {
        val unitFullStart = mutableListOf<Int>()
        var full = 0
        spans.forEach { span ->
            if (HiddenTextPolicy.occupiesLayout(span.isHidden, showHiddenText)) {
                for (index in span.text.indices) unitFullStart += full + index
            }
            full += span.text.length
        }
        return VisibleOffsetMap(unitFullStart.toIntArray(), full)
    }
}

/**
 * Per-visible-UTF-16-unit full-text start offsets.
 *
 * - [startBoundary] is "right-attached": the full offset where visible char
 *   [index] begins, skipping hidden runs that precede it. Used as the start
 *   of a replaced range so hidden runs just before the range survive.
 * - [endBoundaryBefore] is "left-attached": the full offset just after
 *   visible char `index - 1`, before any hidden runs that follow it. Used as
 *   the end of a replaced range and as the caret insertion point so typed
 *   text groups with the preceding visible run.
 */
class VisibleOffsetMap internal constructor(
    private val unitFullStart: IntArray,
    val fullLength: Int
) {
    val visibleLength: Int get() = unitFullStart.size

    /** Full-text offset where visible char [index] begins ([fullLength] at/past end). */
    fun startBoundary(index: Int): Int {
        val i = index.coerceIn(0, visibleLength)
        return if (i >= visibleLength) fullLength else unitFullStart[i]
    }

    /** Full-text offset just after visible char `index - 1` (0 when index <= 0). */
    fun endBoundaryBefore(index: Int): Int {
        val i = index.coerceIn(0, visibleLength)
        return if (i <= 0) 0 else unitFullStart[i - 1] + 1
    }
}
