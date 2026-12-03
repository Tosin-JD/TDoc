package com.tosin.docprocessor.ui.editor

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.tosin.docprocessor.domain.editor.CaretDirection
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.SelectionCatalog
import com.tosin.docprocessor.domain.editor.TextFlowSelectionPolicy
import com.tosin.docprocessor.domain.editor.TextHit
import com.tosin.docprocessor.ui.editor.selection.SelectionSurfaceRegistry
import com.tosin.docprocessor.ui.editor.selection.toSelectionPoint
import com.tosin.docprocessor.ui.editor.selection.toSelectionRect

/** Composition local carrying the active [SelectionDragController]. */
val LocalSelectionDragController = staticCompositionLocalOf<SelectionDragController?> { null }

/**
 * Coordinates a caret/selection gesture that leaves its originating field.
 *
 * Measured surfaces live in [registry]; the controller owns only transient
 * gesture state and emits document selection/focus intents. Surface kinds,
 * ordering, text and lengths come from [catalog] — a pure-Kotlin projection
 * of the compatibility element list — so the gesture path never reads
 * `DocumentElement`s directly. Legacy bounds registrations remain for call
 * sites that have not reported a Compose `TextLayoutResult` yet, but are keyed
 * by unique [register.surfaceKey].
 */
class SelectionDragController(
    private val onSelection: (DocumentSelection) -> Unit,
    private val catalog: () -> SelectionCatalog,
    val registry: SelectionSurfaceRegistry = SelectionSurfaceRegistry(),
    private val onFocusCaret: (String, Int, DocumentSelection.Kind) -> Unit = { _, _, _ -> },
    private val onGestureEnd: () -> Unit = {}
) {

    /** Legacy editable surface: root bounds plus logical content coverage. */
    data class Entry(
        val bounds: Rect,
        val surfaceKey: String,
        val elementId: String,
        val startOffset: Int,
        val endOffset: Int
    )

    private val entries = mutableMapOf<String, Entry>()
    private var active: ActiveDrag? = null
    private var lastHit: TextHit? = null
    private var lastSelection: DocumentSelection? = null

    private data class ActiveDrag(
        val anchor: CrossSelectionPolicy.Anchor,
        val surfaceKey: String?
    )

    /**
     * Registers a legacy bounds-only surface. [surfaceKey] must be unique; a
     * logical element may have several fragments (print pages, wrapped rows).
     */
    fun register(
        elementId: String,
        bounds: Rect,
        startOffset: Int,
        endOffset: Int,
        surfaceKey: String = elementId,
        kind: DocumentSelection.Kind? = null
    ) {
        entries[surfaceKey] = Entry(bounds, surfaceKey, elementId, startOffset, endOffset)
        val cat = catalog()
        val elementIndex = cat.indexOf(elementId)
        if (elementIndex < 0) return
        registry.registerBounds(
            surfaceKey = surfaceKey,
            elementId = elementId,
            elementIndex = elementIndex,
            kind = kind ?: cat.kindOf(elementId),
            bounds = bounds.toSelectionRect(),
            fieldLength = (endOffset - startOffset).coerceAtLeast(0),
            contentStart = startOffset,
            contentEnd = endOffset,
            offsetBase = startOffset
        )
    }

    fun unregister(surfaceKey: String) {
        entries.remove(surfaceKey)
        registry.unregister(surfaceKey)
    }

    /** Document order index of [elementId], used by print fragments. */
    fun elementIndex(elementId: String): Int =
        catalog().indexOf(elementId).coerceAtLeast(0)

    /** Starts a word-selection drag at [position] (root coordinates). */
    fun beginWordSelection(position: Offset): Boolean {
        val hit = registry.hitTest(position.toSelectionPoint()) ?: return false
        val word = catalog().word(
            elementId = hit.surface.elementId,
            offset = hit.contentOffset
        ) ?: return false
        val midpoint = (word.start + word.end) / 2f
        val anchorOffset = if (hit.contentOffset >= midpoint) word.start else word.end
        active = ActiveDrag(
            anchor = CrossSelectionPolicy.Anchor(hit.surface.elementId, anchorOffset),
            surfaceKey = hit.surface.surfaceKey
        )
        lastHit = hit
        lastSelection = word
        onSelection(word)
        return true
    }

    /**
     * Continues a handle drag at [position]. [anchor] is the stationary end of
     * the selection in content offsets; [endpoint] (-1 start, +1 end, 0 caret)
     * is informational. Precise `TextLayoutResult` geometry is preferred, with
     * nearest measured line mapping used as a fallback.
     */
    fun drag(
        position: Offset,
        anchor: CrossSelectionPolicy.Anchor,
        endpoint: Int,
        anchorSurfaceKey: String? = null
    ) {
        if (active == null) active = ActiveDrag(anchor, anchorSurfaceKey)
        val hit = registry.hitTest(position.toSelectionPoint()) ?: targetAt(position) ?: return
        val cat = catalog()
        val selection = CrossSelectionPolicy.selectionBetweenBlocks(
            blocks = cat.textBlocks(),
            anchor = active!!.anchor,
            focus = CrossSelectionPolicy.Anchor(hit.surface.elementId, hit.contentOffset)
        )?.let { CrossSelectionPolicy.normalize(it, cat.orderMap()) } ?: return
        lastHit = hit
        lastSelection = selection
        onSelection(selection)
    }

    /** Continues the active gesture started by [beginWordSelection]. */
    fun drag(position: Offset) {
        val current = active ?: return
        drag(position, current.anchor, endpoint = 1, anchorSurfaceKey = current.surfaceKey)
    }

    /**
     * Ends the gesture. A collapsed caret drag focuses the destination so
     * typing continues there; range drags leave focus with its current owner.
     */
    fun end() {
        if (active != null && lastSelection?.collapsed == true) {
            lastHit?.let { hit ->
                onFocusCaret(hit.surface.elementId, hit.contentOffset, hit.surface.kind)
            }
        }
        active = null
        lastHit = null
        lastSelection = null
        onGestureEnd()
    }

    /**
     * Moves a collapsed caret across a surface boundary. Returns false for
     * intra-field steps so the field keeps its normal key handling.
     */
    fun moveCaret(
        elementId: String,
        contentOffset: Int,
        direction: CaretDirection,
        surfaceKey: String? = null
    ): Boolean {
        val anchor = registry.anchorFrom(elementId, contentOffset, surfaceKey) ?: return false
        val surfaces = registry.snapshot()
        val target = TextFlowSelectionPolicy.caretStep(surfaces, anchor, direction) ?: return false
        if (target.elementId == elementId && target.surfaceKey == anchor.surfaceKey) return false
        val kind = surfaces.firstOrNull { it.surfaceKey == target.surfaceKey }?.kind
            ?: DocumentSelection.Kind.PARAGRAPH_TEXT
        onFocusCaret(target.elementId, target.offset, kind)
        return true
    }

    /** Legacy bounds fallback when no `TextLayoutResult` has been reported. */
    private fun targetAt(position: Offset): TextHit? {
        val liveSurfaces = registry.snapshot()
        val surface = liveSurfaces
            .asSequence()
            .filter { it.bounds.width > 0f && it.bounds.height > 0f }
            .filter { surface ->
                // A list can retain geometry for rows that have scrolled away.
                // Keep fallback hits close to the active document flow.
                surface.bounds.distanceSquared(position.toSelectionPoint()) <= FALLBACK_HIT_DISTANCE_SQUARED
            }
            .minByOrNull { it.bounds.distanceSquared(position.toSelectionPoint()) }
            ?: return null
        val fieldOffset = TextFlowSelectionPolicy.fieldOffsetAt(surface, position.toSelectionPoint())
            .coerceIn(0, surface.fieldLength)
        return TextHit(
            surface = surface,
            fieldOffset = fieldOffset,
            contentOffset = surface.fieldToContent(fieldOffset)
        )
    }

    private companion object {
        const val FALLBACK_HIT_DISTANCE_SQUARED = 160f * 160f
    }
}
