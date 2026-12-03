package com.tosin.docprocessor.domain.model.layout

/**
 * A "Ready-to-Paint" snapshot of a single sheet of paper.
 */
data class PageModel(
    val index: Int,
    val dimensions: PageDimensions,
    val elements: List<RenderableElement>,
    val headerElements: List<RenderableElement> = emptyList(),
    val footerElements: List<RenderableElement> = emptyList(),
    val sectionIndex: Int = 0,
    /** Authored page number (`w:pgNumType` start / continuous count), WF-J18. */
    val displayPageNumber: Int = index + 1,
    /** Body text-line numbers for the margin gutter (WF-J13). */
    val lineNumbers: List<LineNumberMark> = emptyList(),
    val state: PageState = PageState.CLEAN,
    val stableKey: String = "",
    val documentFingerprint: Long = 0L,
    /** Stable rich page identity derived from layout positions (P4-T12). */
    val layoutPageId: LayoutPageId? = null
) {
    /** Explicit render-pass view of the page body (TODO2 Phase 2/3). */
    val renderableElements: List<RenderableElement> get() = elements
}

/** One numbered body text line: [yPt] is the line top in page points. */
data class LineNumberMark(val yPt: Float, val number: Int)

enum class PageState {
    CLEAN,     // Ready to render
    DIRTY,     // Needs re-calculation
    MEASURING  // Currently being processed by the engine
}
