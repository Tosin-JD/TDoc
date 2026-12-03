package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Splits flowable elements at page/column boundaries.
 *
 * P4-T05/P4-T06: the two break decisions (paragraph line fit, table row fit)
 * are delegated to the rich policies through [RichFlowBridge], so the live
 * paginator and the golden rich-layout tests share one implementation.
 * [FlowController] still owns page-break/keep rules that do not depend on
 * measured geometry.
 */
internal class ElementSplitter(
    private val textMeasurer: TextMeasurer,
    private val unitConverter: UnitConverter,
    private val flowController: FlowController,
    private val indentationResolver: IndentationResolver,
    private val tableLayouts: TableLayoutBuilder
) {

    fun split(
        element: DocumentElement,
        availableHeightPt: Float,
        widthPt: Float,
        pageBodyHeightPt: Float = availableHeightPt,
        letterSpacingPt: Float = 0f
    ): Pair<DocumentElement?, DocumentElement?> = when (element) {
        is DocumentElement.Paragraph ->
            splitParagraph(element, availableHeightPt, widthPt, pageBodyHeightPt, letterSpacingPt)

        is DocumentElement.Table -> splitTable(element, availableHeightPt, widthPt)
        else -> Pair(element, null)
    }

    private fun splitParagraph(
        element: DocumentElement.Paragraph,
        availableHeightPt: Float,
        widthPt: Float,
        pageBodyHeightPt: Float,
        letterSpacingPt: Float
    ): Pair<DocumentElement?, DocumentElement?> {
        if (element.spans.isEmpty()) return Pair(element, null)

        val indent = indentationResolver.resolve(element.style.indentation, element.listInfo)
        val fullLayout = textMeasurer.buildParagraphLayout(
            spans = element.renderSpans(),
            style = element.style,
            widthPt = widthPt,
            indentation = indent,
            letterSpacingPt = letterSpacingPt
        ) ?: return Pair(element, null)

        // P4-T05: keepLines + widow/orphan control now live in RichFlowPolicy.
        val lastFittingLine = RichFlowBridge.lastFittingLine(
            paragraph = element,
            layout = fullLayout,
            availableHeightPt = availableHeightPt,
            pageBodyHeightPt = pageBodyHeightPt,
            unitConverter = unitConverter
        )
        if (lastFittingLine < 0) return Pair(null, element)

        // A drop cap owns the first N lines as one visual unit: never split
        // inside the cap region — move the whole paragraph to the next page.
        val dropCapLines = element.style.dropCap?.lines ?: 0
        if (dropCapLines > 0 && lastFittingLine + 1 < dropCapLines) {
            return Pair(null, element)
        }

        val charAtLineEnd = textMeasurer.getLineEnd(fullLayout, lastFittingLine)
        val (spans1, spans2) = TextSpanSplitPolicy.split(element.renderSpans(), charAtLineEnd)
        // renderSpans already materialized the marker into spans1; clearing
        // listLabel prevents the next renderSpans call from adding it twice.
        val fragment1 = element.copy(spans = spans1, listLabel = null).takeIf { it.spans.isNotEmpty() }
        // The continuation must not re-emit the cap on the next page.
        val continuationStyle = element.style.copy(dropCap = null)
        val fragment2 = element.copy(spans = spans2, listLabel = null, style = continuationStyle)
            .takeIf { it.spans.isNotEmpty() }
        return Pair(fragment1, fragment2)
    }

    private fun splitTable(
        element: DocumentElement.Table,
        availableHeightPt: Float,
        widthPt: Float
    ): Pair<DocumentElement?, DocumentElement?> {
        val rowCount = maxOf(element.rows.size, element.richRows.size)
        if (rowCount == 0) return Pair(element, null)

        val layout = tableLayouts.build(element, widthPt)
        if (layout.rowLayouts.isEmpty()) return Pair(element, null)

        // P4-T06: repeated `w:tblHeader` rows, `cantSplit` atomicity and
        // oversized-row slicing are decided by RichTablePaginationPolicy.
        val rich = RichFlowBridge.splitTable(element, layout, availableHeightPt)
        if (rich != null) return rich

        // Fits whole (or is empty after filtering) → no continuation.
        val rowsThatFit = tableLayouts.rowFitCount(layout, availableHeightPt)
        return if (rowsThatFit >= rowCount) Pair(element, null) else Pair(null, element)
    }
}
