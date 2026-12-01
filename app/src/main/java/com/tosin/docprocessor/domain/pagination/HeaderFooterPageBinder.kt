package com.tosin.docprocessor.domain.pagination

import android.graphics.RectF
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutRect
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement

/** Reserves band space and attaches the winning header/footer story per page. */
internal class HeaderFooterPageBinder(
    private val textMeasurer: TextMeasurer,
    private val selection: PrintHeaderFooterSelection
) {

    /**
     * Reserves band space for the stories that can appear in [sectionIndex].
     * Per-section (WF-H5): only stories scoped to the section — or inherited
     * from the nearest preceding section — count toward the reservation, so a
     * tall header in one section no longer shrinks every other section's body.
     */
    fun reserve(
        dimensions: PageDimensions,
        headers: List<DocumentElement.HeaderFooter>,
        footers: List<DocumentElement.HeaderFooter>,
        sectionIndex: Int? = null
    ): PageDimensions {
        if (headers.isEmpty() && footers.isEmpty()) return dimensions

        val headerCandidates = applicable(headers, sectionIndex)
        val footerCandidates = applicable(footers, sectionIndex)

        // WF-H6: prefer authored per-paragraph heights when the story carries
        // styled paragraphs; fall back to the flattened plain-text estimate.
        fun storyHeight(story: DocumentElement.HeaderFooter): Float {
            val paragraphs = story.content.paragraphs
            if (paragraphs.isEmpty()) {
                return textMeasurer.measurePlainText(
                    story.content.text, fontSize = 10f, widthPt = dimensions.printableWidth
                )
            }
            return paragraphs.sumOf { paragraph ->
                textMeasurer.measureParagraph(
                    spans = paragraph.spans,
                    style = paragraph.style,
                    widthPt = dimensions.printableWidth
                ).toDouble()
            }.toFloat()
        }

        val headerHeightPt = headerCandidates.maxOfOrNull(::storyHeight) ?: 0f
        val footerHeightPt = footerCandidates.maxOfOrNull(::storyHeight) ?: 0f

        return dimensions.copy(headerHeight = headerHeightPt, footerHeight = footerHeightPt)
    }

    /** Stories that can render for [sectionIndex]; null section = all stories. */
    private fun applicable(
        stories: List<DocumentElement.HeaderFooter>,
        sectionIndex: Int?
    ): List<DocumentElement.HeaderFooter> {
        if (sectionIndex == null) return stories
        val scoped = stories.filter {
            !it.content.linkedToPrevious && sectionIndex in it.content.sectionIndices
        }
        if (scoped.isNotEmpty()) return scoped
        val inherited = stories.filter {
            it.content.sectionIndices.isNotEmpty() &&
                    it.content.sectionIndices.max() < sectionIndex
        }
        if (inherited.isNotEmpty()) {
            val nearest = inherited.maxOf { it.content.sectionIndices.max() }
            return inherited.filter { it.content.sectionIndices.max() == nearest }
        }
        return stories.filter { it.content.sectionIndices.isEmpty() }
    }

    fun attach(page: PageModel, state: PaginationState): PageModel {
        val headers = state.headers
        val footers = state.footers
        if (headers.isEmpty() && footers.isEmpty()) return page

        val isFirstPageOfSection = page.index in state.sectionStartPages
        val flags = state.sectionVariantFlags[page.sectionIndex] ?: (false to false)
        val allowFirst = flags.first || !isFirstPageOfSection

        return page.copy(
            headerElements = select(
                headers, page, isFirstPageOfSection, allowFirst, flags.second
            )?.let {
                positioned(it, page.dimensions.headerRect, page.index, state.isDarkMode)
            } ?: emptyList(),
            footerElements = select(
                footers, page, isFirstPageOfSection, allowFirst, flags.second
            )?.let {
                positioned(it, page.dimensions.footerRect, page.index, state.isDarkMode)
            } ?: emptyList()
        )
    }

    private fun select(
        candidates: List<DocumentElement.HeaderFooter>,
        page: PageModel,
        isFirstPageOfSection: Boolean,
        allowFirst: Boolean,
        allowEvenOdd: Boolean
    ): DocumentElement.HeaderFooter? {
        val paired = candidates.map { it.content to it }
        val winning = selection.select(
            PrintHeaderFooterSelection.Request(
                sectionIndex = page.sectionIndex,
                displayPageNumber = page.displayPageNumber,
                isFirstPageOfSection = isFirstPageOfSection,
                allowFirst = allowFirst,
                allowEvenOdd = allowEvenOdd,
                candidates = paired.map { it.first }
            )
        ) ?: return null
        return paired.firstOrNull { it.first == winning }?.second
    }

    /**
     * WF-H6: stories with authored paragraphs emit one positioned element per
     * paragraph (real styles preserved); the first keeps the HeaderFooter
     * element over the full band so the separator still draws once at the
     * band edge. Legacy flat stories keep the single-element path.
     */
    private fun positioned(
        element: DocumentElement.HeaderFooter,
        rect: LayoutRect,
        pageIndex: Int,
        isDarkMode: Boolean
    ): List<PositionedElement> {
        val paragraphs = element.content.paragraphs
        if (paragraphs.isEmpty()) {
            return listOf(positionedFlat(element, rect, pageIndex, isDarkMode))
        }

        val output = mutableListOf<PositionedElement>()
        var yOffset = 0f
        paragraphs.forEachIndexed { index, paragraph ->
            val heightPt = textMeasurer.measureParagraph(
                spans = paragraph.spans,
                style = paragraph.style,
                widthPt = rect.width()
            ).coerceAtLeast(0f)
            val bounds = RectF(
                rect.left,
                rect.top + yOffset,
                rect.right,
                (rect.top + yOffset + heightPt).coerceAtMost(rect.bottom)
            )
            val layout = textMeasurer.buildParagraphLayout(
                spans = paragraph.spans,
                style = paragraph.style,
                widthPt = rect.width(),
                isDarkMode = isDarkMode
            )?.let { LayoutResult.TextLayout(it) } ?: LayoutResult.Empty
            if (index == 0) {
                // Full-band bounds keep the separator at the band edge.
                output += PositionedElement(
                    elementId = element.id,
                    element = element,
                    pageIndex = pageIndex,
                    bounds = RectF(rect.left, rect.top, rect.right, rect.bottom),
                    layoutResult = layout
                )
            } else {
                output += PositionedElement(
                    elementId = "${element.id}-hf$index",
                    element = DocumentElement.Paragraph(
                        id = "${element.id}-hf$index",
                        spans = paragraph.spans,
                        style = paragraph.style
                    ),
                    pageIndex = pageIndex,
                    bounds = bounds,
                    layoutResult = layout
                )
            }
            yOffset += heightPt
        }
        return output
    }

    private fun positionedFlat(
        element: DocumentElement.HeaderFooter,
        rect: LayoutRect,
        pageIndex: Int,
        isDarkMode: Boolean
    ): PositionedElement {
        val bounds = RectF(rect.left, rect.top, rect.right, rect.bottom)
        val layoutResult = element.content.spans
            .takeIf { it.isNotEmpty() }
            ?.let {
                textMeasurer.buildParagraphLayout(
                    spans = it,
                    style = ParagraphStyle(),
                    widthPt = rect.width(),
                    isDarkMode = isDarkMode
                )?.let { layout -> LayoutResult.TextLayout(layout) }
            }
            ?: buildTextLayoutResult(element.content.text, rect.width(), isDarkMode)

        return PositionedElement(
            elementId = element.id,
            element = element,
            pageIndex = pageIndex,
            bounds = bounds,
            layoutResult = layoutResult
        )
    }

    private fun buildTextLayoutResult(
        text: String,
        widthPt: Float,
        isDarkMode: Boolean
    ): LayoutResult {
        val layout = textMeasurer.buildPlainTextLayout(
            text = text,
            fontSize = 10f,
            widthPt = widthPt,
            isDarkMode = isDarkMode
        )
        return layout?.let { LayoutResult.TextLayout(it) } ?: LayoutResult.Empty
    }
}
