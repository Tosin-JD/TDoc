package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId

/**
 * TODO10D D.1 — selection representation decision (recorded):
 *
 * **Option 2 chosen: cell-scoped parallel selection state.** Cell text
 * selection lives in `EditorUiState.tableCellSelection: TableCellRange?`,
 * beside — not inside — `DocumentSelection`. Rationale: `DocumentSelection`
 * parts are keyed by flat `elementId` + content offsets, but a table is ONE
 * `DocumentElement.Table` whose cell content blocks are nested in the rich
 * tree (`RichSelectionProjection` is depth-0-only), so Option 1 (extending
 * `DocumentSelection`) would break the "elementId ∈ documentElements"
 * invariant and ripple through serializers/policies/toolbar. Option 3
 * (encoding cell ranges into `Kind.TABLE` offsets) was rejected as a hack.
 * Option 2 reuses this file's already-tested cursor/range model and the
 * rich ops that consume it (`InsertRichTableCellText`, `ClearRichTableRange`).
 *
 * Arbitration (see `SelectionCommands`): exactly one selection is "live" —
 * when `activeTableCell != null` and the table still resolves, cell commands
 * (copy/cut/delete/format-target) win; `activeSelection` remains stored for
 * document-level ops. A document gesture that produces a non-null
 * `activeSelection` clears `tableCellSelection`; activating a cell does NOT
 * clear `activeSelection` (different scope).
 *
 * TODO10D D.5 — cross-cell text selection is **deferred**. `TableCellRange`
 * already models multi-cell anchor→focus ranges in row-major order, but
 * producing them needs cell surfaces in the controller's document order,
 * per-cell offset-precise delete/copy policies, and gesture hit-testing
 * across `TableGrid`'s single `Layout`. Interim behaviour: drag-selection
 * inside the table is handled by the active cell's native field selection
 * only; long-press on an inactive cell activates it. Extension point: add
 * `cellRef`-bearing records to `SelectionSurfaceRegistry` document order and
 * produce `TableCellRange` from cell-anchor → cell-focus hits — do NOT force
 * `TableCellRange` into `DocumentSelection.Parts`.
 */
data class TableCellCursor(
    val tableId: StableNodeId,
    val rowIndex: Int,
    val columnIndex: Int,
    val blockId: StableNodeId? = null,
    val utf16Offset: Int = 0
)

data class TableCellRange(
    val anchor: TableCellCursor,
    val focus: TableCellCursor
) {
    fun normalized(): TableCellRange =
        if (compare(anchor, focus) <= 0) this else copy(anchor = focus, focus = anchor)

    fun contains(cursor: TableCellCursor): Boolean {
        val normalized = normalized()
        return cursor.tableId == normalized.anchor.tableId &&
                compare(cursor, normalized.anchor) >= 0 &&
                compare(cursor, normalized.focus) <= 0
    }

    companion object {
        fun compare(left: TableCellCursor, right: TableCellCursor): Int {
            val tableOrder = left.tableId.value.compareTo(right.tableId.value)
            if (tableOrder != 0) return tableOrder
            val rowOrder = left.rowIndex.compareTo(right.rowIndex)
            if (rowOrder != 0) return rowOrder
            val columnOrder = left.columnIndex.compareTo(right.columnIndex)
            if (columnOrder != 0) return columnOrder
            val blockOrder = left.blockId?.value.orEmpty().compareTo(right.blockId?.value.orEmpty())
            if (blockOrder != 0) return blockOrder
            return left.utf16Offset.compareTo(right.utf16Offset)
        }
    }
}

data class ResolvedTableCell(
    val tableId: StableNodeId,
    val rowIndex: Int,
    val columnIndex: Int,
    val cell: BlockNode.TableCell,
    val contentBlock: BlockNode?,
    val contentBlockId: StableNodeId?
)

/** Resolves table cell addresses against nested tables rather than only body-level tables. */
object NestedTableSelection {
    fun resolve(document: ParsedDocument, cursor: TableCellCursor): ResolvedTableCell? {
        val tableLocation = RichDocumentTraversal.find(document, cursor.tableId) ?: return null
        val table = tableLocation.block as? BlockNode.Table ?: return null
        val row = table.rows.getOrNull(cursor.rowIndex) ?: return null
        val cell = row.cells.getOrNull(cursor.columnIndex) ?: return null
        val childLocations = RichDocumentTraversal.allBlocks(document).filter { location ->
            location.parentId == cursor.tableId ||
                    location.path.startsWith("${tableLocation.path}:row:")
        }
        val requested = cursor.blockId?.let { id ->
            childLocations.firstOrNull {
                it.id == id && belongsToCell(
                    it.path,
                    tableLocation.path,
                    cursor.rowIndex,
                    cursor.columnIndex
                )
            }
        }
        val content = requested ?: childLocations.firstOrNull {
            belongsToCell(it.path, tableLocation.path, cursor.rowIndex, cursor.columnIndex)
        }
        return ResolvedTableCell(
            tableId = cursor.tableId,
            rowIndex = cursor.rowIndex,
            columnIndex = cursor.columnIndex,
            cell = cell,
            contentBlock = content?.block,
            contentBlockId = content?.id
        )
    }

    fun validate(document: ParsedDocument, range: TableCellRange): Boolean {
        if (range.anchor.tableId != range.focus.tableId) return false
        return resolve(document, range.anchor) != null && resolve(document, range.focus) != null
    }

    private fun belongsToCell(path: String, tablePath: String, row: Int, column: Int): Boolean {
        val expected = "$tablePath:row:$row:cell:$column:"
        return path.startsWith(expected)
    }
}
