package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TableCellMetadata
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.TableAnchorKind
import com.tosin.docprocessor.domain.document.model.style.TablePosition
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Pure row/column structural edits for [DocumentElement.Table] (WF-H12).
 *
 * Coordinates are *grid* coordinates matching [TableCellEditPolicy]: a cell's
 * grid column is the cumulative sum of preceding `colSpan`s. Vertical merges
 * use `metadata.verticalMerge` (`restart`/`continue`) plus `rowSpan`; covered
 * merge placeholders carry `isCovered`.
 *
 * Edits clone/shrink the rich grid, then [normalizeMerges] re-derives every
 * `rowSpan` and clears orphaned continuations so the table always resolves
 * cleanly through `TableMergeResolver`/`TablePresentationResolver`.
 */
object TableStructureEditPolicy {

    internal fun rebuildPlain(
        table: DocumentElement.Table,
        richRows: List<List<RichTableCell>>
    ): DocumentElement.Table = table.copy(
        richRows = richRows,
        rows = richRows.map { row -> row.map { TableCellEditPolicy.plainTextOf(it.spans) } }
    )

    internal fun gridStarts(row: List<RichTableCell>): List<Int> {
        var column = 0
        return row.map { cell ->
            val start = column
            column += cell.colSpan.coerceAtLeast(1)
            start
        }
    }

    /** Cell whose span covers grid [column] in [row], or null. */
    internal fun cellAtColumn(row: List<RichTableCell>, column: Int): RichTableCell? {
        var cursor = 0
        row.forEach { cell ->
            val span = cell.colSpan.coerceAtLeast(1)
            if (column in cursor until cursor + span) return cell
            cursor += span
        }
        return null
    }

    /** Index into the row's cell list of the cell starting at grid [column]. */
    internal fun cellIndexAtColumn(row: List<RichTableCell>, column: Int): Int? {
        var cursor = 0
        row.forEachIndexed { index, cell ->
            if (cursor == column) return index
            cursor += cell.colSpan.coerceAtLeast(1)
        }
        return null
    }

    internal fun isRestart(cell: RichTableCell): Boolean =
        cell.metadata.verticalMerge?.lowercase() == "restart"

    internal fun isContinue(cell: RichTableCell): Boolean {
        val v = cell.metadata.verticalMerge?.lowercase()
        return v == "continue" || v == "cont"
    }

    internal fun gridColumnCount(rows: List<List<RichTableCell>>): Int =
        rows.maxOfOrNull { row ->
            gridStarts(row).lastOrNull()?.let { it + row.last().colSpan.coerceAtLeast(1) } ?: 0
        } ?: 0

    /**
     * Recomputes every vertical merge: `restart` anchors get the exact
     * `rowSpan` of their following `continue` run; `continue` cells with no
     * anchor above (broken chains) are converted to plain cells.
     */
    internal fun normalizeMerges(rows: List<List<RichTableCell>>): List<List<RichTableCell>> {
        if (rows.isEmpty()) return rows
        val columnCount = gridColumnCount(rows)
        val result = rows.map { it.toMutableList() }

        for (column in 0 until columnCount) {
            var anchorRow = -1
            var anchorIndex = -1
            var chainEnd = -1

            fun closeChain() {
                if (anchorRow >= 0) {
                    val cells = result[anchorRow]
                    val idx = anchorIndex
                    if (idx != null && idx < cells.size) {
                        val span = (chainEnd - anchorRow + 1).coerceAtLeast(1)
                        cells[idx] = cells[idx].copy(
                            rowSpan = span,
                            metadata = cells[idx].metadata.copy(
                                verticalMerge = if (span > 1) "restart" else null
                            )
                        )
                    }
                }
                anchorRow = -1
                anchorIndex = -1
                chainEnd = -1
            }

            rows.forEachIndexed { rowIndex, row ->
                val index = cellIndexAtColumn(row, column)
                val cell = index?.let { row[it] }
                when {
                    cell == null -> closeChain()
                    isRestart(cell) -> {
                        closeChain()
                        anchorRow = rowIndex
                        anchorIndex = index
                        chainEnd = rowIndex
                    }

                    isContinue(cell) && anchorRow >= 0 -> {
                        chainEnd = rowIndex
                        result[rowIndex][index!!] = cell.copy(isCovered = true, rowSpan = 1)
                    }

                    isContinue(cell) -> {
                        // Orphaned continuation: surface it as a normal cell.
                        result[rowIndex][index!!] = cell.copy(
                            isCovered = false,
                            rowSpan = 1,
                            metadata = cell.metadata.copy(verticalMerge = null)
                        )
                    }

                    else -> closeChain()
                }
            }
            closeChain()
        }
        return result
    }

