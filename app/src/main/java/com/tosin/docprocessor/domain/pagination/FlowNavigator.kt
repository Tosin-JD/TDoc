package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.style.LineNumberRestart

/** Cursor moves between columns and pages without touching document content. */
internal class FlowNavigator(
    private val finalizer: PageFinalizer
) {

    /** Flushes the current page; callers guard on `currentPageElements` when needed. */
    fun flushCurrentPage(state: PaginationState) {
        state.pages.add(finalizer.finalize(state))
        state.currentPageElements = mutableListOf()
        advanceCursor(state)
    }

    /** Explicit break on an empty page still emits a blank page (WF-J18). */
    fun appendBlankPage(state: PaginationState) = flushCurrentPage(state)

    fun advanceToNextPage(state: PaginationState) = flushCurrentPage(state)

    /** WF-J8: normal overflow fills the next column before turning the page. */
    fun advanceFlow(state: PaginationState) {
        val columnCount = state.currentDimensions.columnCount
        if (columnCount > 1 && state.currentColumn < columnCount - 1) {
            state.currentColumn++
            state.currentY = state.currentDimensions.bodyTop
        } else {
            flushCurrentPage(state)
        }
    }

    /** WF-J8: explicit column break — next column, or next page if last. */
    fun advanceColumn(state: PaginationState) {
        val columnCount = state.currentDimensions.columnCount
        if (columnCount > 1 && state.currentColumn < columnCount - 1) {
            state.currentColumn++
            state.currentY = state.currentDimensions.bodyTop
        } else {
            advanceToNextPage(state)
        }
    }

    private fun advanceCursor(state: PaginationState) {
        state.currentPageIndex++
        state.nextDisplayNumber++
        state.currentColumn = 0
        state.currentY = state.currentDimensions.bodyTop
        val spec = state.currentDimensions.lineNumbering ?: return
        if (spec.restart == LineNumberRestart.NEW_PAGE) {
            state.lineNumberCounter = spec.start - 1
        }
    }
}
