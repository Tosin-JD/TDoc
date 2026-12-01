package com.tosin.docprocessor.domain.model

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TextSpan

/** One immutable table cell prepared for pagination/canvas rendering. */
data class TableCellModel(
    val text: String,
    val spans: List<TextSpan> = emptyList(),
    val colSpan: Int = 1,
    val rowSpan: Int = 1
)

/** One immutable table row prepared for pagination/canvas rendering. */
data class TableRowModel(
    val cells: List<TableCellModel>,
    val isHeader: Boolean = false,
    val heightPt: Float? = null
) {
    companion object {
        fun from(
            table: DocumentElement.Table,
            rowIndex: Int,
            cell: (Int, Int) -> RichTableCell? = { row, col ->
                table.richRows.getOrNull(row)?.getOrNull(col)
            }
        ): TableRowModel {
            val row = table.rows.getOrNull(rowIndex).orEmpty()
            return TableRowModel(
                cells = row.mapIndexed { colIndex, text ->
                    val rich = cell(rowIndex, colIndex)
                    TableCellModel(
                        text = text,
                        spans = rich?.spans.orEmpty(),
                        colSpan = rich?.colSpan ?: 1,
                        rowSpan = rich?.rowSpan ?: 1
                    )
                },
                isHeader = rowIndex < table.headerRowCount,
                heightPt = table.rowHeightsPt.getOrNull(rowIndex)?.takeIf { it > 0f }
            )
        }
    }
}
