package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId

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
            childLocations.firstOrNull { it.id == id && belongsToCell(it.path, tableLocation.path, cursor.rowIndex, cursor.columnIndex) }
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
