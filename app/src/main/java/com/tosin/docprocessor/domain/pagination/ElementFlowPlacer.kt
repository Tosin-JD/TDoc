package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentBreakType
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions

/** Places one authored element, splitting it until the whole stream is placed. */
internal class ElementFlowPlacer(
    private val flowController: FlowController,
    private val measurer: ElementMeasurer,
    private val splitter: ElementSplitter,
    private val positioned: PositionedElementFactory,
    private val navigator: FlowNavigator
) {

    fun place(
        element: DocumentElement,
        nextElement: DocumentElement?,
        elementIndex: Int,
        state: PaginationState,
        isDarkMode: Boolean
    ) {
        if (flowController.isPageBreak(element)) {
            val isColumnBreak = element is DocumentElement.PageBreak &&
                    element.kind == DocumentBreakType.COLUMN
            when {
                isColumnBreak -> navigator.advanceColumn(state)
                state.currentPageElements.isNotEmpty() -> navigator.advanceToNextPage(state)
                else -> {
                    state.currentPageIndex++
                    state.nextDisplayNumber++
                    state.currentColumn = 0
                    state.currentY = state.currentDimensions.bodyTop
                }
            }
            return
        }

        if (element is DocumentElement.Paragraph && flowController.shouldPageBreakBefore(element)) {
            if (state.currentPageElements.isNotEmpty()) navigator.advanceFlow(state)
        }

        enforceKeepWithNext(element, nextElement, state)

        val dimensions = state.flowDimensions
        val originalLogicalId = element.id
        var fragmentIndex = 0
        var accumulatedCharOffset = 0
        var pending: DocumentElement? = element

        while (pending != null) {
            val currentElement = pending
            val elementHeight = measurer.heightOf(currentElement, dimensions)
            val availableSpace = dimensions.bodyHeight - (state.currentY - dimensions.bodyTop)
            val isSplitFragment = fragmentIndex > 0

            if (elementHeight <= availableSpace) {
                add(
                    currentElement, state, dimensions, isDarkMode, originalLogicalId,
                    fragmentIndex, isSplitFragment, accumulatedCharOffset,
                    accumulatedCharOffset + charCount(currentElement)
                )
                state.currentY += elementHeight
                pending = null
            } else if (flowController.shouldNotSplit(currentElement) ||
                (elementHeight <= dimensions.bodyHeight &&
                        flowController.shouldMoveToOwnPage(elementHeight, dimensions.bodyHeight))
            ) {
                if (state.currentPageElements.isNotEmpty()) navigator.advanceFlow(state)
                add(
                    currentElement, state, dimensions, isDarkMode, originalLogicalId,
                    fragmentIndex, isSplitFragment, accumulatedCharOffset,
                    accumulatedCharOffset + charCount(currentElement)
                )
                state.currentY += elementHeight
                pending = null
            } else {
                val (fragment1, fragment2) = splitter.split(
                    element = currentElement,
                    availableHeightPt = availableSpace,
                    widthPt = dimensions.printableWidth,
                    pageBodyHeightPt = dimensions.bodyHeight,
                    letterSpacingPt = dimensions.docGridCharSpacePt
                )

                val firstHeight = fragment1?.let { measurer.heightOf(it, dimensions) } ?: 0f
                val madeProgress = fragment1 != null && firstHeight > 0f

                if (fragment1 != null) {
                    val firstCharCount = charCount(fragment1)
                    add(
                        fragment1, state, dimensions, isDarkMode, originalLogicalId,
                        fragmentIndex, isFragment = true, accumulatedCharOffset,
                        accumulatedCharOffset + firstCharCount
                    )
                    state.currentY += firstHeight
                    fragmentIndex++
                    accumulatedCharOffset += firstCharCount
                }

                pending = fragment2
                if (pending != null) {
                    if (state.currentPageElements.isNotEmpty()) {
                        navigator.advanceFlow(state)
                    } else if (!madeProgress) {
                        add(
                            pending, state, dimensions, isDarkMode, originalLogicalId,
                            fragmentIndex, isFragment = true, accumulatedCharOffset,
                            accumulatedCharOffset + charCount(pending)
                        )
                        state.currentY += measurer.heightOf(pending, dimensions)
                        pending = null
                    }
                }
            }
        }
    }

    private fun add(
        element: DocumentElement,
        state: PaginationState,
        dimensions: PageDimensions,
        isDarkMode: Boolean,
        logicalElementId: String,
        fragmentIndex: Int,
        isFragment: Boolean,
        charStart: Int,
        charEnd: Int
    ) {
        state.currentPageElements.add(
            positioned.create(
                element = element,
                yPositionPt = state.currentY,
                pageIndex = state.currentPageIndex,
                dimensions = dimensions,
                isDarkMode = isDarkMode,
                logicalElementId = logicalElementId,
                fragmentIndex = fragmentIndex,
                isFragment = isFragment,
                charStart = charStart,
                charEnd = charEnd
            )
        )
    }

    /**
     * WF-E6/P-01: a keep-with-next element must not be stranded at a column or
     * page bottom — when the next element cannot even begin in the space that
     * would remain, the pair moves to a fresh column/page. If the page is
     * already fresh (or the pair can never fit together) the element is placed
     * anyway, which also guarantees termination for over-long kept chains.
     */
    private fun enforceKeepWithNext(
        element: DocumentElement,
        nextElement: DocumentElement?,
        state: PaginationState
    ) {
        if (nextElement == null || nextElement is DocumentElement.Section) return
        if (!flowController.shouldKeepWithNext(element)) return
        if (state.currentPageElements.isEmpty()) return

        val dimensions = state.flowDimensions
        val available = dimensions.bodyHeight - (state.currentY - dimensions.bodyTop)
        val ownHeight = measurer.heightOf(element, dimensions)
        if (ownHeight > available) return // element splits or moves anyway

        val remaining = available - ownHeight
        val nextHeight = measurer.heightOf(nextElement, dimensions)
        val nextCanBegin = nextHeight <= remaining ||
                (!flowController.shouldNotSplit(nextElement) &&
                        remaining >= MIN_KEPT_NEXT_SPACE_PT)
        if (!nextCanBegin) navigator.advanceFlow(state)
    }

    private fun charCount(element: DocumentElement): Int =
        (element as? DocumentElement.Paragraph)?.spans?.sumOf { it.text.length } ?: 0

    private companion object {
        /** Approximate one body line; enough for a splittable next element to start. */
        const val MIN_KEPT_NEXT_SPACE_PT = 14f
    }
}
