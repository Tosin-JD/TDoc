package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.CaretDirection
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter
import com.tosin.docprocessor.ui.editor.SelectionDragController
import com.tosin.docprocessor.ui.editor.selection.toSelectionRect
import kotlin.math.roundToInt

/*
 * Shared caret, selection-slice and geometry helpers for print-layout editors.
 *
 * Paragraph fragments expose document offsets via `charStart`; headings use
 * their own plain-text offsets. Passing `offsetBase` (the fragment's
 * `charStart`, or zero for a heading) lets both editors use the same mapping
 * without duplicating WF-C12/C13 selection logic.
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
    // A multi-element selection that no longer covers this field collapses
    // its stale local range rather than leaving a stray highlight behind.
    if (selection is DocumentSelection.Parts && !current.selection.collapsed) {
        return current.copy(selection = TextRange(current.selection.min))
    }
    return null
}

/** Maps a handle endpoint back to a document offset for cross-block dragging. */
internal fun anchorLogicalOffset(
    selection: DocumentSelection?,
    elementId: String,
    fieldSelection: TextRange,
    endpoint: Int,
    offsetBase: Int
): Int {
    val slice = selectionSlice(selection, elementId)
    if (slice != null) {
        return if (endpoint == -1) slice.max else slice.min
    }
    val local = if (endpoint == -1) fieldSelection.max else fieldSelection.min
    return offsetBase + local
}

/** Unique registry key for one print fragment of a logical element. */
internal fun printSurfaceKey(positionedElement: PositionedElement): String =
    "print:${positionedElement.logicalElementId}:" +
        "${positionedElement.pageIndex}:${positionedElement.fragmentIndex}:" +
        positionedElement.charStart

/** Builds the callback used by thumb-friendly text-field handle drags, if a controller is present. */
internal fun handleDragPosition(
    dragController: SelectionDragController?,
    surfaceKey: String,
    elementId: String,
    selection: DocumentSelection?,
    fieldSelection: TextRange,
    offsetBase: Int
): ((Offset, Int) -> Unit)? = dragController?.let { controller ->
    { position: Offset, endpoint: Int ->
        controller.drag(
            position = position,
            anchor = CrossSelectionPolicy.Anchor(
                elementId = elementId,
                offset = anchorLogicalOffset(
                    selection = selection,
                    elementId = elementId,
                    fieldSelection = fieldSelection,
                    endpoint = endpoint,
                    offsetBase = offsetBase
                )
            ),
            endpoint = endpoint,
            anchorSurfaceKey = surfaceKey
        )
    }
}

/** Feeds print fragment geometry into the shared cross-block registry. */
internal fun reportPrintTextLayout(
    dragController: SelectionDragController?,
    surfaceKey: String,
    elementId: String,
    kind: DocumentSelection.Kind,
    layout: TextLayoutResult,
    bounds: Rect,
    contentStart: Int,
    contentEnd: Int
) {
    val controller = dragController ?: return
    if (layout.layoutInput.text.length < contentEnd - contentStart) return
    controller.registry.registerLayout(
        surfaceKey = surfaceKey,
        elementId = elementId,
        // Fragments of one logical element share its document index and are
        // ordered inside it by `contentStart` and `surfaceKey`.
        elementIndex = controller.elementIndex(elementId),
        kind = kind,
        layout = layout,
        fieldLength = layout.layoutInput.text.length,
        fieldOffsetStart = 0,
        contentStart = contentStart,
        contentEnd = contentEnd,
        offsetBase = contentStart
    )
    controller.registry.registerBounds(surfaceKey, bounds.toSelectionRect())
}

/** Requests cross-fragment/page caret movement; false keeps field-local keys. */
internal fun reportPrintNavigationKey(
    controller: SelectionDragController?,
    surfaceKey: String,
    elementId: String,
    value: TextFieldValue,
    direction: CaretDirection,
    offsetBase: Int
): Boolean {
    if (controller == null || !value.selection.collapsed) return false
    return controller.moveCaret(
        elementId = elementId,
        contentOffset = offsetBase + value.selection.min,
        direction = direction,
        surfaceKey = surfaceKey
    )
}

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
        .heightIn(min = with(density) { heightPx.toDp() })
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
