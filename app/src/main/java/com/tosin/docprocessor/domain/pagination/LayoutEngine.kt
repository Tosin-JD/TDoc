package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.layout.LayoutRevision
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutPageId
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement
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
            isDarkMode: Boolean,
            revision: LayoutRevision?
        ) = Snapshot()

        override fun update(
            previous: Snapshot?,
            previousData: DocumentData?,
            currentData: DocumentData,
            dimensions: PageDimensions,
            isDarkMode: Boolean,
            revision: LayoutRevision?
        ) = Snapshot()

        override fun estimate(data: DocumentData, dimensions: PageDimensions): Int = 0
        override fun invalidate() = Unit
        override fun stats(): Stats = Stats()
    }

    data class Snapshot(
        val pages: List<PageModel> = emptyList(),
        val estimatedPageCount: Int = 0,
        val isFinal: Boolean = false,
        /**
         * Rich revision + geometry keys this snapshot was laid out for
         * (P5-T11). Null for callers that have not migrated to rich input yet.
         */
        val revision: LayoutRevision? = null
    )

    data class Stats(val fullRuns: Int = 0, val incrementalRuns: Int = 0)

    fun paginate(
        data: DocumentData,
        dimensions: PageDimensions,
        isDarkMode: Boolean = false,
        revision: LayoutRevision? = null
    ): Snapshot

    fun update(
        previous: Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        isDarkMode: Boolean = false,
        revision: LayoutRevision? = null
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
        isDarkMode: Boolean = false,
        revision: LayoutRevision? = null
    ): Snapshot = update(previous, previousData, currentData, dimensions, isDarkMode, revision)

    /**
     * Incremental edit entry point for a *rich* invalidation scope (P4-T12).
     *
     * [dirtyElementIndices] is the flat projection of every rich block the
     * edit invalidated. It can start earlier than the flat text diff, so the
     * engine must repaginate from the earliest dirty index to avoid reusing a
     * page containing an invalidated block. Engines without rich support fall
     * back to [updateAfterEdit] with the earliest dirty index.
     */
    fun updateAfterRichEdit(
        previous: Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        changedElementIndex: Int,
        dirtyElementIndices: Set<Int>,
        isDarkMode: Boolean = false,
        revision: LayoutRevision? = null
    ): Snapshot = updateAfterEdit(
        previous, previousData, currentData, dimensions,
        dirtyElementIndices.minOrNull()?.let { minOf(it, changedElementIndex) }
            ?: changedElementIndex,
        isDarkMode, revision
    )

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
        isDarkMode: Boolean,
        revision: LayoutRevision?
    ): LayoutEngine.Snapshot {
        fullRuns.incrementAndGet()
        val pages = stabilize(fullPaginator.paginate(data, dimensions, isDarkMode = isDarkMode), data, revision)
        return LayoutEngine.Snapshot(pages, pages.size, isFinal = true, revision = revision)
    }

    override fun update(
        previous: LayoutEngine.Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        isDarkMode: Boolean,
        revision: LayoutRevision?
    ): LayoutEngine.Snapshot = updateWithHint(
        previous, previousData, currentData, dimensions, null, isDarkMode, revision
    )

    override fun updateAfterEdit(
        previous: LayoutEngine.Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        changedElementIndex: Int,
        isDarkMode: Boolean,
        revision: LayoutRevision?
    ): LayoutEngine.Snapshot = updateWithHint(
        previous, previousData, currentData, dimensions, changedElementIndex, isDarkMode, revision
    )

    override fun updateAfterRichEdit(
        previous: LayoutEngine.Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        changedElementIndex: Int,
        dirtyElementIndices: Set<Int>,
        isDarkMode: Boolean,
        revision: LayoutRevision?
    ): LayoutEngine.Snapshot = updateWithHint(
        previous, previousData, currentData, dimensions, changedElementIndex, isDarkMode, revision,
        dirtyElementIndices = dirtyElementIndices
    )

    private fun updateWithHint(
        previous: LayoutEngine.Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        changedElementIndex: Int?,
        isDarkMode: Boolean,
        revision: LayoutRevision?,
        dirtyElementIndices: Set<Int> = emptySet()
    ): LayoutEngine.Snapshot {
        val change = PaginationChangeDetector.detect(
            previous = previousData,
            current = currentData,
            changedElementIndex = changedElementIndex,
            dirtyElementIndices = dirtyElementIndices
        )
        if (change.kind == PaginationChangeKind.NO_CHANGE && previous != null) {
            return if (revision != null && revision != previous.revision) {
                previous.copy(revision = revision)
            } else {
                previous
            }
        }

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
            val stabilized = stabilize(pages, currentData, revision)
            return LayoutEngine.Snapshot(
                stabilized, stabilized.size, isFinal = true, revision = revision
            )
        }

        return paginate(currentData, dimensions, isDarkMode, revision)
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

    private fun stabilize(
        pages: List<PageModel>,
        data: DocumentData,
        revision: LayoutRevision?
    ): List<PageModel> {
        val fingerprint = data.content.hashCode().toLong()
        val sectionIds = data.content
            .filterIsInstance<DocumentElement.Section>()
            .map { StableNodeId(it.id) }
        val seenKeys = HashSet<String>(pages.size)
        return pages.mapIndexed { index, page ->
            val first = page.elements.firstOrNull()
            val blockId = first?.let {
                it.logicalElementId.ifBlank { it.elementId }
            }.orEmpty()
            val baseKey = if (first == null) {
                "page:$index"
            } else {
                // Page-independent identity: the first fragment's authoritative
                // block id plus its character range. Repagination that moves the
                // page keeps the key; a genuinely different page does not.
                "$blockId:${first.charStart}-${first.charEnd}"
            }
            var stableKey = baseKey
            var ordinal = 0
            while (!seenKeys.add(stableKey)) {
                stableKey = "$baseKey@${ordinal++}"
            }
            page.copy(
                stableKey = stableKey,
                documentFingerprint = fingerprint,
                layoutPageId = layoutPageId(page, sectionIds, revision)
            )
        }
    }

    /**
     * Derives the stable rich page identity (P4-T12): the laid-out revision,
     * the owning section, and the model positions of the first/last body
     * fragments. Returns null for snapshots produced without a rich
     * [LayoutRevision] (legacy callers).
     */
    private fun layoutPageId(
        page: PageModel,
        sectionIds: List<StableNodeId>,
        revision: LayoutRevision?
    ): LayoutPageId? {
        val documentRevision = revision?.documentRevision ?: return null
        fun positionOf(element: PositionedElement?, offset: (PositionedElement) -> Int) =
            element?.let {
                DocumentPosition(
                    StableNodeId(it.logicalElementId.ifBlank { it.elementId }),
                    utf16Offset = offset(it).coerceAtLeast(0)
                )
            }
        return LayoutPageId(
            documentRevision = documentRevision,
            sectionId = sectionIds.getOrNull(page.sectionIndex),
            sectionIndex = page.sectionIndex,
            startPosition = positionOf(page.elements.firstOrNull()) { it.charStart },
            endPosition = positionOf(page.elements.lastOrNull()) { it.charEnd },
            variantKey = "body"
        )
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
