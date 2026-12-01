package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.domain.document.FieldContextBuilder
import com.tosin.docprocessor.domain.document.FieldEvaluator
import com.tosin.docprocessor.domain.document.HeaderFooterFieldsPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement

/**
 * WF-K3/K8/WF-L2 second pass: evaluates fields against each finished page and
 * rebuilds the affected text layouts. Cached field text is kept when unresolved.
 */
internal class PrintFieldLayoutRefresher(
    private val textMeasurer: TextMeasurer
) {

    fun refresh(pages: List<PageModel>, state: PaginationState): List<PageModel> {
        if (pages.isEmpty()) return pages
        val sectionPageCounts = pages.groupingBy { it.sectionIndex }.eachCount()
        return pages.map { page ->
            val context = FieldContextBuilder.printContext(
                page = page,
                pageCount = pages.size,
                sectionNumber = page.sectionIndex + 1,
                sectionPageCount = sectionPageCounts[page.sectionIndex]
            )
            page.copy(
                elements = page.elements.map { refreshBody(it, context, state.isDarkMode) },
                headerElements = page.headerElements.map { refreshBand(it, context, state.isDarkMode) },
                footerElements = page.footerElements.map { refreshBand(it, context, state.isDarkMode) }
            )
        }
    }

    private fun refreshBody(
        positioned: PositionedElement,
        context: FieldEvaluator.FieldContext,
        isDarkMode: Boolean
    ): PositionedElement {
        val element = positioned.element
        val spans = when (element) {
            is DocumentElement.Paragraph -> element.spans
            is DocumentElement.TextBox -> element.spans
            else -> return positioned
        }
        val rewritten = PrintFieldSubstitution.bodySpans(spans) { field ->
            FieldEvaluator.evaluate(field, context)
        } ?: return positioned
        val (newSpans, changed) = rewritten
        if (!changed) return positioned

        val newElement = when (element) {
            is DocumentElement.Paragraph -> element.copy(spans = newSpans)
            is DocumentElement.TextBox -> element.copy(spans = newSpans)
            else -> element
        }
        val style = (element as? DocumentElement.Paragraph)?.style
            ?: (element as? DocumentElement.TextBox)?.style
            ?: ParagraphStyle()
        val layout = textMeasurer.buildParagraphLayout(
            spans = newSpans,
            style = style,
            widthPt = positioned.bounds.width(),
            isDarkMode = isDarkMode
        )?.let { LayoutResult.TextLayout(it) } ?: positioned.layoutResult

        return positioned.copy(element = newElement, layoutResult = layout)
    }

    private fun refreshBand(
        positioned: PositionedElement,
        context: FieldEvaluator.FieldContext,
        isDarkMode: Boolean
    ): PositionedElement {
        val headerFooter = positioned.element as? DocumentElement.HeaderFooter
            ?: return positioned
        val newContent = PrintFieldSubstitution.storyContent(headerFooter.content) { blocks ->
            HeaderFooterFieldsPolicy.evaluateBlocks(blocks, context)
        } ?: return positioned
        // WF-H6: styled-paragraph stories keep per-paragraph styles; this
        // positioned element renders the first story paragraph.
        val firstParagraph = newContent.paragraphs.firstOrNull()
        if (firstParagraph != null) {
            val rewritten = PrintFieldSubstitution.bodySpans(firstParagraph.spans) { field ->
                FieldEvaluator.evaluate(field, context)
            }
            val (newSpans, _) = rewritten ?: (firstParagraph.spans to false)
            val layout = textMeasurer.buildParagraphLayout(
                spans = newSpans,
                style = firstParagraph.style,
                widthPt = positioned.bounds.width(),
                isDarkMode = isDarkMode
            )?.let { LayoutResult.TextLayout(it) } ?: positioned.layoutResult
            return positioned.copy(
                element = headerFooter.copy(
                    content = newContent.copy(
                        paragraphs = listOf(firstParagraph.copy(spans = newSpans)) +
                                newContent.paragraphs.drop(1)
                    )
                ),
                layoutResult = layout
            )
        }
        val layout = textMeasurer.buildParagraphLayout(
            spans = newContent.spans,
            style = ParagraphStyle(),
            widthPt = positioned.bounds.width(),
            isDarkMode = isDarkMode
        )?.let { LayoutResult.TextLayout(it) } ?: positioned.layoutResult

        return positioned.copy(
            element = headerFooter.copy(content = newContent),
            layoutResult = layout
        )
    }
}
