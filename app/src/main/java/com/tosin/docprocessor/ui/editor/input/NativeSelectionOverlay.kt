package com.tosin.docprocessor.ui.editor.input

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.layout.DocumentLayoutSnapshot
import com.tosin.docprocessor.domain.layout.RichLayoutSelectionBridge
import com.tosin.docprocessor.domain.layout.SelectionRect

/**
 * Native selection/caret paint model derived from layout geometry.
 *
 * The model is pure Kotlin so it can be golden-tested without an Android
 * surface. [DocumentEditingView] paints these rectangles directly, which keeps
 * the caret and highlight aligned to the same glyph lines used for hit-testing
 * and removes the old overlay/field divergence.
 */
data class NativeSelectionOverlay(
    val selectionRects: List<SelectionRect>,
    val caretRect: SelectionRect?,
    val startHandle: SelectionRect?,
    val endHandle: SelectionRect?
) {
    val collapsed: Boolean get() = selectionRects.isEmpty()
}

/** Supplies the current paint overlay to the native view. */
fun interface NativeSelectionOverlaySource {
    fun overlay(): NativeSelectionOverlay?
}

class NativeSelectionGeometry(
    private val bridge: RichLayoutSelectionBridge = RichLayoutSelectionBridge()
) {
    fun overlayFor(
        snapshot: DocumentLayoutSnapshot,
        range: DocumentRange?
    ): NativeSelectionOverlay {
        if (range == null) return NativeSelectionOverlay(emptyList(), null, null, null)
        val geometry = bridge.geometryFor(snapshot, range)
        val caret = if (geometry.collapsed) geometry.focusCaret else null
        return NativeSelectionOverlay(
            selectionRects = geometry.rects,
            caretRect = caret,
            startHandle = geometry.startHandle,
            endHandle = geometry.endHandle
        )
    }

    fun caretFor(
        snapshot: DocumentLayoutSnapshot,
        position: DocumentPosition
    ): SelectionRect? = bridge.caretFor(snapshot, position)
}
