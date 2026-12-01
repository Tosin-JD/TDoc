package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Stable row sorting for [DocumentElement.Table] (WF-H15).
 *
 * Rows that continue a vertical merge travel with their anchor as one unit;
 * a `hasHeader` first row stays in place. Numeric cell text sorts numerically,
 * everything else case-insensitively, and empty cells sort first.
 */
internal object TableRowSortPolicy {

    /**
     * Stable-sorts body rows by the cell text at grid [columnIndex]. Rows that
     * continue a vertical merge move with their anchor as one unit; a
     * [DocumentElement.Table.hasHeader] first row stays in place. Numeric
     * values sort numerically, everything else case-insensitively; empty cells
     * sort first. Returns null for tables with fewer than two sortable rows.
     */
    fun sortRows(
        table: DocumentElement.Table,
        columnIndex: Int,
        ascending: Boolean
    ): DocumentElement.Table? {
        val rich = TableCellEditPolicy.effectiveRichRows(table)
        val headerOffset = if (table.hasHeader) 1 else 0
        if (rich.size - headerOffset < 2) return null
        val body = rich.drop(headerOffset)

        // Group rows into sort units: a row containing vertical-merge
        // continuations belongs to the unit started above it.
        val units = mutableListOf<MutableList<Int>>()
        body.forEachIndexed { index, row ->
            val hasContinue = row.any { TableStructureEditPolicy.isContinue(it) || it.isCovered && TableStructureEditPolicy.isContinue(it) }
            if (hasContinue && units.isNotEmpty()) units.last() += index
            else units += mutableListOf(index)
        }

        fun keyOf(rowIndex: Int): Comparable<*> {
            val row = body[rowIndex]
            val cell = TableStructureEditPolicy.cellAtColumn(row, columnIndex) ?: return ""
            val text = TableCellEditPolicy.plainTextOf(cell.spans).trim()
            return text.toDoubleOrNull() ?: text.lowercase()
        }

        val sortedUnits = units.sortedWith { a, b ->
            @Suppress("UNCHECKED_CAST")
            val result = (keyOf(a.first()) as Comparable<Any>).compareTo(keyOf(b.first()) as Any)
            if (result != 0) (if (ascending) result else -result)
            else a.first().compareTo(b.first()) // stable tie-break
        }

        val permutation = sortedUnits.flatten()
        val sortedBody = permutation.map { body[it] }
        val newRich = rich.take(headerOffset) + sortedBody
        val result = TableStructureEditPolicy.rebuildPlain(table, newRich)

        val heights = table.rowHeightsPt.toMutableList()
        if (heights.size == rich.size) {
            val head = heights.take(headerOffset)
            val sortedHeights = permutation.map { heights[headerOffset + it] }
            return result.copy(rowHeightsPt = head + sortedHeights)
        }
        return result
    }
}
