package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Pure table-cell text editing helpers (WF-C23).
 *
 * [DocumentElement.Table.richRows] is authoritative for styled content when
 * present; [DocumentElement.Table.rows] plain text is kept in sync on every
 * successful edit. Tables without rich rows are edited through a synthesized
 * rectangular grid so plain-text-only tables remain editable.
 *
 * Two coordinate spaces are supported:
 *  - *grid* coordinates `(row, column)` address the visual table grid, as seen
 *    by renderers ([com.tosin.docprocessor.ui.components.table.TableUiModel]).
 *    Grid columns count merge spans, so a cell's grid column is not necessarily
 *    its index inside a `richRows` row list.
 *  - *rich* coordinates `(row, cellIndex)` index [DocumentElement.Table.richRows]
 *    directly; covered merge cells (`isCovered`) and out-of-range positions are
 *    rejected.
 */
object TableCellEditPolicy {

    // --- Grid coordinates (what the UI sees) ---

    /**
     * Maps a grid column to the index of the logical cell inside
     * [DocumentElement.Table.richRows] `row`, or null when the position is not
     * editable (no cell, covered by a merge, or outside the grid).
     */
    fun richCellIndex(table: DocumentElement.Table, row: Int, gridColumn: Int): Int? {
        val cells = effectiveRichRows(table).getOrNull(row) ?: return null
        var column = 0
        cells.forEachIndexed { index, cell ->
            val span = cell.colSpan.coerceAtLeast(1)
            if (column == gridColumn) {
                return if (cell.isCovered) null else index
            }
            column += span
        }
        return null
    }

    fun isEditableGridCell(table: DocumentElement.Table, row: Int, gridColumn: Int): Boolean =
        richCellIndex(table, row, gridColumn) != null

    /**
     * All editable `(row, gridColumn)` pairs in row-major order, using the
     * same grid-column accumulation as [richCellIndex] (merge spans advance
     * the column; covered cells occupy a column but are not editable).
     * Used by cell-surface registration (TODO10D D.2) and cell-range
     * coverage (TODO10D D.5).
     */
    fun editableGridCells(table: DocumentElement.Table): List<Pair<Int, Int>> =
        effectiveRichRows(table).flatMapIndexed { row, cells ->
            buildList {
                var column = 0
                cells.forEach { cell ->
                    val span = cell.colSpan.coerceAtLeast(1)
                    if (!cell.isCovered) add(row to column)
                    column += span
                }
            }
        }

    /** Styled spans of the cell at grid `(row, gridColumn)`, or null. */
    fun spansForGridCell(
        table: DocumentElement.Table,
        row: Int,
        gridColumn: Int
    ): List<TextSpan>? {
        val index = richCellIndex(table, row, gridColumn) ?: return null
        return effectiveRichRows(table)[row].getOrNull(index)?.spans
    }

    /**
     * Replaces spans for the cell at grid `(row, gridColumn)`. Returns null
     * when the position is not editable.
     */
    fun updateGridCellSpans(
        table: DocumentElement.Table,
        row: Int,
        gridColumn: Int,
        newSpans: List<TextSpan>
    ): DocumentElement.Table? {
        val index = richCellIndex(table, row, gridColumn) ?: return null
        return updateCellSpans(table, row, index, newSpans)
    }

    // --- Rich coordinates (richRows cell index) ---

    fun isEditableCell(table: DocumentElement.Table, row: Int, col: Int): Boolean {
        val cell = cellAt(table, row, col) ?: return false
        return !cell.isCovered
    }

    /**
     * Replaces spans for the rich cell at `row`/`col` (index into the
     * `richRows` row list, not the grid column). Returns null when the cell
     * is not editable (missing, out of range, or covered by a merge).
     * Preserves cell metadata, merges, borders, and table-level fields.
     */
    fun updateCellSpans(
        table: DocumentElement.Table,
        row: Int,
        col: Int,
        newSpans: List<TextSpan>
    ): DocumentElement.Table? {
        val richRows = effectiveRichRows(table)
        val cell = richRows.getOrNull(row)?.getOrNull(col) ?: return null
        if (cell.isCovered) return null
        val plain = plainTextOf(newSpans)
        val newRichRows = richRows.mapIndexed { r, cells ->
            if (r != row) cells
            else cells.mapIndexed { c, richCell ->
                if (c != col) richCell else richCell.copy(spans = newSpans)
            }
        }
        val newRows = syncPlainRows(table.rows, newRichRows, row, col, plain)
        return table.copy(rows = newRows, richRows = newRichRows)
    }

    fun plainTextOf(spans: List<TextSpan>): String = TextSpanPolicy.text(spans)

    /**
     * Rich rows used for editing: the stored [DocumentElement.Table.richRows]
     * when present, otherwise a synthesized rectangular grid built from the
     * plain [DocumentElement.Table.rows] so plain-text-only tables stay
     * editable. Synthesized cells carry no merge/border metadata.
     */
    fun effectiveRichRows(table: DocumentElement.Table): List<List<RichTableCell>> {
        if (table.richRows.isNotEmpty()) return table.richRows
        if (table.rows.isEmpty()) return emptyList()
        return table.rows.map { row ->
            row.map { text -> RichTableCell(spans = listOf(TextSpan(text))) }
        }
    }

    private fun cellAt(table: DocumentElement.Table, row: Int, col: Int): RichTableCell? {
        val cells = effectiveRichRows(table).getOrNull(row) ?: return null
        return cells.getOrNull(col)
    }

    /**
     * Updates `rows[row][col]` when dimensions match; otherwise rebuilds the
     * plain-text grid from [richRows] so both stay consistent.
     */
    private fun syncPlainRows(
        rows: List<List<String>>,
        richRows: List<List<RichTableCell>>,
        row: Int,
        col: Int,
        plain: String
    ): List<List<String>> {
        val dimensionsMatch =
            rows.size == richRows.size &&
                    rows.indices.all { r -> rows[r].size == richRows[r].size }
        if (!dimensionsMatch) {
            return richRows.map { cells -> cells.map { plainTextOf(it.spans) } }
        }
        return rows.mapIndexed { r, cells ->
            if (r != row) cells
            else cells.mapIndexed { c, text -> if (c != col) text else plain }
        }
    }
}
