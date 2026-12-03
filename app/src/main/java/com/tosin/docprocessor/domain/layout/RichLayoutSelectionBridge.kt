package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.editor.RichDocumentSelectionEngine
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal

/**
 * Authoritative selection geometry for the rich document model.
 *
 * The bridge is deliberately free of `DocumentElement`, Compose and Android
 * types. It consumes an immutable [DocumentLayoutSnapshot] and returns model
 * ranges plus glyph-aligned rectangles, so selection survives page/cell
 * remounts and can be reconstructed for pages that were never composed.
 */
class RichLayoutSelectionBridge(
    private val selectionEngine: RichDocumentSelectionEngine = RichDocumentSelectionEngine()
) {

    data class SelectionGeometry(
        val range: DocumentRange,
        val rects: List<SelectionRect>,
        val anchorCaret: SelectionRect?,
        val focusCaret: SelectionRect?,
        val startHandle: SelectionRect?,
        val endHandle: SelectionRect?
    ) {
        val collapsed: Boolean get() = range.anchor == range.focus
    }

    /** Maps a page point to a rich model position, or null outside fragments. */
    fun hitTest(
        snapshot: DocumentLayoutSnapshot,
        pageIndex: Int,
        x: Float,
        y: Float
    ): DocumentPosition? = snapshot.hitTest(pageIndex, x, y)

    /**
     * Normalizes and resolves [anchor]/[focus] against the current document and
     * layout. Returns null when either endpoint no longer exists.
     */
    fun selectionFor(
        document: ParsedDocument,
        snapshot: DocumentLayoutSnapshot,
        anchor: DocumentPosition,
        focus: DocumentPosition
    ): SelectionGeometry? {
        val range = selectionEngine.normalize(document, DocumentRange(anchor, focus)) ?: return null
        return geometryFor(snapshot, range)
    }

    /** Resolves an already-normalized range without re-validating the model. */
    fun geometryFor(snapshot: DocumentLayoutSnapshot, range: DocumentRange): SelectionGeometry {
        val normalized = range.normalized()
        val anchorCaret = snapshot.caretFor(normalized.anchor)
        val focusCaret = snapshot.caretFor(normalized.focus)
        return SelectionGeometry(
            range = normalized,
            rects = rectsFor(snapshot, normalized),
            anchorCaret = anchorCaret,
            focusCaret = focusCaret,
            startHandle = anchorCaret,
            endHandle = focusCaret
        )
    }

    /**
     * Returns glyph-aligned rectangles for every fragment touched by [range].
     *
     * Fragments are ordered in document flow, so cross-block and cross-page
     * selections emit one rectangle per visual line/fragment without requiring
     * the pages to be composed.
     */
    fun rectsFor(snapshot: DocumentLayoutSnapshot, range: DocumentRange): List<SelectionRect> {
        val fragments = snapshot.fragments
        if (fragments.isEmpty()) return emptyList()
        val normalized = range.normalized()
        val anchor = locate(fragments, normalized.anchor) ?: return emptyList()
        val focus = locate(fragments, normalized.focus) ?: return emptyList()
        val start = if (anchor.index <= focus.index) anchor else focus
        val end = if (anchor.index <= focus.index) focus else anchor

        val rects = mutableListOf<SelectionRect>()
        for (index in start.index..end.index) {
            val fragment = fragments[index]
            val left = if (index == start.index) {
                xFor(fragment, start.position.utf16Offset)
            } else {
                fragment.bounds.left
            }
            val right = if (index == end.index) {
                xFor(fragment, end.position.utf16Offset)
            } else {
                fragment.bounds.right
            }
            if (right < left) {
                rects += SelectionRect(
                    left = right,
                    top = fragment.bounds.top,
                    right = left,
                    bottom = fragment.bounds.bottom
                )
            } else {
                rects += SelectionRect(
                    left = left,
                    top = fragment.bounds.top,
                    right = right,
                    bottom = fragment.bounds.bottom
                )
            }
        }
        return rects
    }

    /** Caret rectangle for a model position using the same glyph geometry. */
    fun caretFor(snapshot: DocumentLayoutSnapshot, position: DocumentPosition): SelectionRect? =
        snapshot.caretFor(position)

    /**
     * Builds a whole-document range from the first and last text-bearing rich
     * block. Unsupported/opaque blocks are skipped rather than flattened.
     */
    fun wholeDocumentSelection(document: ParsedDocument): DocumentRange? {
        val textBlocks = RichDocumentTraversal.allBlocks(document).filter {
            RichDocumentTraversal.textLength(it.block) > 0
        }
        val first = textBlocks.firstOrNull() ?: return null
        val last = textBlocks.lastOrNull() ?: return null
        val start = DocumentPosition(first.id, utf16Offset = 0)
        val end = DocumentPosition(
            last.id,
            utf16Offset = RichDocumentTraversal.textLength(last.block)
        )
        return DocumentRange(start, end)
    }

    /** Re-normalizes a selection after an edit or layout remap. */
    fun remap(
        document: ParsedDocument,
        range: DocumentRange?,
        preferredRevision: Long
    ): DocumentRange? = selectionEngine.remap(document, range, preferredRevision)

    private data class Located(
        val index: Int,
        val position: DocumentPosition
    )

    private fun locate(
        fragments: List<DocumentLayoutFragment>,
        position: DocumentPosition
    ): Located? {
        var nearest: Located? = null
        fragments.forEachIndexed { index, fragment ->
            if (fragment.blockId != position.blockId.value) return@forEachIndexed
            val start = fragment.modelStart.utf16Offset
            val end = fragment.modelEnd.utf16Offset
            if (position.utf16Offset in start..end) {
                return Located(index, position)
            }
            val distance = when {
                position.utf16Offset < start -> start - position.utf16Offset
                else -> position.utf16Offset - end
            }
            if (nearest == null || distance < nearestDistance(fragments, nearest!!, position)) {
                nearest = Located(index, position)
            }
        }
        return nearest
    }

    private fun nearestDistance(
        fragments: List<DocumentLayoutFragment>,
        located: Located,
        position: DocumentPosition
    ): Int {
        val fragment = fragments[located.index]
        val start = fragment.modelStart.utf16Offset
        val end = fragment.modelEnd.utf16Offset
        return when {
            position.utf16Offset < start -> start - position.utf16Offset
            position.utf16Offset > end -> position.utf16Offset - end
            else -> 0
        }
    }

    private fun xFor(fragment: DocumentLayoutFragment, offset: Int): Float {
        val start = fragment.modelStart.utf16Offset
        val end = fragment.modelEnd.utf16Offset
        val span = (end - start).coerceAtLeast(1)
        val fraction = ((offset - start).coerceIn(0, span)).toFloat() / span
        return fragment.bounds.left + (fragment.bounds.right - fragment.bounds.left) * fraction
    }
}
