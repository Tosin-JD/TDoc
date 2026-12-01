package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageLayoutState
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.pagination.LayoutEngine
import com.tosin.docprocessor.domain.pagination.PageWindowPolicy
import com.tosin.docprocessor.domain.pagination.SectionResolver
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
    internal var layoutJob: Job? = null

    /** Pages from the last layout snapshot; used by print/export and field index. */
    val snapshotPages: List<PageModel> get() = layoutSnapshot.pages
    private var layoutGeneration = 0
    internal var layoutIsDarkMode = false
    private var layoutVisibleRange: IntRange = 0..-1

    private val _layoutPages = MutableStateFlow<List<PageModel>>(emptyList())
    val layoutPages: StateFlow<List<PageModel>> = _layoutPages.asStateFlow()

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
        val generation = ++layoutGeneration

        layoutJob?.cancel()
        layoutJob = scope.launch {
            if (!force && previousData != null && layoutDebounceMs > 0L) delay(layoutDebounceMs)
            if (generation != layoutGeneration) return@launch

            val snapshot = withContext(Dispatchers.Default) {
                val editHint = if (!force && previousData != null) changedElementIndex else null
                if (editHint != null) {
                    engine.updateAfterEdit(
                        previous = layoutSnapshot,
                        previousData = previousData,
                        currentData = data,
                        dimensions = dimensions,
                        changedElementIndex = editHint,
                        isDarkMode = layoutIsDarkMode
                    )
                } else {
                    engine.update(
                        previous = layoutSnapshot,
                        previousData = previousData,
                        currentData = data,
                        dimensions = dimensions,
                        isDarkMode = layoutIsDarkMode
                    )
                }
            }
            if (generation != layoutGeneration) return@launch

            layoutSnapshot = snapshot
            layoutInput = data
            publishLayoutWindow()
            onPrintPageChanged(
                session.uiState.value.pageLayout.currentPage,
                snapshot.estimatedPageCount.coerceAtLeast(1)
            )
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
