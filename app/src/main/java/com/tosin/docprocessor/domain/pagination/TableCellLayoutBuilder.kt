package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.CellDrawing
import com.tosin.docprocessor.domain.model.layout.TableCellLayout
import com.tosin.docprocessor.domain.document.model.style.FrameStyle

/** Builds the dense cell grid for one table row. */
internal class TableCellLayoutBuilder(
    private val textMeasurer: TextMeasurer,
    private val unitConverter: UnitConverter
) {

    fun buildRow(
        element: DocumentElement.Table,
        rowIndex: Int,
        columnCount: Int,
        columnWidthsPt: List<Float>,
        isDarkMode: Boolean
    ): List<TableCellLayout> {
        val richRow = element.richRows.getOrNull(rowIndex)
        val plainRow = element.rows.getOrNull(rowIndex)
        val output = MutableList<TableCellLayout?>(columnCount) { null }

        if (richRow != null) {
            var column = 0
            richRow.forEach { richCell ->
                if (column >= columnCount) return@forEach
                val colSpan = richCell.colSpan.coerceAtLeast(1).coerceAtMost(columnCount - column)
                val spanEnd = column + colSpan
                val cellWidthPt = (column until spanEnd).sumOf { columnWidthsPt[it].toDouble() }.toFloat()
                val margins = richCell.margins
                val leftPadding = horizontalPadding(margins?.left?.widthPoints?.toFloat())
                val rightPadding = horizontalPadding(margins?.right?.widthPoints?.toFloat())
                val contentWidthPt = (cellWidthPt - leftPadding - rightPadding).coerceAtLeast(20f)
                val text = richCell.spans.joinToString("") { it.text }
                // WF-T7: drawings extracted from the cell's inlines are kept
                // and measured so cell content is not silently dropped.
                val drawings = if (richCell.isCovered) {
                    emptyList()
                } else {
                    richCell.drawings.mapNotNull {
                        cellDrawing(it, cellWidthPt - leftPadding - rightPadding)
                    }
                }
                val drawingsHeightPt = drawings.sumOf { it.heightPt.toDouble() }.toFloat() +
                        if (drawings.isEmpty()) 0f else 4f

                val layout = if (richCell.isCovered) {
                    null
                } else if (richCell.spans.isEmpty()) {
                    null
                } else {
                    textMeasurer.buildParagraphLayout(
                        spans = richCell.spans,
                        style = ParagraphStyle(alignment = richCell.horizontalAlignment.toParagraphAlignment()),
                        widthPt = contentWidthPt,
                        isDarkMode = isDarkMode,
                        backgroundArgb = cellTextBackgroundArgb(
                            element, rowIndex, column, isDarkMode
                        )
                    )
                }

                val cell = TableCellLayout(
                    text = text,
                    widthPt = cellWidthPt,
                    contentHeightPt = (layout?.let { unitConverter.pxToPt(it.height.toFloat()) } ?: 0f) +
                            drawingsHeightPt,
                    layout = layout,
                    isCovered = richCell.isCovered,
                    colSpan = colSpan,
                    rowSpan = richCell.rowSpan.coerceAtLeast(1),
                    backgroundColor = richCell.backgroundColor,
                    borders = richCell.borders,
                    margins = margins,
                    verticalAlignment = richCell.verticalAlignment,
                    drawings = drawings
                )
                output[column] = cell

                for (offset in 1 until colSpan) {
                    output[column + offset] = cell.copy(
                        text = "",
                        widthPt = columnWidthsPt[column + offset],
                        contentHeightPt = 0f,
                        layout = null,
                        isCovered = true,
                        colSpan = 1,
                        rowSpan = 1
                    )
                }
                column += colSpan
            }
        }

        for (column in 0 until columnCount) {
            if (output[column] != null) continue
            val text = plainRow?.getOrNull(column).orEmpty()
            val cellWidthPt = columnWidthsPt[column]
            val contentWidthPt =
                (cellWidthPt - (PrintPaginationConstants.TABLE_CELL_PADDING_PT * 2f)).coerceAtLeast(20f)
            val layout = if (text.isBlank()) {
                null
            } else {
                textMeasurer.buildPlainTextLayout(
                    text = text,
                    fontSize = 9f,
                    isBold = false,
                    widthPt = contentWidthPt,
                    isDarkMode = isDarkMode
                )
            }
            output[column] = TableCellLayout(
                text = text,
                widthPt = cellWidthPt,
                contentHeightPt = layout?.let { unitConverter.pxToPt(it.height.toFloat()) } ?: 0f,
                layout = layout,
                isCovered = false,
                colSpan = 1,
                rowSpan = 1
            )
        }

        applyResolvedPresentation(element, rowIndex, output)
        return output.map { it ?: TableCellLayout("", columnWidthsPt[0], 0f, null) }
    }

    /**
     * Preferred (content-driven) column widths in points for autofit tables
     * (WF-T3): the widest unwrapped line of each column's cells plus cell
     * padding, with `w:tcW` percentage widths resolved against
     * [availableWidthPt]. Columns start at 0 and are raised by [consider].
     */
    fun preferredColumnWidthsPt(
        element: DocumentElement.Table,
        columnCount: Int,
        availableWidthPt: Float
    ): List<Float> {
        val widths = FloatArray(columnCount.coerceAtLeast(0))

        fun consider(column: Int, span: Int, widthPt: Float) {
            val span = span.coerceAtLeast(1)
            val perColumn = widthPt / span
            for (offset in 0 until span) {
                val index = column + offset
                if (index in widths.indices) widths[index] = maxOf(widths[index], perColumn)
            }
        }

        element.richRows.forEach { row ->
            var column = 0
            row.forEach { cell ->
                val span = cell.colSpan.coerceAtLeast(1)
                if (!cell.isCovered && cell.spans.isNotEmpty()) {
                    val longest = cell.spans.joinToString("") { it.text }
                        .lineSequence().maxByOrNull { it.length } ?: ""
                    if (longest.isNotBlank()) {
                        val fontSize = cell.spans.mapNotNull { it.fontSize }.maxOrNull() ?: 10f
                        val measured = unitConverter.pxToPt(
                            textMeasurer.measureWidth(longest, fontSizePt = fontSize)
                        )
                        val padding = horizontalPadding(cell.margins?.left?.widthPoints?.toFloat()) +
                                horizontalPadding(cell.margins?.right?.widthPoints?.toFloat())
                        consider(column, span, measured + padding)
                    }
                }
                cell.widthPercent?.let { percent ->
                    consider(column, span, percent / 100f * availableWidthPt)
                }
                column += span
            }
        }

        element.rows.forEach { row ->
            row.forEachIndexed { column, text ->
                val longest = text.lineSequence().maxByOrNull { it.length } ?: ""
                if (longest.isNotBlank()) {
                    val measured = unitConverter.pxToPt(
                        textMeasurer.measureWidth(longest, fontSizePt = 9f)
                    )
                    consider(
                        column, 1,
                        measured + PrintPaginationConstants.TABLE_CELL_PADDING_PT * 2f
                    )
                }
            }
        }

        return widths.map { it }
    }

    fun verticalPadding(cell: TableCellLayout): Float =
        horizontalPadding(cell.margins?.top?.widthPoints?.toFloat()) +
                horizontalPadding(cell.margins?.bottom?.widthPoints?.toFloat())

    private fun horizontalPadding(value: Float?): Float =
        value?.takeIf { it >= 0f } ?: PrintPaginationConstants.TABLE_CELL_PADDING_PT

    /** Effective page-cell colour used to contrast-check baked run colours. */
    private fun cellTextBackgroundArgb(
        element: DocumentElement.Table,
        rowIndex: Int,
        column: Int,
        isDarkMode: Boolean
    ): Int {
        val tokens = if (isDarkMode) DocumentColorTokens.Dark else DocumentColorTokens.Light
        val pageBg = tokens.pageBackground

        val tableFillSource = element.presentation?.shading?.fill
            ?: element.metadata.shadingColor
        val tableFill = DocumentTextColorResolver.resolveBackgroundColor(
            tableFillSource, tokens, isDarkMode, pageBg
        )
        val underCell = tableFill ?: pageBg

        val cellFillSource = element.presentation?.rows?.getOrNull(rowIndex)
            ?.cells?.firstOrNull { it.columnIndex == column && !it.isCovered }
            ?.shading?.fill
        val cellFill = DocumentTextColorResolver.resolveBackgroundColor(
            cellFillSource, tokens, isDarkMode, underCell
        )
        return cellFill ?: underCell
    }

    private fun applyResolvedPresentation(
        element: DocumentElement.Table,
        rowIndex: Int,
        output: MutableList<TableCellLayout?>
    ) {
        val presentationRow = element.presentation?.rows?.getOrNull(rowIndex) ?: return
        for (column in output.indices) {
            val resolved = presentationRow.cells.getOrNull(column) ?: continue
            if (resolved.isCovered) continue
            val existing = output[column] ?: continue
            if (existing.isCovered) continue
            output[column] = existing.copy(
                backgroundColor = resolved.shading?.fill ?: existing.backgroundColor,
                borders = resolved.borders.takeIf { it.hasAny() } ?: existing.borders,
                paintBorders = resolved.paintBorders,
                margins = resolved.margins.takeIf { it.hasAny() } ?: existing.margins,
                verticalAlignment = resolved.verticalAlign ?: existing.verticalAlignment
            )
        }
    }

    /**
     * Resolves a cell drawing's frame geometry in points, capped to the
     * available content width. Returns null for element kinds without a
     * frame model.
     */
    private fun cellDrawing(element: DocumentElement, maxWidthPt: Float): CellDrawing? {
        val frame: FrameStyle = when (element) {
            is DocumentElement.Image -> element.frameStyle
            is DocumentElement.Shape -> element.frameStyle
            is DocumentElement.TextBox -> element.frameStyle
            is DocumentElement.WordArt -> element.frameStyle
            is DocumentElement.Chart -> element.frameStyle
            is DocumentElement.SmartArt -> element.frameStyle
            is DocumentElement.Icon -> element.frameStyle
            is DocumentElement.Equation -> element.frameStyle
            is DocumentElement.Media -> element.frameStyle
            is DocumentElement.EmbeddedObject -> element.frameStyle
            is DocumentElement.Drawing -> element.info.frameStyle
            else -> return null
        }
        val width = (frame.widthPoints ?: maxWidthPt.toDouble())
            .toFloat().coerceIn(1f, maxWidthPt.coerceAtLeast(1f))
        val height = frame.heightPoints?.toFloat()?.takeIf { it > 0f }
            ?: (width * 0.75f)
        return CellDrawing(element = element, widthPt = width, heightPt = height)
    }

    private fun TextAlignment.toParagraphAlignment(): ParagraphAlignment = when (this) {
        TextAlignment.START -> ParagraphAlignment.START
        TextAlignment.END -> ParagraphAlignment.END
        TextAlignment.CENTER -> ParagraphAlignment.CENTER
        TextAlignment.JUSTIFIED -> ParagraphAlignment.JUSTIFIED
        TextAlignment.DISTRIBUTED -> ParagraphAlignment.DISTRIBUTED
    }
}
