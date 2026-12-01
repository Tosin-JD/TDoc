package com.tosin.docprocessor.domain.pagination

import android.graphics.RectF
import com.tosin.docprocessor.domain.document.model.style.LineNumberRestart
import com.tosin.docprocessor.domain.model.layout.LineNumberMark
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PageState
import com.tosin.docprocessor.domain.model.layout.PositionedElement

/** Builds finished pages: vertical alignment, line numbers, header/footer bands. */
internal class PageFinalizer(
    private val headerFooterBinder: HeaderFooterPageBinder,
    private val measurer: ElementMeasurer? = null
) {

    fun finalize(state: PaginationState): PageModel {
        val dimensions = state.currentDimensions
        val bodyElements = applyVerticalAlign(state.currentPageElements.toList(), dimensions)
        val footnoteElements = layoutPendingFootnotes(state, dimensions)
        val pageElements = bodyElements + footnoteElements
        val page = createPage(
            index = state.currentPageIndex,
            elements = pageElements,
            dimensions = dimensions,
            sectionIndex = state.currentSectionIndex,
            displayPageNumber = state.nextDisplayNumber
        )
        val withLines = attachLineNumbers(page, state)
        return headerFooterBinder.attach(withLines, state)
    }

    /** Places pending footnotes at the bottom of the page above [dimensions.bodyBottom]. */
    private fun layoutPendingFootnotes(
        state: PaginationState,
        dimensions: PageDimensions
    ): List<PositionedElement> {
        if (state.pendingFootnotes.isEmpty()) return emptyList()
        val activeMeasurer = measurer ?: run {
            state.pendingFootnotes.clear()
            return emptyList()
        }
        val notes = state.pendingFootnotes.toList()
        state.pendingFootnotes.clear()
        val measured = notes.map { note ->
            val height = activeMeasurer.heightOf(note, dimensions)
            note to height
        }
        val totalHeight = measured.sumOf { it.second.toDouble() }.toFloat()
        var y = (dimensions.bodyBottom - totalHeight).coerceAtLeast(dimensions.bodyTop)
        return measured.map { (note, height) ->
            val bounds = RectF(
                dimensions.marginLeft,
                y,
                dimensions.width - dimensions.marginRight,
                y + height
            )
            y += height
            PositionedElement(
                elementId = note.id,
                element = note,
                pageIndex = state.currentPageIndex,
                bounds = bounds
            )
        }
    }

    fun emptyPage(index: Int, dimensions: PageDimensions, state: PaginationState): PageModel =
        headerFooterBinder.attach(
            PageModel(index = index, dimensions = dimensions, elements = emptyList(), state = PageState.CLEAN),
            state
        )

    /** WF-J11: shift body content for `center`/`both` vertical alignment. */
    private fun applyVerticalAlign(
        elements: List<PositionedElement>,
        dimensions: PageDimensions
    ): List<PositionedElement> {
        val align = dimensions.verticalAlign?.lowercase() ?: return elements
        if (align != "center" && align != "both") return elements
        if (elements.isEmpty()) return elements
        val contentTop = elements.minOf { it.bounds.top }
        val contentBottom = elements.maxOf { it.bounds.bottom }
        val extra = dimensions.bodyBottom - contentBottom
        if (extra <= 0f) return elements
        if (align == "center") {
            val offset = extra / 2f
            return elements.map { element ->
                RectF(element.bounds).also { it.offset(0f, offset) }
                    .let { rect -> element.copy(bounds = rect) }
            }
        }
        // "both": distribute the slack as even gaps between blocks.
        val sorted = elements.sortedBy { it.bounds.top }
        val gaps = sorted.size - 1
        if (gaps <= 0) return elements
        val perGap = extra / gaps
        var shift = 0f
        return sorted.map { element ->
            val moved = RectF(element.bounds).also { it.offset(0f, shift) }
                .let { rect -> element.copy(bounds = rect) }
            shift += perGap
            moved
        }
    }

    /** WF-J13: numbers body text lines into the left margin. */
    private fun attachLineNumbers(page: PageModel, state: PaginationState): PageModel {
        val spec = page.dimensions.lineNumbering ?: return page
        val isSectionStart = page.index in state.sectionStartPages
        if (spec.restart == LineNumberRestart.NEW_PAGE) {
            state.lineNumberCounter = spec.start - 1
        } else if (spec.restart == LineNumberRestart.NEW_SECTION && isSectionStart) {
            state.lineNumberCounter = spec.start - 1
        }
        val marks = mutableListOf<LineNumberMark>()
        page.elements.forEach { positioned ->
            val layout = (positioned.layoutResult as? LayoutResult.TextLayout)?.layout ?: return@forEach
            for (line in 0 until layout.lineCount) {
                state.lineNumberCounter++
                val ordinal = state.lineNumberCounter - spec.start + 1
                if (ordinal >= 0 && ordinal % spec.countBy == 0) {
                    marks += LineNumberMark(
                        yPt = positioned.bounds.top + layout.getLineTop(line),
                        number = state.lineNumberCounter
                    )
                }
            }
        }
        return page.copy(lineNumbers = marks)
    }

    private fun createPage(
        index: Int,
        elements: List<PositionedElement>,
        dimensions: PageDimensions,
        sectionIndex: Int = 0,
        displayPageNumber: Int = index + 1
    ): PageModel = PageModel(
        index = index,
        dimensions = dimensions,
        elements = elements,
        sectionIndex = sectionIndex,
        displayPageNumber = displayPageNumber,
        state = PageState.CLEAN
    )
}
