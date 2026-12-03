package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * Handles incremental pagination for efficient updates.
 *
 * Problem: If user edits Page 5 of a 100-page document, we don't want to
 * re-paginate all 100 pages on every keystroke. That would cause lag.
 *
 * Solution: "Dirty Region" strategy.
 * 1. Identify which element changed
 * 2. Re-paginate from the first element on the affected page onwards
 * 3. Splice: unchanged prefix pages + repaginated suffix pages
 *
 * Correctness note: the suffix repagination restarts page/section context, so
 * callers must only use this for single-section documents without line
 * numbering or page-parity header variants (see DefaultLayoutEngine.isIncrementalSafe).
 *
 * Performance: only the prefix before the edit is reused.
 */
/** Testable seam for the dirty-region update used by [DefaultLayoutEngine]. */
interface IncrementalLayoutOps {
    fun incrementalUpdate(
        previousPages: List<PageModel>,
        previousData: DocumentData,
        newData: DocumentData,
        dimensions: PageDimensions,
        changedElementIndex: Int,
        isDarkMode: Boolean = false
    ): List<PageModel>

    fun clearCache()
}

class IncrementalPaginator(
    private val printPaginator: PrintPaginator,
    textMeasurer: TextMeasurer,
    unitConverter: UnitConverter,
    registry: LayoutRegistry,
    flowController: FlowController,
    imageDimensionsProvider: ImageDimensionsProvider,
    imageLayoutConfig: ImageLayoutConfig = ImageLayoutConfig.Default
) : Paginator, IncrementalLayoutOps {

    /**
     * Perform an incremental update on existing pagination.
     *
     * @param previousPages The existing pagination from before the edit
     * @param previousData The previous document data
     * @param newData The updated document data
     * @param dimensions Page dimensions
     * @param changedElementIndex Index of the changed element in newData
     * @return Updated page list (minimal re-calculation)
     */
    override fun incrementalUpdate(
        previousPages: List<PageModel>,
        previousData: DocumentData,
        newData: DocumentData,
        dimensions: PageDimensions,
        changedElementIndex: Int,
        isDarkMode: Boolean
    ): List<PageModel> {
        if (changedElementIndex < 0 || changedElementIndex >= newData.content.size) {
            // Index out of range; do a full re-pagination
            return printPaginator.paginate(newData, dimensions, isDarkMode = isDarkMode)
        }

        val changedElement = newData.content[changedElementIndex]
        val previousElement = previousData.content.getOrNull(changedElementIndex)

        // Identical element → the pagination is unchanged. (A height-only
        // comparison is NOT sufficient: the element's rendered layout must be
        // rebuilt whenever its content changed.) Size changes are excluded:
        // index equality no longer implies element equality across an
        // insert/delete.
        if (previousData.content.size == newData.content.size && previousElement == changedElement) {
            return previousPages
        }

        // Step 3: Find the page where the edit is anchored. The anchor is the
        // old element at the first divergence, so deletions and insertions
        // repaginate the page that actually loses or gains content — never a
        // later page whose prefix would be stale.
        val affectedPageIndex = affectedPageIndexForEdit(
            previousPages = previousPages,
            previousData = previousData,
            newData = newData
        ) ?: return printPaginator.paginate(newData, dimensions, isDarkMode = isDarkMode)

        // Re-paginate from the FIRST element on the affected page so the
        // suffix starts on a page boundary — earlier elements on that page
        // must be re-flowed together with the change. [changedElementIndex]
        // is folded in so inserted blocks that precede the page's first
        // surviving old element are not skipped.
        val startIndex = suffixStartIndex(
            affectedPage = previousPages[affectedPageIndex],
            newData = newData,
            changedElementIndex = changedElementIndex
        ) ?: return printPaginator.paginate(newData, dimensions, isDarkMode = isDarkMode)
        val repaginatedPages = printPaginator.paginate(
            newData, dimensions, startIndex, isDarkMode = isDarkMode
        )
        if (repaginatedPages.isEmpty()) {
            return printPaginator.paginate(newData, dimensions, isDarkMode = isDarkMode)
        }

        // Repaginated pages restart at index 0 / display number 1; shift them
        // so they continue the document flow after the unchanged prefix.
        val displayOffset =
            ((previousPages.getOrNull(affectedPageIndex - 1)?.displayPageNumber ?: 0) + 1) -
                    repaginatedPages.first().displayPageNumber
        val suffixPages = repaginatedPages.mapIndexed { i, page ->
            page.copy(
                index = affectedPageIndex + i,
                displayPageNumber = page.displayPageNumber + displayOffset
            )
        }

        // paginate(startIndex) covers the whole suffix, so the merge is simply
        // unchanged prefix + repaginated suffix. (Section context, headers and
        // line numbering are only correct for single-section documents —
        // callers must guard on that.)
        val result = previousPages.take(affectedPageIndex).toMutableList()
        result.addAll(suffixPages)
        return result
    }

    /**
     * Detect if content was inserted or deleted (not just edited).
     *
     * @return true if content structure changed significantly
     */
    fun detectStructuralChange(
        previousData: DocumentData,
        newData: DocumentData,
        changedElementIndex: Int
    ): Boolean {
        val sizeDifference = kotlin.math.abs(previousData.content.size - newData.content.size)
        return sizeDifference > 0  // Size changed means elements were added/deleted
    }

    override fun paginate(
        data: DocumentData,
        dimensions: PageDimensions,
        startIndex: Int,
        isDarkMode: Boolean
    ): List<PageModel> {
        // For full pagination, delegate to PrintPaginator
        return printPaginator.paginate(data, dimensions, startIndex, isDarkMode = isDarkMode)
    }

    override fun estimatePageCount(
        data: DocumentData,
        dimensions: PageDimensions
    ): Int {
        return printPaginator.estimatePageCount(data, dimensions)
    }

    override fun clearCache() {
        printPaginator.clearCache()
    }

    /**
     * Get statistics about the incremental update for debugging.
     */
    data class UpdateStats(
        val elementIndexChanged: Int,
        val pageAffected: Int,
        val pagesRecalculated: Int,
        val settlementPageIndex: Int,
        val heightDifference: Float
    )
}

