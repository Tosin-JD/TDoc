package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageLayoutState
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.pagination.LayoutEngine
import com.tosin.docprocessor.domain.pagination.PageWindowPolicy
import com.tosin.docprocessor.domain.pagination.SectionResolver
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.layout.DocumentLayoutProjection
import com.tosin.docprocessor.domain.layout.DocumentLayoutSnapshot
import com.tosin.docprocessor.domain.layout.LayoutRevision
import com.tosin.docprocessor.domain.layout.RichLayoutInvalidator
import com.tosin.docprocessor.domain.layout.RichLayoutPlanMapper
import com.tosin.docprocessor.domain.layout.PageAnchorPolicy
import com.tosin.docprocessor.domain.layout.RichLayoutScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * TODO2 Phase 2 removed the pagination debounce: cancellations plus generation
 * checks already discard stale passes. Tests may still set a positive value to
 * exercise debounce coalescing explicitly.
 */
private const val LAYOUT_DEBOUNCE_MS = 0L

/**
 * Coordinates document pagination, page windowing, and layout engine updates.
 */
class LayoutCoordinator(
    private val session: EditorSession,
    engine: LayoutEngine,
    private val sectionResolver: SectionResolver,
    private val scope: CoroutineScope
) {
    private var layoutEngine: LayoutEngine = engine
    internal var layoutSnapshot: LayoutEngine.Snapshot = LayoutEngine.Snapshot()
    private var layoutInput: DocumentData? = null
    private var layoutRichInput: ParsedDocument? = null
    private val richLayoutInvalidator = RichLayoutInvalidator()
    internal var layoutJob: Job? = null

    /** Pages from the last layout snapshot; used by print/export and field index. */
    val snapshotPages: List<PageModel> get() = layoutSnapshot.pages
    private var layoutGeneration = 0
    internal var layoutIsDarkMode = false
    private var layoutVisibleRange: IntRange = 0..-1

    private val _layoutPages = MutableStateFlow<List<PageModel>>(emptyList())
    val layoutPages: StateFlow<List<PageModel>> = _layoutPages.asStateFlow()

    /**
     * Rich, flat-independent fragment view of the last live pagination pass
     * (P4-T12 / P5-T11). Null until the first layout pass completes.
     */
    private val _layoutFragments = MutableStateFlow<DocumentLayoutSnapshot?>(null)
    val layoutFragments: StateFlow<DocumentLayoutSnapshot?> = _layoutFragments.asStateFlow()

    /**
     * Rich invalidation plan and its flat projection from the latest
     * [requestLayout] call (P4-T12). Exposed for tests and diagnostics; the
     * live engine still consumes the flat hint while the paginator migrates
     * to rich input (P5-T11).
     */
    internal var lastInvalidationPlan: com.tosin.docprocessor.domain.layout.LayoutDependencyGraph.InvalidationPlan? =
        null
        private set
    internal var lastFlatPlan: RichLayoutPlanMapper.FlatPlan? = null
        private set

    /**
     * Rich layout scope consumed by the latest [requestLayout] (P4-T12): full
     * relayout vs. pure suffix vs. scattered dirty set, plus the edit class.
     */
    internal var lastLayoutScope: RichLayoutScope = RichLayoutScope.Full
        private set

    /** Content anchor captured before a repagination pass (P4-T12). */
    private var previousAnchor: PageAnchorPolicy.Anchor? = null

    private val _layoutAnchoredPage = MutableStateFlow(0)

    /**
     * Zero-based page index that now holds the content the reader was on before
     * the latest pass. The print layout scrolls to this page when it changes.
     */
    val layoutAnchoredPage: StateFlow<Int> = _layoutAnchoredPage.asStateFlow()

    var layoutDebounceMs: Long = LAYOUT_DEBOUNCE_MS
    var tocRefreshAfterLayout: Boolean = false

    init {
        session.onMutation = { requestLayout(changedElementIndex = session.editIndex.value) }
    }

    /** Installs the layout engine and triggers the first layout pass. */
    fun attachLayoutEngine(engine: LayoutEngine) {
        layoutEngine = engine
        layoutSnapshot = LayoutEngine.Snapshot()
        layoutInput = null
        layoutRichInput = null
        lastInvalidationPlan = null
        lastFlatPlan = null
        lastLayoutScope = RichLayoutScope.Full
        requestLayout(force = true)
    }

    fun onLayoutThemeChanged(isDarkMode: Boolean) {
        if (layoutIsDarkMode == isDarkMode) return
        layoutIsDarkMode = isDarkMode
        session.imageLoader?.clearNow()
        requestLayout(force = true)
    }

    /**
     * Cancellable layout request. When [changedElementIndex] is supplied by the
     * mutation funnel the engine can take the incremental path directly; stale
     * generations are still discarded. Tests can re-enable a positive debounce.
     */
    fun requestLayout(force: Boolean = false, changedElementIndex: Int? = null) {
        val engine = layoutEngine
        if (force) engine.invalidate()
        val data = DocumentData(
            id = session.currentDocument.value?.id.orEmpty(),
            filename = session.currentDocument.value?.filename.orEmpty(),
            content = session.documentElements.toList(),
            format = session.currentDocument.value?.format.orEmpty()
        )
        val dimensions = dimensionsFor(data)
        val previousData = layoutInput
        val previousRichDocument = if (force) null else layoutRichInput
        val richDocument = session.richDocumentForExport()
        val richPlan = previousRichDocument?.let {
            richLayoutInvalidator.invalidationPlan(it, richDocument).second
        }
        val flatPlan = RichLayoutPlanMapper.map(richPlan, data.content)
        lastInvalidationPlan = richPlan
        lastFlatPlan = flatPlan
        // P4-T12: the rich scope (not the flat text diff) is the layout
        // authority. Carrying it whole keeps the edit class and every dirty
        // index, so a table/section edit cannot reuse a stale prefix page.
        val layoutScope = RichLayoutScope.from(flatPlan)
        lastLayoutScope = layoutScope
        // The page the reader is on *before* this pass is the anchor; after the
        // pass we resolve where that content ended up.
        val anchor = previousAnchor ?: layoutSnapshot.pages
            .getOrNull(
                (session.uiState.value.pageLayout.currentPage - 1)
                    .coerceIn(0, (layoutSnapshot.pages.size - 1).coerceAtLeast(0))
            )
            ?.let(PageAnchorPolicy::anchorOf)
            .also { previousAnchor = it }
        val richRevision = session.richDocumentStore.revision
        val fontScaleKey = (session.uiState.value.zoomScale * 1000f).toInt()
        val layoutRevision = LayoutRevision(richRevision, dimensions.hashCode(), fontScaleKey)
        val generation = ++layoutGeneration

        layoutJob?.cancel()
        layoutJob = scope.launch {
            if (!force && previousData != null && layoutDebounceMs > 0L) delay(layoutDebounceMs)
            if (generation != layoutGeneration) return@launch

            val snapshot = withContext(Dispatchers.Default) {
                com.tosin.docprocessor.core.perf.StageTimer.measure(
                    com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent.Stage.LAYOUT
                ) {
                    val editHint = if (!force && previousData != null && !flatPlan.fullRelayout) {
                        val flatHint = flatPlan.changedElementIndex ?: changedElementIndex
                        // A dirty scope that reaches earlier than the flat hint
                        // must move the suffix start back (P4-T12).
                        layoutScope.dirtyElementIndices.minOrNull()
                            ?.let { dirty -> flatHint?.let { minOf(dirty, it) } ?: dirty }
                            ?: flatHint
                    } else null
                    if (flatPlan.fullRelayout) {
                        engine.invalidate()
                        engine.update(
                            previous = layoutSnapshot,
                            previousData = previousData,
                            currentData = data,
                            dimensions = dimensions,
                            isDarkMode = layoutIsDarkMode,
                            revision = layoutRevision
                        )
                    } else if (editHint != null) {
                        engine.updateAfterRichEdit(
                            previous = layoutSnapshot,
                            previousData = previousData,
                            currentData = data,
                            dimensions = dimensions,
                            changedElementIndex = editHint,
                            dirtyElementIndices = layoutScope.dirtyElementIndices,
                            isDarkMode = layoutIsDarkMode,
                            revision = layoutRevision
                        )
                    } else {
                        engine.update(
                            previous = layoutSnapshot,
                            previousData = previousData,
                            currentData = data,
                            dimensions = dimensions,
                            isDarkMode = layoutIsDarkMode,
                            revision = layoutRevision
                        )
                    }
                }
            }
            if (generation != layoutGeneration) return@launch

            layoutSnapshot = snapshot
            layoutInput = data
            layoutRichInput = richDocument
            _layoutFragments.value = DocumentLayoutProjection.snapshot(
                document = richDocument,
                pages = snapshot.pages,
                revision = richRevision,
                widthKey = dimensions.hashCode(),
                fontScaleKey = fontScaleKey
            )
            // P4-T12: page indices are presentation order, not identity. Keep
            // the reader anchored to the same content when a reflow shifts it.
            val anchoredPage = PageAnchorPolicy
                .resolveIndex(snapshot.pages, anchor ?: previousAnchor)
                ?.plus(1)
            publishLayoutWindow()
            onPrintPageChanged(
                anchoredPage ?: session.uiState.value.pageLayout.currentPage,
                snapshot.estimatedPageCount.coerceAtLeast(1)
            )
            _layoutAnchoredPage.value = (anchoredPage ?: 1) - 1
            // Consumed: the next pass re-captures from the page the UI now shows.
            previousAnchor = null
            if (tocRefreshAfterLayout) {
                tocRefreshAfterLayout = false
                session.onIndexesRefresh?.invoke()
            }
        }
    }

    /**
     * Reports the visible page range from the lazy list. Only page models in the
     * window (plus prefetch) are retained.
     */
    fun onVisiblePagesChanged(firstVisible: Int, lastVisible: Int) {
        val range = if (firstVisible < 0 || lastVisible < firstVisible) 0..-1 else firstVisible..lastVisible
        if (range == layoutVisibleRange) return
        layoutVisibleRange = range
        publishLayoutWindow()
    }

    fun onPrintPagesChanged(pages: List<PageModel>) {
        session.printPages = pages
    }

    fun onPrintPageChanged(currentPage: Int, pageCount: Int) {
        val safePageCount = pageCount.coerceAtLeast(1)
        val pageLayout = PageLayoutState(
            pageCount = safePageCount,
            currentPage = currentPage.coerceIn(1, safePageCount)
        )
        if (session.uiState.value.pageLayout != pageLayout) {
            session._uiState.value = session._uiState.value.copy(pageLayout = pageLayout)
        }
    }

    /** One-based page moved to by [delta] (accessibility page navigation). */
    fun scrollByPages(delta: Int) {
        val state = session.uiState.value.pageLayout
        onPrintPageChanged(state.currentPage + delta, state.pageCount)
    }

    /** Jumps to the first or last page (accessibility document navigation). */
    fun scrollToDocumentEdge(last: Boolean) {
        val state = session.uiState.value.pageLayout
        onPrintPageChanged(if (last) state.pageCount else 1, state.pageCount)
    }

    fun publishLayoutWindow() {
        val allPages = layoutSnapshot.pages
        val retained = if (layoutVisibleRange.first > layoutVisibleRange.last) {
            allPages
        } else {
            val window = PageWindowPolicy.windowFor(
                visibleIndices = layoutVisibleRange.toList(),
                prefetch = PageWindowPolicy.DEFAULT_PREFETCH_PAGES,
                totalEstimatedPages = allPages.size
            )
            allPages.filterIndexed { index, _ -> index in window.range }
        }
        _layoutPages.value = retained
        onPrintPagesChanged(retained)
    }

    fun dimensionsFor(data: DocumentData): PageDimensions {
        val section = data.content.filterIsInstance<DocumentElement.Section>().firstOrNull()
        return section?.let { sectionResolver.resolve(it.properties) } ?: PageDimensions.Default
    }

    fun currentPageModel(): PageModel? {
        val pageIndex = session.uiState.value.pageLayout.currentPage - 1
        return session.printPages.firstOrNull { it.index == pageIndex }
            ?: layoutSnapshot.pages.getOrNull(pageIndex)
    }

    suspend fun pagesForDimensions(
        data: DocumentData,
        dimensions: PageDimensions
    ): List<PageModel> = withContext(Dispatchers.Default) {
        layoutEngine.paginate(data, dimensions, layoutIsDarkMode).pages
    }
}
