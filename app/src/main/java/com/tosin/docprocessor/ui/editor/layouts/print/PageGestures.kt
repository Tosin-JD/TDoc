package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import com.tosin.docprocessor.domain.editor.InsertObjectKind
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement

/**
 * Pointer gestures for a print page: tap-to-edit, drag-to-insert an object,
 * and long-press-to-select text in preview mode (WF-C32).
 */
class ShapeDragState {
    /** Finger position at drag start, in page pixels. */
    var start by mutableStateOf<Offset?>(null)
        private set

    /** Latest finger position, in page pixels. */
    var end by mutableStateOf<Offset?>(null)
        private set

    /** Clears the in-progress rectangle. */
    fun update(start: Offset?, end: Offset?) {
        this.start = start
        this.end = end
    }
}

/** Converts a screen-space offset into page points for hit testing. */
internal fun Offset.toPagePt(displayScale: Float, pxPerPt: Float): Offset = Offset(
    (x / displayScale) / pxPerPt,
    (y / displayScale) / pxPerPt
)

/**
 * A tap that landed on editable page text (TODO10A A.2): the positioned
 * fragment plus the offset inside its `StaticLayout`/field text. A null
 * [layoutTextOffset] means the tap hit element bounds without a retained
 * layout (e.g. an empty paragraph) — the caret falls back to the end.
 */
internal data class PrintTapTarget(
    val positionedElement: PositionedElement,
    val layoutTextOffset: Int?
)

/**
 * Installs all page gestures on the canvas surface.
 *
 * State stays in [ShapeDragState] so the composable itself remains stateless
 * with respect to the page; callbacks report intent to the ViewModel.
 */
internal fun Modifier.pageGestures(
    isEditable: Boolean,
    pageModel: PageModel,
    displayScale: Float,
    pxPerPt: Float,
    pendingObjectKind: InsertObjectKind?,
    selectionEngine: PrintSelectionEngine,
    shapeDrag: ShapeDragState,
    onEditElement: (PrintTapTarget?) -> Unit,
    onInsertObject: (
        kind: InsertObjectKind,
        leftPoints: Double,
        topPoints: Double,
        widthPoints: Double,
        heightPoints: Double
    ) -> Unit
): Modifier = this
    .pointerInput(isEditable, pageModel, displayScale) {
        if (!isEditable) return@pointerInput
        detectTapGestures(
            onTap = { tapOffset ->
                val tapPt = tapOffset.toPagePt(displayScale, pxPerPt)
                val textElements = pageModel.elements.filter {
                    it.element is DocumentElement.Paragraph ||
                            it.element is DocumentElement.SectionHeader
                }
                // Offset-accurate hit test against the retained StaticLayouts;
                // only body text elements are candidates so story blocks can
                // never become edit targets (TODO10A A.2).
                val hit = selectionEngine.hitTestIn(textElements, tapPt.x, tapPt.y)
                if (hit != null) {
                    onEditElement(PrintTapTarget(hit.element, hit.offset))
                } else {
                    // Elements without a retained layout (e.g. empty
                    // paragraphs) keep the legacy bounds hit: activate with no
                    // offset so the caret lands at the end.
                    val boundsHit = textElements.lastOrNull {
                        it.bounds.contains(tapPt.x, tapPt.y)
                    }
                    onEditElement(boundsHit?.let { PrintTapTarget(it, null) })
                }
            }
        )
    }
    .pointerInput(isEditable, pendingObjectKind, displayScale, pxPerPt) {
        val kind = pendingObjectKind ?: return@pointerInput
        if (!isEditable) return@pointerInput
        detectDragGestures(
            onDragStart = { offset ->
                shapeDrag.update(offset, offset)
            },
            onDrag = { change, _ ->
                change.consume()
                shapeDrag.update(shapeDrag.start, change.position)
            },
            onDragEnd = {
                val start = shapeDrag.start?.let { it.toPagePt(displayScale, pxPerPt) }
                val end = shapeDrag.end?.let { it.toPagePt(displayScale, pxPerPt) }
                if (start != null && end != null) {
                    onInsertObject(
                        kind,
                        minOf(start.x, end.x).toDouble(),
                        minOf(start.y, end.y).toDouble(),
                        kotlin.math.abs(end.x - start.x).toDouble(),
                        kotlin.math.abs(end.y - start.y).toDouble()
                    )
                }
                shapeDrag.update(null, null)
            },
            onDragCancel = { shapeDrag.update(null, null) }
        )
    }
    .pointerInput(isEditable, pageModel, displayScale, selectionEngine) {
        // WF-C32: long-press + drag selects page text in preview; edit mode
        // keeps its own gestures.
        if (isEditable) return@pointerInput
        detectDragGesturesAfterLongPress(
            onDragStart = { offset ->
                val pt = offset.toPagePt(displayScale, pxPerPt)
                selectionEngine.begin(pt.x, pt.y)
            },
            onDrag = { change, _ ->
                change.consume()
                val pt = change.position.toPagePt(displayScale, pxPerPt)
                selectionEngine.update(pt.x, pt.y)
            },
            onDragEnd = { },
            onDragCancel = { selectionEngine.clear() }
        )
    }
