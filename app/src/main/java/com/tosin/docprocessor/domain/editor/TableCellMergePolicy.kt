package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Horizontal/vertical merge and split edits for [DocumentElement.Table] (WF-H13).
 *
 * All coordinates are grid coordinates. A merge anchor absorbs a run of
 * single-column cells; [TableStructureEditPolicy.normalizeMerges] then derives
 * final `rowSpan`/`verticalMerge` values and clears orphaned continuations.
 */
internal object TableCellMergePolicy {

    /**
     * Merges the run of consecutive single-column, non-covered cells starting at
     * grid `(row, col)` into the anchor (`colSpan` = run length). Returns null
     * when the anchor is missing, covered, or already spans columns.
     */
    fun mergeHorizontally(table: DocumentElement.Table, row: Int, col: Int): DocumentElement.Table? {
        val rich = TableCellEditPolicy.effectiveRichRows(table).toMutableList()
        val rowCells = rich.getOrNull(row) ?: return null
        val anchorIndex = TableStructureEditPolicy.cellIndexAtColumn(rowCells, col) ?: return null
        if (TableStructureEditPolicy.gridStarts(rowCells)[anchorIndex] != col) return null
        val anchor = rowCells[anchorIndex]
        if (anchor.isCovered || anchor.colSpan != 1 ||
            TableStructureEditPolicy.isContinue(anchor) ||
            TableStructureEditPolicy.isRestart(anchor)
        ) return null

        var end = anchorIndex
        while (end + 1 < rowCells.size) {
            val next = rowCells[end + 1]
            if (next.isCovered || next.colSpan != 1 ||
                TableStructureEditPolicy.isContinue(next) ||
                TableStructureEditPolicy.isRestart(next)
            ) break
            end++
        }
        if (end == anchorIndex) return null

        val span = end - anchorIndex + 1
        val mergedAnchor = anchor.copy(
            colSpan = span,
            metadata = anchor.metadata.copy(gridSpan = span.takeIf { it > 1 })
        )
        rich[row] = rowCells.take(anchorIndex) + mergedAnchor + rowCells.drop(end + 1)
        return TableStructureEditPolicy.rebuildPlain(
            table,
            TableStructureEditPolicy.normalizeMerges(rich)
        )
    }

    /**
     * Merges the cells below grid `(row, col)` into the anchor as vertical
     * continuations; [TableStructureEditPolicy.normalizeMerges] extends the anchor's `rowSpan`.
     */
    fun mergeVertically(table: DocumentElement.Table, row: Int, col: Int): DocumentElement.Table? {
        val rich = TableCellEditPolicy.effectiveRichRows(table).toMutableList()
        val anchor = TableStructureEditPolicy.cellAtColumn(
            rich.getOrNull(row) ?: return null, col
        ) ?: return null
        val index = TableStructureEditPolicy.cellIndexAtColumn(rich[row], col) ?: return null
        if (TableStructureEditPolicy.gridStarts(rich[row]).getOrNull(index) != col) return null
        if (anchor.isCovered || TableStructureEditPolicy.isContinue(anchor) ||
            TableStructureEditPolicy.isRestart(anchor) || anchor.colSpan != 1
        ) return null

        var merged = 0
        var r = row + 1
        while (r < rich.size) {
            val below = TableStructureEditPolicy.cellAtColumn(rich[r], col) ?: break
            if (below.isCovered || below.colSpan != 1 ||
                TableStructureEditPolicy.isContinue(below) ||
                TableStructureEditPolicy.isRestart(below)
            ) break
            val idx = TableStructureEditPolicy.cellIndexAtColumn(rich[r], col)!!
            rich[r] = rich[r].toMutableList().also {
                it[idx] = below.copy(
                    spans = emptyList(),
                    isCovered = true,
                    rowSpan = 1,
                    metadata = below.metadata.copy(verticalMerge = "continue")
                )
            }
            merged++
            r++
        }
        if (merged == 0) return null
        // Mark the anchor as a merge restart so normalizeMerges extends rowSpan.
        val anchorRowCells = rich[row].toMutableList()
        val anchorIndex = TableStructureEditPolicy.cellIndexAtColumn(anchorRowCells, col) ?: return null
        anchorRowCells[anchorIndex] = anchorRowCells[anchorIndex].copy(
            metadata = anchorRowCells[anchorIndex].metadata.copy(verticalMerge = "restart")
        )
        rich[row] = anchorRowCells
        return TableStructureEditPolicy.rebuildPlain(
            table,
            TableStructureEditPolicy.normalizeMerges(rich)
        )
    }

    /**
     * Splits a merge anchor at grid `(row, col)` back into single cells. The
     * first cell keeps the anchor's content; sibling positions are empty but
     * inherit the anchor's metadata (borders/shading/margins survive through
     * the shared [RichTableCell.metadata]).
     */
    fun splitCell(table: DocumentElement.Table, row: Int, col: Int): DocumentElement.Table? {
        val rich = TableCellEditPolicy.effectiveRichRows(table).toMutableList()
        val rowCells = rich.getOrNull(row) ?: return null
        val anchorIndex = TableStructureEditPolicy.cellIndexAtColumn(rowCells, col) ?: return null
        if (TableStructureEditPolicy.gridStarts(rowCells)[anchorIndex] != col) return null
        val anchor = rowCells[anchorIndex]
        if (anchor.isCovered || (anchor.colSpan <= 1 && anchor.rowSpan <= 1)) return null

        val colSpan = anchor.colSpan.coerceAtLeast(1)
        val singles = (0 until colSpan).map { index ->
            anchor.copy(
                spans = if (index == 0) anchor.spans else emptyList(),
                colSpan = 1,
                rowSpan = 1,
                isCovered = false,
                metadata = anchor.metadata.copy(
                    verticalMerge = null,
                    horizontalMerge = null,
                    gridSpan = null
                )
            )
        }
        rich[row] = rowCells.take(anchorIndex) + singles + rowCells.drop(anchorIndex + 1)
        // Continue cells below lose their anchor; normalizeMerges surfaces them.
        return TableStructureEditPolicy.rebuildPlain(
            table,
            TableStructureEditPolicy.normalizeMerges(rich)
        )
    }
}
