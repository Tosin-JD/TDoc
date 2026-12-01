package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import java.util.concurrent.atomic.AtomicInteger

/**
 * Typed boundary between the parse phase and the render phase.
 *
 * Layout owns pagination only. It never mutates the document and never touches
 * Android/Compose UI types beyond the already-domain-owned [PageModel].
 */
interface LayoutEngine {

    /** Safe default for pre-layout/test use: no pages, no work, stable count. */
    object Noop : LayoutEngine {
        override fun paginate(
            data: DocumentData,
            dimensions: PageDimensions,
            isDarkMode: Boolean
        ) = Snapshot()

        override fun update(
            previous: Snapshot?,
            previousData: DocumentData?,
            currentData: DocumentData,
            dimensions: PageDimensions,
            isDarkMode: Boolean
        ) = Snapshot()

        override fun estimate(data: DocumentData, dimensions: PageDimensions): Int = 0
        override fun invalidate() = Unit
        override fun stats(): Stats = Stats()
    }

    data class Snapshot(
        val pages: List<PageModel> = emptyList(),
        val estimatedPageCount: Int = 0,
        val isFinal: Boolean = false
    )

    data class Stats(val fullRuns: Int = 0, val incrementalRuns: Int = 0)

    fun paginate(
        data: DocumentData,
        dimensions: PageDimensions,
        isDarkMode: Boolean = false
    ): Snapshot

    fun update(
        previous: Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        isDarkMode: Boolean = false
    ): Snapshot

    /**
     * Incremental edit entry point used by the editor (TODO2 Phase 4). Engines
     * that do not implement hinted updates fall back to the normal diff-based
     * [update] path.
     */
    fun updateAfterEdit(
        previous: Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        changedElementIndex: Int,
        isDarkMode: Boolean = false
    ): Snapshot = update(previous, previousData, currentData, dimensions, isDarkMode)

    fun estimate(data: DocumentData, dimensions: PageDimensions): Int

    fun invalidate()

    fun stats(): Stats
}

/**
 * Default implementation wrapping the existing full and incremental paginators.
 *
 * Incremental updates are used only when [PaginationChangeDetector] reports a
 * same-size tail edit and the document has no section/parity/line-numbering
 * context that suffix repagination could lose. Everything else falls back to
 * full pagination.
 */
class DefaultLayoutEngine(
    private val fullPaginator: Paginator,
    private val incrementalPaginator: IncrementalLayoutOps? = null
) : LayoutEngine {

    private val fullRuns = AtomicInteger()
    private val incrementalRuns = AtomicInteger()

    override fun paginate(
        data: DocumentData,
        dimensions: PageDimensions,
        isDarkMode: Boolean
    ): LayoutEngine.Snapshot {
        fullRuns.incrementAndGet()
        val pages = stabilize(fullPaginator.paginate(data, dimensions, isDarkMode = isDarkMode), data)
        return LayoutEngine.Snapshot(pages, pages.size, isFinal = true)
    }

    override fun update(
        previous: LayoutEngine.Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        isDarkMode: Boolean
    ): LayoutEngine.Snapshot = updateWithHint(previous, previousData, currentData, dimensions, null, isDarkMode)

    override fun updateAfterEdit(
        previous: LayoutEngine.Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        changedElementIndex: Int,
        isDarkMode: Boolean
    ): LayoutEngine.Snapshot = updateWithHint(
        previous, previousData, currentData, dimensions, changedElementIndex, isDarkMode
    )

    private fun updateWithHint(
        previous: LayoutEngine.Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        changedElementIndex: Int?,
        isDarkMode: Boolean
    ): LayoutEngine.Snapshot {
        val change = PaginationChangeDetector.detect(
            previous = previousData,
            current = currentData,
            changedElementIndex = changedElementIndex
        )
        if (change.kind == PaginationChangeKind.NO_CHANGE && previous != null) return previous

        if (change.kind == PaginationChangeKind.TAIL_CHANGE &&
            previous != null && previousData != null &&
            incrementalPaginator != null &&
            isIncrementalSafe(currentData, dimensions)
        ) {
            val pages = incrementalPaginator.incrementalUpdate(
                previousPages = previous.pages,
                previousData = previousData,
                newData = currentData,
                dimensions = dimensions,
                changedElementIndex = change.changedIndex,
                isDarkMode = isDarkMode
            )
            incrementalRuns.incrementAndGet()
            val stabilized = stabilize(pages, currentData)
            return LayoutEngine.Snapshot(stabilized, stabilized.size, isFinal = true)
        }

        return paginate(currentData, dimensions, isDarkMode)
    }

    override fun estimate(data: DocumentData, dimensions: PageDimensions): Int =
        fullPaginator.estimatePageCount(data, dimensions)

    override fun invalidate() {
        fullPaginator.clearCache()
        incrementalPaginator?.clearCache()
    }

    override fun stats(): LayoutEngine.Stats = LayoutEngine.Stats(
        fullRuns = fullRuns.get(),
        incrementalRuns = incrementalRuns.get()
    )

    private fun stabilize(pages: List<PageModel>, data: DocumentData): List<PageModel> {
        val fingerprint = data.content.hashCode().toLong()
        return pages.mapIndexed { index, page ->
            val firstElementId = page.elements.firstOrNull()?.elementId.orEmpty()
            page.copy(
                stableKey = "${firstElementId}_$index",
                documentFingerprint = fingerprint
            )
        }
    }

    private fun isIncrementalSafe(
        data: DocumentData,
        dimensions: PageDimensions
    ): Boolean {
        val content = data.content
        val sectionCount = content.count { it is DocumentElement.Section }
        if (sectionCount > 1) return false
        if (sectionCount == 1 && content.indexOfFirst { it is DocumentElement.Section } > 0) return false
        return dimensions.lineNumbering == null &&
            !dimensions.hasDifferentFirstPage &&
            !dimensions.hasDifferentEvenOdd
    }
}