    // --- Row insert -----------------------------------------------------------

    /**
     * Inserts a row at grid position [rowIndex] (0..rowCount). The new row
     * clones the row above (or the first row when inserting at the top) so it
     * inherits cell formatting; columns inside an active vertical merge become
     * continuations and [normalizeMerges] extends the anchor's `rowSpan`.
     */
    fun insertRow(table: DocumentElement.Table, rowIndex: Int): DocumentElement.Table? {
        val rich = TableCellEditPolicy.effectiveRichRows(table)
        if (rich.isEmpty()) return null
        val at = rowIndex.coerceIn(0, rich.size)
        val reference = rich.getOrNull(at - 1) ?: rich.first()
        val columnCount = gridColumnCount(rich)

        val newCells = mutableListOf<RichTableCell>()
        var column = 0
        reference.forEach { refCell ->
            val span = refCell.colSpan.coerceAtLeast(1)
            // Covered when a merge anchored above reaches the insertion point.
            val covered = (column until column + span).any { c ->
                mergeCoversInsert(rich, c, at)
            }
            newCells += if (covered) {
                RichTableCell(
                    spans = emptyList(),
                    isCovered = true,
                    metadata = TableCellMetadata(verticalMerge = "continue")
                )
            } else {
                refCell.copy(
                    colSpan = span,
                    rowSpan = 1,
                    isCovered = false,
                    metadata = refCell.metadata.copy(verticalMerge = null, horizontalMerge = null)
                )
            }
            column += span
        }
        while (column < columnCount) {
            newCells += RichTableCell(spans = listOf(TextSpan("")))
            column++
        }

        val merged = normalizeMerges(rich.toMutableList().also { it.add(at, newCells) })
        val result = rebuildPlain(table, merged)
        val heights = table.rowHeightsPt.toMutableList()
        if (heights.isNotEmpty()) {
            heights.add(at.coerceIn(0, heights.size), heights.getOrElse(at - 1) { 0f })
            return result.copy(rowHeightsPt = heights)
        }
        return result
    }

    /** True when a vertical merge anchored at/above row [insertAt - 1] covers [insertAt]. */
    private fun mergeCoversInsert(rows: List<List<RichTableCell>>, column: Int, insertAt: Int): Boolean {
        var r = insertAt - 1
        while (r >= 0) {
            val cell = cellAtColumn(rows[r], column) ?: return false
            when {
                isRestart(cell) -> return r + cell.rowSpan > insertAt
                isContinue(cell) -> r--
                else -> return false
            }
        }
        return false
    }

    // --- Row delete -----------------------------------------------------------

    /** Deletes grid row [rowIndex]; [normalizeMerges] repairs crossing chains. */
    fun deleteRow(table: DocumentElement.Table, rowIndex: Int): DocumentElement.Table? {
        val rich = TableCellEditPolicy.effectiveRichRows(table).toMutableList()
        if (rowIndex !in rich.indices) return null
        rich.removeAt(rowIndex)
        val result = rebuildPlain(table, normalizeMerges(rich))
        val heights = table.rowHeightsPt.toMutableList()
        if (heights.size == table.rowHeightsPt.size && rowIndex < heights.size) {
            heights.removeAt(rowIndex)
            return result.copy(rowHeightsPt = heights)
        }
        return result
    }

