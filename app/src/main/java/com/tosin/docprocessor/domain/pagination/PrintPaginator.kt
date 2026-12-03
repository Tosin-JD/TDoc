package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.NoteKind
import com.tosin.docprocessor.domain.document.model.style.SectionBreakType
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * Full-document print paginator.
 *
 * This class is intentionally an orchestrator only: content selection, flow,
 * measurement, splitting, page composition and field refresh live in focused
 * collaborators. The public constructor and [Paginator] contract are unchanged
 * so DI, the incremental paginator and the MVVM layout coordinator need no edits.
 */
class PrintPaginator(
    private val textMeasurer: TextMeasurer,
    private val unitConverter: UnitConverter,
    private val registry: LayoutRegistry,
    private val flowController: FlowController,
    private val imageDimensionsProvider: ImageDimensionsProvider,
    private val imageLayoutConfig: ImageLayoutConfig = ImageLayoutConfig.Default
) : Paginator {

    private val sectionResolver = SectionResolver()
    private val contentFilter = PrintContentFilter()
    private val sectionFlow = SectionFlowPolicy
    private val indentationResolver = IndentationResolver()
    private val spacingResolver = SpacingResolver()

    private val tableColumns = TableColumnWidthCalculator
    private val tableCells = TableCellLayoutBuilder(textMeasurer, unitConverter)
    private val tableLayouts = TableLayoutBuilder(tableColumns, tableCells)

    private val measurer = ElementMeasurer(
        textMeasurer, unitConverter, registry, imageDimensionsProvider,
        tableLayouts, imageLayoutConfig
    )
    private val layoutFactory = ElementLayoutFactory(textMeasurer, unitConverter, measurer, tableLayouts)
    private val splitter = ElementSplitter(
        textMeasurer, unitConverter, flowController, indentationResolver, tableLayouts
    )
    private val positioned = PositionedElementFactory(measurer, layoutFactory, indentationResolver, spacingResolver)

    private val headerFooterBinder = HeaderFooterPageBinder(textMeasurer, PrintHeaderFooterSelection)
    private val finalizer = PageFinalizer(headerFooterBinder, measurer)
    private val navigator = FlowNavigator(finalizer)
    private val flowPlacer = ElementFlowPlacer(flowController, measurer, splitter, positioned, navigator)
    private val fieldRefresher = PrintFieldLayoutRefresher(textMeasurer)
    private val estimator = PageCountEstimator(measurer)

    override fun paginate(
        data: DocumentData,
        dimensions: PageDimensions,
        startIndex: Int,
        isDarkMode: Boolean
    ): List<PageModel> = paginate(data, dimensions, startIndex, isDarkMode, includeComments = false)

    fun paginate(
        data: DocumentData,
        dimensions: PageDimensions,
        startIndex: Int = 0,
        isDarkMode: Boolean = false,
        includeComments: Boolean = false
    ): List<PageModel> {
        val body = contentFilter.bodyOf(data, startIndex, includeComments = includeComments)
        val firstSection = body.filterIsInstance<DocumentElement.Section>().firstOrNull()
        val headers = contentFilter.headersOf(data)
        val footers = contentFilter.footersOf(data)
        val baseDimensions = headerFooterBinder.reserve(
            dimensions, headers, footers, firstSection?.properties?.sectionIndex
        )

        if (body.isEmpty()) {
            val emptyState = PaginationState(
                currentDimensions = baseDimensions,
                headers = headers,
                footers = footers,
                isDarkMode = isDarkMode
            )
            return fieldRefresher.refresh(
                listOf(finalizer.emptyPage(0, baseDimensions, emptyState)), emptyState
            )
        }

        val state = PaginationState(
            currentY = baseDimensions.bodyTop,
            currentDimensions = baseDimensions,
            nextDisplayNumber = firstSection?.properties?.pageNumberStart ?: 1,
            currentSectionIndex = firstSection?.properties?.sectionIndex ?: 0,
            headers = headers,
            footers = footers,
            isDarkMode = isDarkMode
        ).also {
            firstSection?.properties?.let { props ->
                it.sectionVariantFlags[props.sectionIndex] =
                    props.hasDifferentFirstPage to props.hasDifferentEvenOdd
            }
        }

        body.forEachIndexed { localIndex, element ->
            if (element is DocumentElement.Section) {
                val props = element.properties
                val transition = sectionFlow.transition(props)
                val newDimensions = headerFooterBinder.reserve(
                    sectionResolver.resolve(props), headers, footers, transition.sectionIndex
                )

                // Fidelity: flags are published before any finalize on this boundary.
                state.sectionVariantFlags[transition.sectionIndex] = transition.variantFlags

                when (transition.breakType) {
                    SectionBreakType.CONTINUOUS -> {
                        state.currentDimensions = newDimensions
                        state.currentColumn = 0
                        state.currentY = maxOf(state.currentY, newDimensions.bodyTop)
                    }

                    SectionBreakType.NEXT_COLUMN -> {
                        // Decide the move against the current geometry first so
                        // a page turn still finalizes with the old section's
                        // dimensions, then adopt the new section's layout.
                        navigator.advanceColumn(state)
                        state.currentDimensions = newDimensions
                        state.currentY = maxOf(state.currentY, newDimensions.bodyTop)
                    }

                    SectionBreakType.EVEN_PAGE, SectionBreakType.ODD_PAGE -> {
                        if (sectionFlow.shouldFlush(
                                transition.breakType, state.currentPageElements.isNotEmpty()
                            )
                        ) {
                            navigator.flushCurrentPage(state)
                        }
                        repeat(
                            sectionFlow.pagesToSkip(
                                transition.breakType, state.nextDisplayNumber
                            )
                        ) {
                            navigator.appendBlankPage(state)
                        }
                        state.currentDimensions = newDimensions
                        state.currentColumn = 0
                        state.currentY = newDimensions.bodyTop
                    }

                    SectionBreakType.NEXT_PAGE -> {
                        if (state.currentPageElements.isNotEmpty()) navigator.flushCurrentPage(state)
                        state.currentDimensions = newDimensions
                        state.currentColumn = 0
                        state.currentY = newDimensions.bodyTop
                    }
                }

                transition.pageNumberStart?.let { state.nextDisplayNumber = it }
                state.currentSectionIndex = transition.sectionIndex
                // A continuous break does not start a new page: marking the
                // current page as a section start would wrongly trigger
                // first-page headers and NEW_SECTION line-number restarts.
                if (transition.breakType != SectionBreakType.CONTINUOUS) {
                    state.sectionStartPages += state.currentPageIndex
                }
                return@forEachIndexed
            }

            if (element is DocumentElement.Note) {
                when (element.info.kind) {
                    NoteKind.FOOTNOTE -> state.pendingFootnotes += element
                    NoteKind.ENDNOTE -> state.pendingEndnotes += element
                }
                return@forEachIndexed
            }

            // keepNext lookahead skips section markers: a break ends the
            // section, so the flag cannot bind across it.
            val nextFlowElement = body.subList(localIndex + 1, body.size)
                .firstOrNull { it !is DocumentElement.Section }
            flowPlacer.place(
                element, nextFlowElement, startIndex + localIndex, state, isDarkMode
            )
        }

        if (state.pendingEndnotes.isNotEmpty()) {
            val endnotes = state.pendingEndnotes.toList()
            state.pendingEndnotes.clear()
            endnotes.forEachIndexed { idx, note ->
                flowPlacer.place(note, null, body.size + idx, state, isDarkMode)
            }
        }

        if (state.currentPageElements.isNotEmpty() || state.pendingFootnotes.isNotEmpty()) {
            navigator.flushCurrentPage(state)
        }
        return fieldRefresher.refresh(state.pages.toList(), state)
    }

    override fun estimatePageCount(data: DocumentData, dimensions: PageDimensions): Int =
        estimator.estimate(data, dimensions)

    override fun clearCache() {
        registry.clear()
        measurer.clearImageCache()
        textMeasurer.clearCache()
    }
}
