package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter
import kotlin.math.roundToInt

/*
 * Shared caret and selection-slice helpers for print-layout editors.
 *
 * Paragraph fragments expose document offsets via `charStart`; headings use
 * their own plain-text offsets. Passing `offsetBase` (the fragment's
 * `charStart`, or zero for a heading) lets both editors use the same mapping.
 */

/** Slice of [selection] that belongs to [elementId], if any. */
internal fun selectionSlice(
    selection: DocumentSelection?,
    elementId: String
): DocumentSelection.Range? = when (selection) {
    is DocumentSelection.Range -> selection.takeIf { it.elementId == elementId }
    is DocumentSelection.Parts -> selection.sliceFor(elementId)
    null -> null
}

/** Projects a document selection onto a field's local offsets. */
internal fun fieldSelectionFor(
    selection: DocumentSelection?,
    elementId: String,
    current: TextFieldValue,
    offsetBase: Int
): TextFieldValue? {
    if (current.composition != null) return null
    val slice = selectionSlice(selection, elementId)
    if (slice != null) {
        val start = (slice.min - offsetBase).coerceIn(0, current.text.length)
        val end = (slice.max - offsetBase).coerceIn(start, current.text.length)
        val range = TextRange(start, end)
        return if (current.selection != range) current.copy(selection = range) else null
    }
    // Any document selection state that does not project onto this field —
    // a Range for another element, an uncovered Parts slice, or no selection
    // at all — collapses a stale local range rather than resurrecting it on
    // remount/reactivation (TODO10A A.4).
    if (!current.selection.collapsed) {
        return current.copy(selection = TextRange(current.selection.min))
    }
    return null
}

/**
 * Converts [PositionedElement.bounds] components (page points) into the
 * renderer's pixel space — the same space [PrintSelectionEngine.highlightRects]
 * and the block painters draw into (TODO10A A.3). Takes primitives so the
 * conversion stays unit-testable (android.graphics.RectF is stubbed under
 * local unit tests).
 */
internal fun elementBoundsToPxRect(
    leftPt: Float,
    topPt: Float,
    rightPt: Float,
    bottomPt: Float,
    ptToPx: (Float) -> Float
): Rect = Rect(
    left = ptToPx(leftPt),
    top = ptToPx(topPt),
    right = ptToPx(rightPt),
    bottom = ptToPx(bottomPt)
)

/** Box placement shared by paragraph fragments and headings. */
@Composable
internal fun positionedEditorModifier(
    positionedElement: PositionedElement,
    pageScale: Float,
    unitConverter: UnitConverter,
    modifier: Modifier
): Modifier {
    val density = LocalDensity.current
    val xOffsetPx = unitConverter.ptToPx(positionedElement.bounds.left) * pageScale
    val yOffsetPx = unitConverter.ptToPx(positionedElement.bounds.top) * pageScale
    val widthPx = unitConverter.ptToPx(positionedElement.bounds.width()) * pageScale
    val heightPx = unitConverter.ptToPx(positionedElement.bounds.height()) * pageScale
    return modifier
        .offset { IntOffset(xOffsetPx.roundToInt(), yOffsetPx.roundToInt()) }
        .width(with(density) { widthPx.toDp() })
        .height(with(density) { heightPx.toDp() })
}

/** Converts a collapsed/non-collapsed field selection into a document selection. */
internal fun reportDocumentSelection(
    elementId: String,
    value: TextFieldValue,
    kind: DocumentSelection.Kind,
    offsetBase: Int = 0
): DocumentSelection = DocumentSelection(
    elementId = elementId,
    start = offsetBase + value.selection.min,
    end = offsetBase + value.selection.max,
    kind = kind
)
