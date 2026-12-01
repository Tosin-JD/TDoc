package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TableCellMetadata
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Pure column insert/delete edits for [DocumentElement.Table] (WF-H12).
 *
 * Coordinates are grid coordinates matching [TableCellEditPolicy]; cells
 * inside a horizontal span grow or shrink with the inserted/deleted column.
 * Merges are re-derived by [TableStructureEditPolicy.normalizeMerges].
 */
internal object TableColumnEditPolicy {

    /** Inserts an empty column at grid position [columnIndex] (0..columnCount). */
    fun insertColumn(table: DocumentElement.Table, columnIndex: Int): DocumentElement.Table? {
        val rich = TableCellEditPolicy.effectiveRichRows(table)
        if (rich.isEmpty()) return null
        val columnCount = TableStructureEditPolicy.gridColumnCount(rich)
        val at = columnIndex.coerceIn(0, columnCount)

        val newRich = rich.map { row ->
            val output = mutableListOf<RichTableCell>()
            var cursor = 0
            var inserted = false
            row.forEach { cell ->
                val span = cell.colSpan.coerceAtLeast(1)
                when {
                    // Column lands strictly inside a horizontal span: grow it.
                    !inserted && at > cursor && at < cursor + span -> {
                        output += cell.copy(colSpan = span + 1)
                        inserted = true
                    }

                    !inserted && at <= cursor -> {
                        output += emptyCellLike(cell)
                        output += cell
                        inserted = true
                    }

                    else -> output += cell
                }
                cursor += span
            }
            if (!inserted) output += emptyCellLike(row.lastOrNull())
            output
        }
        val result = TableStructureEditPolicy.rebuildPlain(
            table,
            TableStructureEditPolicy.normalizeMerges(newRich)
        )
        val widths = table.gridColumnWidthsPt.toMutableList()
        if (widths.isNotEmpty()) {
            widths.add(at.coerceIn(0, widths.size), widths.getOrElse(at - 1) { 0f })
            return result.copy(gridColumnWidthsPt = widths)
        }
        return result
    }

    private fun emptyCellLike(reference: RichTableCell?): RichTableCell = RichTableCell(
        spans = listOf(TextSpan("")),
        metadata = TableCellMetadata(
            shadingColor = reference?.metadata?.shadingColor,
            borderSummary = reference?.metadata?.borderSummary,
            margins = reference?.metadata?.margins
                ?: com.tosin.docprocessor.data.parser.internal.models.EdgeInsets()
        )
    )

    /** Deletes grid column [columnIndex]; spans covering it shrink by one. */
    fun deleteColumn(table: DocumentElement.Table, columnIndex: Int): DocumentElement.Table? {
        val rich = TableCellEditPolicy.effectiveRichRows(table)
        if (rich.isEmpty()) return null
        val columnCount = TableStructureEditPolicy.gridColumnCount(rich)
        if (columnIndex !in 0 until columnCount) return null

        val newRich = rich.map { row ->
            val output = mutableListOf<RichTableCell>()
            var cursor = 0
            row.forEach { cell ->
                val span = cell.colSpan.coerceAtLeast(1)
                val covers = columnIndex in cursor until cursor + span
                when {
                    !covers -> output += cell
                    span > 1 -> output += cell.copy(colSpan = span - 1)
                    else -> Unit // single-column cell: drop it
                }
                cursor += span
            }
            output
        }
        val result = TableStructureEditPolicy.rebuildPlain(
            table,
            TableStructureEditPolicy.normalizeMerges(newRich.filter { it.isNotEmpty() })
        )
        val widths = table.gridColumnWidthsPt.toMutableList()
        if (widths.size == columnCount && columnIndex < widths.size) {
            widths.removeAt(columnIndex)
            return result.copy(gridColumnWidthsPt = widths)
        }
        return result
    }
}
