package com.tosin.docprocessor.ui.components.table

import androidx.compose.ui.graphics.Color
import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.domain.editor.TableCellEditPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.pagination.table.TableMergeResolver
import com.tosin.docprocessor.ui.components.table.model.TableCellUi
import com.tosin.docprocessor.ui.components.table.model.TableRowUi
import com.tosin.docprocessor.ui.components.table.model.TableUiModel

/**
 * Fallback projection for tables without a resolved presentation: merges rich
 * rows, fills gaps from plain text and keeps the grid rectangular so cells can
 * be addressed by column index.
 */
internal object TableLegacyUiMapper {

    fun map(table: DocumentElement.Table): TableUiModel {
        val richRows = table.richRows.takeIf { it.isNotEmpty() }?.let(TableMergeResolver::resolve)
        val columnCount = columnCount(table, richRows)
        if (columnCount == 0) {
            return TableUiModel(columnCount = 0, rows = emptyList(), columnWeights = emptyList())
        }

        val rowCount = maxOf(table.rows.size, richRows?.size ?: 0)
        val rows = (0 until rowCount).map { rowIndex ->
            val isHeader = rowIndex < table.headerRowCount
            TableRowUi(
                cells = buildRow(
                    table = table,
                    rowIndex = rowIndex,
                    columnCount = columnCount,
                    richRow = richRows?.getOrNull(rowIndex),
                    plainRow = table.rows.getOrNull(rowIndex),
                    isHeader = isHeader
                ),
                isHeader = isHeader
            )
        }

        val tableBorders = table.metadata.borders
        val hasTableBorders = tableBorders.hasAny()
        return TableUiModel(
            columnCount = columnCount,
            rows = rows,
            columnWeights = TableColumnWeightResolver.legacyWeights(table, richRows, columnCount),
            tableBackground = parseColor(table.metadata.shadingColor),
            tableBackgroundSource = table.metadata.shadingColor,
            outerBorders = tableBorders.takeIf { hasTableBorders },
            isStriped = false,
            sourceWidthsPt = table.gridColumnWidthsPt
        )
    }

    private fun columnCount(
        table: DocumentElement.Table,
        richRows: List<List<RichTableCell>>?
    ): Int {
        val richColumns = richRows?.maxOfOrNull { row ->
            row.sumOf { it.colSpan.coerceAtLeast(1) }
        } ?: 0
        val plainColumns = table.rows.maxOfOrNull { it.size } ?: 0
        return maxOf(richColumns, plainColumns, table.gridColumnWidthsPt.size, 0)
    }

    private fun buildRow(
        table: DocumentElement.Table,
        rowIndex: Int,
        columnCount: Int,
        richRow: List<RichTableCell>?,
        plainRow: List<String>?,
        isHeader: Boolean
    ): List<TableCellUi> {
        val cells = MutableList<TableCellUi?>(columnCount) { null }

        if (richRow != null) {
            var column = 0
            richRow.forEach { richCell ->
                if (column >= columnCount) return@forEach
                val colSpan = richCell.colSpan.coerceIn(1, columnCount - column)
                val cell = richCell.toUi(
                    plainText = plainRow?.getOrNull(column),
                    colSpan = colSpan
                ).let { ui ->
                    // Header rows are emphasised with bold text.
                    if (isHeader) {
                        ui.copy(spans = ui.spans.map { it.copy(isBold = true) })
                    } else {
                        ui
                    }
                }
                cells[column] = cell

                // Horizontal-span placeholders keep the row rectangular so the
                // renderer can address cells by column index.
                for (offset in 1 until colSpan) {
                    cells[column + offset] = cell.copy(
                        text = "",
                        spans = emptyList(),
                        colSpan = 1,
                        rowSpan = 1,
                        isCovered = true,
                        backgroundColor = null,
                        borders = null,
                        margins = null
                    )
                }
                column += colSpan
            }
        }

        // Fill remaining slots from the plain-text projection (also the whole row
        // for tables that carry no rich data).
        for (column in 0 until columnCount) {
            if (cells[column] == null) {
                cells[column] = TableCellUi(text = plainRow?.getOrNull(column).orEmpty())
            }
        }

        return cells.mapIndexed { column, cell ->
            val ui = cell ?: TableCellUi(text = "")
            if (ui.isCovered) ui
            else ui.copy(
                isCellEditable = TableCellEditPolicy.isEditableGridCell(
                    table, rowIndex, column
                )
            )
        }
    }

    private fun RichTableCell.toUi(plainText: String?, colSpan: Int): TableCellUi {
        val text = spans.joinToString("") { it.text }.ifEmpty { plainText.orEmpty() }
        return TableCellUi(
            text = text,
            alignment = horizontalAlignment.toCellAlignment(),
            colSpan = colSpan,
            rowSpan = rowSpan.coerceAtLeast(1),
            isCovered = isCovered,
            backgroundColor = backgroundColor?.let(::parseColor) ?: Color.Transparent,
            backgroundColorSource = backgroundColor,
            spans = spans,
            borders = borders,
            margins = margins,
            verticalAlignment = verticalAlignment,
            textWrap = textWrap
        )
    }
}
