package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement

/** Mutable cursor and document context for one full pagination run. */
internal data class PaginationState(
    var currentPageIndex: Int = 0,
    var currentY: Float = 0f,
    var currentDimensions: PageDimensions = PageDimensions.Default,
    /** Current column inside [currentDimensions]; 0 when single-column. */
    var currentColumn: Int = 0,
    var currentSectionIndex: Int = 0,
    /** sectionIndex -> (hasDifferentFirstPage, hasDifferentEvenOdd). */
    val sectionVariantFlags: MutableMap<Int, Pair<Boolean, Boolean>> = mutableMapOf(),
    /** Next authored page number (pageNumberStart / continuous count). */
    var nextDisplayNumber: Int = 1,
    /** Running body-line counter for line numbering (WF-J13). */
    var lineNumberCounter: Int = 0,
    var currentPageElements: MutableList<PositionedElement> = mutableListOf(),
    val pages: MutableList<PageModel> = mutableListOf(),
    val sectionStartPages: MutableSet<Int> = mutableSetOf(0),
    /** Header/footer stories and theme flag shared by every page finalize. */
    var headers: List<DocumentElement.HeaderFooter> = emptyList(),
    var footers: List<DocumentElement.HeaderFooter> = emptyList(),
    var isDarkMode: Boolean = false,
    /** Footnotes collected on the current page, flushed at page bottom on finalize. */
    val pendingFootnotes: MutableList<DocumentElement.Note> = mutableListOf(),
    /** Endnotes collected during the run, flushed at the end of the document. */
    val pendingEndnotes: MutableList<DocumentElement.Note> = mutableListOf()
) {
    /** Dimensions restricted to the current column for body flow (WF-J8). */
    val flowDimensions: PageDimensions
        get() = ColumnLayoutPolicy.flowDimensions(currentDimensions, currentColumn)
}
