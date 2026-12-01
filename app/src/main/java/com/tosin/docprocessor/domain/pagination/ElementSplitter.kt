package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.rendering.table.splitForContinuation

/** Splits flowable elements at page/column boundaries. */
internal class ElementSplitter(
    private val textMeasurer: TextMeasurer,
    private val flowController: FlowController,
    private val indentationResolver: IndentationResolver,
    private val tableLayouts: TableLayoutBuilder
) {

    fun split(
        element: DocumentElement,
        availableHeightPt: Float,
        widthPt: Float,
        letterSpacingPt: Float = 0f
    ): Pair<DocumentElement?, DocumentElement?> = when (element) {
        is DocumentElement.Paragraph ->
            splitParagraph(element, availableHeightPt, widthPt, letterSpacingPt)

        is DocumentElement.Table -> splitTable(element, availableHeightPt, widthPt)
        else -> Pair(element, null)
    }

    private fun splitParagraph(
        element: DocumentElement.Paragraph,
        availableHeightPt: Float,
        widthPt: Float,
        letterSpacingPt: Float
    ): Pair<DocumentElement?, DocumentElement?> {
        if (element.spans.isEmpty()) return Pair(element, null)

        val indent = indentationResolver.resolve(element.style.indentation, element.listInfo)
        val lastFittingLine = textMeasurer.getLastFittingLine(
            element.renderSpans(),
            element.style,
            widthPt,
            availableHeightPt,
            indent,
            letterSpacingPt = letterSpacingPt
        )
        if (lastFittingLine < 0) return Pair(null, element)

        val fullLayout = textMeasurer.buildParagraphLayout(
            spans = element.renderSpans(),
            style = element.style,
            widthPt = widthPt,
            indentation = indent,
            letterSpacingPt = letterSpacingPt
        ) ?: return Pair(element, null)

        val adjustedLine = flowController.adjustSplitPointForRules(
            totalLines = fullLayout.lineCount,
            lastFittingLine = lastFittingLine,
            widowControl = element.style.widowControl
        )
        if (adjustedLine < 0) return Pair(null, element)

        val charAtLineEnd = textMeasurer.getLineEnd(fullLayout, adjustedLine)
        val (spans1, spans2) = TextSpanSplitPolicy.split(element.renderSpans(), charAtLineEnd)
        // renderSpans already materialized the marker into spans1; clearing
        // listLabel prevents the next renderSpans call from adding it twice.
        val fragment1 = element.copy(spans = spans1, listLabel = null).takeIf { it.spans.isNotEmpty() }
        val fragment2 = element.copy(spans = spans2, listLabel = null).takeIf { it.spans.isNotEmpty() }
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

        // `w:tblHeader` marks a contiguous run of leading rows; all of them
        // repeat on the continuation fragment (WF-T5).
        val headerRows = element.headerRowCount
        val rowsThatFit = tableLayouts.rowFitCount(layout, availableHeightPt)
        if (rowsThatFit <= headerRows) return Pair(null, element)
        if (rowsThatFit >= rowCount) return Pair(element, null)

        fun <T> splitRows(values: List<T>): Pair<List<T>, List<T>> {
            if (values.isEmpty()) return emptyList<T>() to emptyList()
            val first = values.take(rowsThatFit)
            val remaining = buildList {
                addAll(values.take(headerRows))
                addAll(values.drop(rowsThatFit))
            }
            return first to remaining
        }

        val (firstRows, remainingRows) = splitRows(element.rows)
        val (firstRichRows, remainingRichRows) = splitRows(element.richRows)
        val (firstRowHeights, remainingRowHeights) = splitRows(element.rowHeightsPt)
        val (firstHeightRules, remainingHeightRules) = splitRows(element.rowHeightRules)
        val (firstCantSplit, remainingCantSplit) = splitRows(element.rowCantSplit)
        val (firstPresentation, remainingPresentation) = element.presentation
            ?.splitForContinuation(rowsThatFit, headerRows)
            ?: (null to null)

        return Pair(
            element.copy(
                rows = firstRows,
                richRows = firstRichRows,
                rowHeightsPt = firstRowHeights,
                rowHeightRules = firstHeightRules,
                rowCantSplit = firstCantSplit,
                presentation = firstPresentation
            ),
            element.copy(
                rows = remainingRows,
                richRows = remainingRichRows,
                rowHeightsPt = remainingRowHeights,
                rowHeightRules = remainingHeightRules,
                rowCantSplit = remainingCantSplit,
                repeatHeaderRows = headerRows,
                presentation = remainingPresentation
            )
        )
    }
}
