package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.DocumentRevision

data class LayoutRevision(
    val documentRevision: DocumentRevision,
    val widthKey: Int,
    val fontScaleKey: Int
)

data class SelectionRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class LayoutFragment(
    val pageIndex: Int,
    val blockId: String,
    val charStart: Int,
    val charEnd: Int,
    val bounds: SelectionRect,
    /** Authoritative document-model endpoints for this visual fragment. */
    val modelStart: DocumentPosition,
    val modelEnd: DocumentPosition
) {
    val modelRange: DocumentRange
        get() = DocumentRange(modelStart, modelEnd)

    fun contains(position: DocumentPosition): Boolean {
        if (modelStart.blockId != modelEnd.blockId || position.blockId != modelStart.blockId) {
            return false
        }
        val range = modelRange.normalized()
        val point = DocumentRange(position, position)
        return DocumentRange.compare(range.anchor, point.anchor) <= 0 &&
            DocumentRange.compare(point.focus, range.focus) <= 0
    }
}

data class LayoutSelection(
    val range: DocumentRange,
    val anchorRect: SelectionRect? = null,
    val focusRect: SelectionRect? = null
)

interface LayoutHitTest {
    fun hitTest(pageIndex: Int, x: Float, y: Float): DocumentPosition?
    fun rectsFor(range: DocumentRange): List<SelectionRect>
    fun caretFor(position: DocumentPosition): SelectionRect?

    /** Returns the laid-out fragment whose model range owns this position. */
    fun fragmentFor(position: DocumentPosition): LayoutFragment? = null

    /** Maps selection geometry back to authoritative model endpoints. */
    fun selectionFor(anchor: DocumentPosition, focus: DocumentPosition): LayoutSelection =
        LayoutSelection(DocumentRange(anchor, focus), caretFor(anchor), caretFor(focus))
}

interface LayoutRevisionCache {
    fun revision(): LayoutRevision?
    fun invalidate(blockIds: Set<String>)
    fun clear()
}

/** Immutable, pure-Kotlin layout hit-test implementation for a page snapshot. */
class FragmentLayoutHitTest(
    private val fragments: List<LayoutFragment>
) : LayoutHitTest {
    override fun hitTest(pageIndex: Int, x: Float, y: Float): DocumentPosition? {
        val candidates = fragments.filter { it.pageIndex == pageIndex && it.bounds.contains(x, y) }
        return candidates.minByOrNull {
            val cx = (it.bounds.left + it.bounds.right) / 2f
            val cy = (it.bounds.top + it.bounds.bottom) / 2f
            (cx - x) * (cx - x) + (cy - y) * (cy - y)
        }?.let { fragment ->
            val fraction = ((x - fragment.bounds.left) /
                (fragment.bounds.right - fragment.bounds.left).coerceAtLeast(1f))
                .coerceIn(0f, 1f)
            val charCount = (fragment.modelEnd.utf16Offset - fragment.modelStart.utf16Offset)
                .coerceAtLeast(0)
            DocumentPosition(
                fragment.modelStart.blockId,
                utf16Offset = fragment.modelStart.utf16Offset +
                    (fraction * charCount).toInt().coerceIn(0, charCount)
            )
        }
    }

    override fun rectsFor(range: DocumentRange): List<SelectionRect> {
        val normalized = range.normalized()
        return fragments.filter { fragment ->
            fragment.modelStart.blockId == fragment.modelEnd.blockId &&
                fragment.modelStart.blockId == normalized.anchor.blockId &&
                fragment.modelRange.normalized().overlaps(normalized)
        }.map { it.bounds }
    }

    override fun caretFor(position: DocumentPosition): SelectionRect? =
        fragments.firstOrNull { it.contains(position) }?.let { fragment ->
            val charCount = (fragment.modelEnd.utf16Offset - fragment.modelStart.utf16Offset)
                .coerceAtLeast(1)
            val fraction = ((position.utf16Offset - fragment.modelStart.utf16Offset)
                .coerceIn(0, charCount).toFloat()) / charCount
            val x = fragment.bounds.left +
                (fragment.bounds.right - fragment.bounds.left) * fraction
            SelectionRect(x, fragment.bounds.top, x, fragment.bounds.bottom)
        }

    override fun fragmentFor(position: DocumentPosition): LayoutFragment? =
        fragments.firstOrNull { it.contains(position) }
}

private fun SelectionRect.contains(x: Float, y: Float): Boolean =
    x in left..right && y in top..bottom

private fun DocumentRange.overlaps(other: DocumentRange): Boolean {
    val left = normalized()
    val right = other.normalized()
    if (left.anchor.blockId != right.anchor.blockId) return false
    return left.anchor.utf16Offset <= right.focus.utf16Offset &&
        right.anchor.utf16Offset <= left.focus.utf16Offset
}
