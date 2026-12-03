package com.tosin.docprocessor.ui.editor.input

import com.tosin.docprocessor.domain.document.BlockTreeMapper
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.editor.RichDocumentSelectionEngine
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal
import com.tosin.docprocessor.domain.editor.WordBoundaryPolicy
import com.tosin.docprocessor.domain.layout.DocumentLayoutSnapshot
import com.tosin.docprocessor.domain.layout.RichLayoutSelectionBridge
import com.tosin.docprocessor.domain.layout.SelectionRect

/**
 * Pure gesture-to-model-selection controller for the native document surface.
 *
 * Tap, double-tap, long-press, drag and handle drags all resolve to
 * authoritative [DocumentRange] values through layout hit-testing; no Compose
 * field lifecycle or flat element list participates in the gesture.
 */
class DocumentGestureController(
    private val selectionEngine: RichDocumentSelectionEngine = RichDocumentSelectionEngine(),
    private val layoutBridge: RichLayoutSelectionBridge = RichLayoutSelectionBridge(selectionEngine)
) {

    enum class HandleSide { START, END }

    data class GestureSelection(
        val range: DocumentRange,
        val startHandle: SelectionRect?,
        val endHandle: SelectionRect?,
        val caret: SelectionRect?
    ) {
        val collapsed: Boolean get() = range.anchor == range.focus
    }

    data class MagnifierRequest(
        val x: Float,
        val y: Float,
        val caret: SelectionRect?
    )

    private var anchor: DocumentPosition? = null
    private var handleAnchor: DocumentPosition? = null
    private var activeHandle: HandleSide? = null

    /** Optional platform magnifier hook invoked during handle drags. */
    var onMagnifier: ((MagnifierRequest) -> Unit)? = null

    fun tap(
        document: ParsedDocument,
        snapshot: DocumentLayoutSnapshot,
        pageIndex: Int,
        x: Float,
        y: Float
    ): GestureSelection? {
        val position = layoutBridge.hitTest(snapshot, pageIndex, x, y) ?: return null
        anchor = position
        handleAnchor = null
        activeHandle = null
        return selectionFor(snapshot, DocumentRange(position, position))
    }

    fun doubleTap(
        document: ParsedDocument,
        snapshot: DocumentLayoutSnapshot,
        pageIndex: Int,
        x: Float,
        y: Float
    ): GestureSelection? {
        val position = layoutBridge.hitTest(snapshot, pageIndex, x, y) ?: return null
        val range = wordRangeAt(document, position) ?: DocumentRange(position, position)
        anchor = range.anchor
        handleAnchor = range.focus
        activeHandle = null
        return selectionFor(snapshot, range)
    }

    fun longPress(
        document: ParsedDocument,
        snapshot: DocumentLayoutSnapshot,
        pageIndex: Int,
        x: Float,
        y: Float
    ): GestureSelection? {
        val position = layoutBridge.hitTest(snapshot, pageIndex, x, y) ?: return null
        val range = wordRangeAt(document, position) ?: DocumentRange(position, position)
        anchor = range.anchor
        handleAnchor = range.focus
        activeHandle = null
        return selectionFor(snapshot, range)
    }

    /** Begins a free drag; the tap anchor stays fixed for the gesture. */
    fun beginDrag(
        document: ParsedDocument,
        snapshot: DocumentLayoutSnapshot,
        pageIndex: Int,
        x: Float,
        y: Float
    ): GestureSelection? {
        val position = layoutBridge.hitTest(snapshot, pageIndex, x, y) ?: return null
        anchor = position
        activeHandle = null
        return selectionFor(snapshot, DocumentRange(position, position))
    }

    fun drag(
        document: ParsedDocument,
        snapshot: DocumentLayoutSnapshot,
        pageIndex: Int,
        x: Float,
        y: Float
    ): GestureSelection? {
        val fixed = anchor ?: return null
        val focus = layoutBridge.hitTest(snapshot, pageIndex, x, y) ?: return null
        return selectionFor(snapshot, DocumentRange(fixed, focus))
    }

    /**
     * Starts dragging one of the two selection handles. The opposite endpoint
     * stays fixed so the selection can grow or shrink from either end.
     */
    fun beginHandleDrag(
        document: ParsedDocument,
        snapshot: DocumentLayoutSnapshot,
        side: HandleSide,
        range: DocumentRange
    ): Boolean {
        val normalized = selectionEngine.normalize(document, range) ?: return false
        activeHandle = side
        handleAnchor = if (side == HandleSide.START) normalized.focus else normalized.anchor
        anchor = handleAnchor
        return true
    }

    fun dragHandle(
        document: ParsedDocument,
        snapshot: DocumentLayoutSnapshot,
        pageIndex: Int,
        x: Float,
        y: Float
    ): GestureSelection? {
        val fixed = handleAnchor ?: anchor ?: return null
        val moving = layoutBridge.hitTest(snapshot, pageIndex, x, y) ?: return null
        val range = selectionFor(snapshot, DocumentRange(fixed, moving)) ?: return null
        onMagnifier?.invoke(MagnifierRequest(x, y, range.caret))
        return range
    }

    fun endGesture(): DocumentRange? {
        val result = handleAnchor?.let { DocumentRange(it, it) }
        anchor = null
        handleAnchor = null
        activeHandle = null
        return result
    }

    fun handlePositions(
        snapshot: DocumentLayoutSnapshot,
        range: DocumentRange
    ): Pair<SelectionRect?, SelectionRect?> {
        val normalized = range.normalized()
        return layoutBridge.caretFor(snapshot, normalized.anchor) to
            layoutBridge.caretFor(snapshot, normalized.focus)
    }

    private fun selectionFor(
        snapshot: DocumentLayoutSnapshot,
        range: DocumentRange
    ): GestureSelection {
        val geometry = layoutBridge.geometryFor(snapshot, range)
        return GestureSelection(
            range = geometry.range,
            startHandle = geometry.startHandle,
            endHandle = geometry.endHandle,
            caret = geometry.focusCaret
        )
    }

    private fun wordRangeAt(
        document: ParsedDocument,
        position: DocumentPosition
    ): DocumentRange? {
        val block = RichDocumentTraversal.find(document, position.blockId)?.block ?: return null
        val text = textOf(block)
        if (text.isEmpty()) return DocumentRange(position, position)
        val word = WordBoundaryPolicy.wordRangeAt(text, position.utf16Offset)
            ?: return DocumentRange(position, position)
        return DocumentRange(
            position.copy(utf16Offset = word.first),
            position.copy(utf16Offset = word.last + 1)
        )
    }

    private fun textOf(block: BlockNode): String = when (block) {
        is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
        is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
        else -> ""
    }
}