/**
 * Resolves which previous page anchors suffix repagination for an edit
 * (P4-T12 / P5-T11).
 *
 * The anchor is the *old* element at the first content divergence, so an
 * insertion repaginates the page the new block lands on and a deletion
 * repaginates the page that loses content — prefix pages containing only
 * unchanged earlier elements stay reusable. A pure tail append anchors on the
 * last page. Returns null when no safe anchor exists; callers must fall back
 * to full pagination.
 */
internal fun affectedPageIndexForEdit(
    previousPages: List<PageModel>,
    previousData: DocumentData,
    newData: DocumentData
): Int? {
    if (previousPages.isEmpty()) return null
    val divergence = firstDivergenceIndex(previousData.content, newData.content)
    if (divergence < 0) return null
    if (divergence < previousData.content.size) {
        findPageContainingElementId(previousPages, previousData.content[divergence].id)
            ?.let { return it }
        newData.content.getOrNull(divergence)?.id
            ?.let { findPageContainingElementId(previousPages, it) }
            ?.let { return it }
        return null
    }
    return previousPages.lastIndex
}

/**
 * First [DocumentData.content] index the suffix repagination must cover: the
 * earliest surviving element of the affected page, pulled back to
 * [changedElementIndex] when inserted blocks precede it (e.g. a prepend).
 */
internal fun suffixStartIndex(
    affectedPage: PageModel,
    newData: DocumentData,
    changedElementIndex: Int
): Int? {
    val idToIndex = newData.content.mapIndexed { index, element -> element.id to index }.toMap()
    val pageStart = affectedPage.elements
        .mapNotNull { idToIndex[it.elementId] ?: idToIndex[it.logicalElementId] }
        .minOrNull()
    return listOfNotNull(pageStart, changedElementIndex).minOrNull()
}

/** Index of the first page containing [elementId], or null. */
internal fun findPageContainingElementId(pages: List<PageModel>, elementId: String): Int? {
    for ((pageIndex, page) in pages.withIndex()) {
        if (page.elements.any {
                it.elementId == elementId || it.logicalElementId == elementId
            }
        ) {
            return pageIndex
        }
    }
    return null
}
