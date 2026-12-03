package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange

/**
 * Immutable, pure-Kotlin layout snapshot for a document revision.
 * Provides hit-testing, caret/selection geometry, and offscreen/cross-page
 * range reconstruction without `documentElements` or composed field lifecycles.
 */
data class DocumentLayoutSnapshot(
    val revision: LayoutRevision,
    val fragments: List<DocumentLayoutFragment>
) : LayoutHitTest {

    private val delegate: FragmentLayoutHitTest by lazy {
        FragmentLayoutHitTest(fragments.map { it.toLayoutFragment() })
    }

    override fun hitTest(pageIndex: Int, x: Float, y: Float): DocumentPosition? =
        delegate.hitTest(pageIndex, x, y)

    override fun rectsFor(range: DocumentRange): List<SelectionRect> {
        val normalized = range.normalized()
        return fragments.filter { fragment ->
            val fRange = fragment.modelRange
            fragment.modelStart.blockId == fragment.modelEnd.blockId &&
                DocumentRange.compare(fRange.anchor, normalized.focus) <= 0 &&
                DocumentRange.compare(normalized.anchor, fRange.focus) <= 0
        }.map { it.bounds }
    }

    override fun caretFor(position: DocumentPosition): SelectionRect? =
        delegate.caretFor(position)

    override fun fragmentFor(position: DocumentPosition): LayoutFragment? =
        fragments.firstOrNull { it.contains(position) }?.toLayoutFragment()

    fun fragmentsForPage(pageIndex: Int): List<DocumentLayoutFragment> =
        fragments.filter { it.pageIndex == pageIndex }

    fun reconstructRange(anchor: DocumentPosition, focus: DocumentPosition): DocumentRange =
        DocumentRange(anchor, focus).normalized()
}
