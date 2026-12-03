package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.ElementIndentation
import com.tosin.docprocessor.domain.model.layout.TableRenderLayout
import com.tosin.docprocessor.domain.model.layout.TableRowLayout

/** Builds the measured render layout for a table, including merged cells. */
internal class TableLayoutBuilder(
    private val columns: TableColumnWidthCalculator,
    private val cells: TableCellLayoutBuilder
) {

    fun build(
        element: DocumentElement.Table,
        widthPt: Float,
        indentation: ElementIndentation = ElementIndentation(),
        isDarkMode: Boolean = false
    ): TableRenderLayout {
        val effectiveWidth = (widthPt - indentation.leftPt - indentation.rightPt)
            .coerceAtLeast(PrintPaginationConstants.MIN_TABLE_COLUMN_WIDTH_PT)

        // `w:tblLayout type="fixed"` honours the authored width/grid exactly
        // (scaling down only when wider than the printable area). Autofit
        // tables size to their content and never stretch to fill the page
        // (WF-T3); a `pct` `w:tblW` resolves against the printable width.
        val presentation = element.presentation
        val isFixed = presentation?.layout.equals("fixed", ignoreCase = true)
        val authoredWidthPt = presentation?.widthPoints
            ?.toFloat()
            ?.takeIf { it > 0f }
        val percentWidthPt = presentation?.widthPercent
            ?.takeIf { presentation.widthType.equals("pct", ignoreCase = true) }
            ?.let { (it / 100.0).toFloat() * effectiveWidth }
            ?.takeIf { it > 0f }
        val cappedWidth = minOf(
            authoredWidthPt ?: Float.MAX_VALUE,
            percentWidthPt ?: Float.MAX_VALUE,
            effectiveWidth
        )

        val columnCount = columns.columnCount(element)
        val (targetWidth, columnWidthsPt) = if (isFixed) {
            val target = if (cappedWidth == Float.MAX_VALUE) effectiveWidth else cappedWidth
            target to columns.resolve(element, target, columnCount)
        } else {
            // Autofit: content-sized columns capped at the authored/available
            // width; the table hugs its content instead of filling the page.
            val maxWidth = if (cappedWidth == Float.MAX_VALUE) effectiveWidth else cappedWidth
            val contentWidths = cells.preferredColumnWidthsPt(element, columnCount, maxWidth)
            val widths = columns.resolveAutofit(element, maxWidth, columnCount, contentWidths)
            widths.sum().coerceAtMost(maxWidth) to widths
        }
        val rowCount = maxOf(element.rows.size, element.richRows.size, 1)
        val rowCells = (0 until rowCount).map { rowIndex ->
            cells.buildRow(element, rowIndex, columnCount, columnWidthsPt, isDarkMode)
        }

        val rowHeights = FloatArray(rowCount) { rowIndex ->
            element.rowHeightsPt.getOrNull(rowIndex)
                ?.takeIf { it > 0f }
                ?: PrintPaginationConstants.MIN_TABLE_ROW_HEIGHT_PT
        }

        rowCells.forEachIndexed { rowIndex, row ->
            val contentHeight = row
                .filter { !it.isCovered && it.rowSpan == 1 }
                .maxOfOrNull { it.contentHeightPt + cells.verticalPadding(it) }
                ?: 0f
            // `w:hRule="exact"` fixes the row height (content may overflow);
            // `atLeast`/`auto` grow to fit content (WF-T4).
            val exact = element.rowHeightRules.getOrNull(rowIndex)
                ?.equals("exact", ignoreCase = true) == true &&
                    (element.rowHeightsPt.getOrNull(rowIndex) ?: 0f) > 0f
            rowHeights[rowIndex] = if (exact) {
                element.rowHeightsPt[rowIndex]
            } else {
                maxOf(rowHeights[rowIndex], contentHeight)
            }
        }

        rowCells.forEachIndexed { rowIndex, row ->
            row.filter { !it.isCovered && it.rowSpan > 1 }.forEach { cell ->
                val endRow = (rowIndex + cell.rowSpan).coerceAtMost(rowCount)
                if (endRow <= rowIndex) return@forEach
                val required = cell.contentHeightPt + cells.verticalPadding(cell)
                val current = (rowIndex until endRow).sumOf { rowHeights[it].toDouble() }.toFloat()
                if (current < required) {
                    // `exact` rows keep their authored height; the deficit is
                    // absorbed by the remaining rows in the span.
                    val flexible = (rowIndex until endRow).filter { r ->
                        element.rowHeightRules.getOrNull(r)
                            ?.equals("exact", ignoreCase = true) != true
                    }
                    if (flexible.isEmpty()) return@forEach
                    val extraPerRow = (required - current) / flexible.size
                    flexible.forEach { rowHeights[it] += extraPerRow }
                }
            }
        }

        val headerRows = element.headerRowCount
        val rowLayouts = rowCells.mapIndexed { rowIndex, row ->
            TableRowLayout(
                heightPt = rowHeights[rowIndex].coerceAtLeast(PrintPaginationConstants.MIN_TABLE_ROW_HEIGHT_PT),
                cells = row,
                isHeader = rowIndex < headerRows
            )
        }

        return TableRenderLayout(
            columnCount = columnCount,
            rowLayouts = rowLayouts,
            cellPaddingPt = PrintPaginationConstants.TABLE_CELL_PADDING_PT,
            gridColumnWidthsPt = columnWidthsPt,
            widthPt = targetWidth
        )
    }

    /** Rows that fit in [availableHeightPt]; used by the continuation split. */
    fun rowFitCount(layout: TableRenderLayout, availableHeightPt: Float): Int {
        var consumedHeight = 0f
        var rowsThatFit = 0
        // Rows are laid out sequentially, so the first row that does not fit
        // ends the fragment; later rows cannot overtake it.
        for (rowLayout in layout.rowLayouts) {
            val nextHeight = consumedHeight + rowLayout.heightPt
            if (nextHeight > availableHeightPt) break
            consumedHeight = nextHeight
            rowsThatFit++
        }
        return rowsThatFit
    }
}