    // --- Column edits ---------------------------------------------------------
    /** Inserts an empty column at grid position [columnIndex] (0..columnCount). */
    fun insertColumn(table: DocumentElement.Table, columnIndex: Int): DocumentElement.Table? =
        TableColumnEditPolicy.insertColumn(table, columnIndex)

    /** Deletes grid column [columnIndex]; spans covering it shrink by one. */
    fun deleteColumn(table: DocumentElement.Table, columnIndex: Int): DocumentElement.Table? =
        TableColumnEditPolicy.deleteColumn(table, columnIndex)

    // --- Merge / split (WF-H13) ------------------------------------------------
    /** Merges the run of single-column cells starting at grid `(row, col)`. */
    fun mergeHorizontally(table: DocumentElement.Table, row: Int, col: Int): DocumentElement.Table? =
        TableCellMergePolicy.mergeHorizontally(table, row, col)

    /** Merges the cells below grid `(row, col)` into the anchor as continuations. */
    fun mergeVertically(table: DocumentElement.Table, row: Int, col: Int): DocumentElement.Table? =
        TableCellMergePolicy.mergeVertically(table, row, col)

    /** Splits a merge anchor at grid `(row, col)` back into single cells. */
    fun splitCell(table: DocumentElement.Table, row: Int, col: Int): DocumentElement.Table? =
        TableCellMergePolicy.splitCell(table, row, col)

    // --- Row sort (WF-H15) -----------------------------------------------------
    /** Stable-sorts body rows by the cell text at grid [columnIndex]. */
    fun sortRows(
        table: DocumentElement.Table, columnIndex: Int, ascending: Boolean
    ): DocumentElement.Table? = TableRowSortPolicy.sortRows(table, columnIndex, ascending)

    // --- Cell / table alignment & text wrap (WF-H16) ----------------------------
    /** Sets the horizontal alignment of one cell. */
    fun setCellHorizontalAlign(
        table: DocumentElement.Table, row: Int, col: Int, align: TextAlignment
    ): DocumentElement.Table? = TablePresentationEditPolicy.setCellHorizontalAlign(table, row, col, align)

    /** Sets the vertical alignment of one cell. */
    fun setCellVerticalAlign(
        table: DocumentElement.Table, row: Int, col: Int, align: VerticalCellAlign
    ): DocumentElement.Table? = TablePresentationEditPolicy.setCellVerticalAlign(table, row, col, align)

    /** wrap: "nowrap" disables wrapping; null restores auto behaviour. */
    fun setCellTextWrap(
        table: DocumentElement.Table, row: Int, col: Int, wrap: String?
    ): DocumentElement.Table? = TablePresentationEditPolicy.setCellTextWrap(table, row, col, wrap)

    /** Table-level alignment via the resolved presentation (WF-H16). */
    fun setTableAlignment(
        table: DocumentElement.Table, align: TextAlignment
    ): DocumentElement.Table? = TablePresentationEditPolicy.setTableAlignment(table, align)

    // --- Anchor / position (WF-H17) --------------------------------------------
    /** Changes the table's inline/floating anchor kind (WF-H17). */
    fun setAnchorKind(
        table: DocumentElement.Table, kind: TableAnchorKind
    ): DocumentElement.Table? = TablePresentationEditPolicy.setAnchorKind(table, kind)

    /** Changes the floating table's position (WF-H17). */
    fun setAnchorPosition(
        table: DocumentElement.Table, position: TablePosition
    ): DocumentElement.Table? = TablePresentationEditPolicy.setAnchorPosition(table, position)

    // --- Caption / description (WF-H18) ------------------------------------------

    /** Sets or clears the table caption (WF-H18). */
    fun setCaption(table: DocumentElement.Table, caption: String?): DocumentElement.Table? =
        TablePresentationEditPolicy.setCaption(table, caption)

    /** Sets or clears the table description (WF-H18). */
    fun setDescription(table: DocumentElement.Table, description: String?): DocumentElement.Table? =
        TablePresentationEditPolicy.setDescription(table, description)
}
