package com.tosin.docprocessor.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.style.TableAnchorKind
import com.tosin.docprocessor.domain.document.model.style.TablePosition
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.editor.DocumentEditCommands
import com.tosin.docprocessor.domain.editor.DocumentEditResult
import com.tosin.docprocessor.domain.editor.DocumentOperation
import com.tosin.docprocessor.domain.editor.DocumentTransaction
import com.tosin.docprocessor.domain.editor.MergeRichTableCells
import com.tosin.docprocessor.domain.editor.SetRichTableRowHeader
import com.tosin.docprocessor.domain.editor.SplitRichTableCell
import com.tosin.docprocessor.domain.editor.TableCellEditPolicy
import com.tosin.docprocessor.domain.editor.TransactionId
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers

/**
 * Edits table structure and cell content.
 *
 * Structural operations (merge/split/header) go through the rich transaction
 * engine (P4-T11) so cell content, spans and grid positions are preserved in
 * the authority document; the flat projection is only the derived view. Every
 * operation falls back to the legacy flat command when the rich block cannot be
 * resolved, so a projected/preview table remains editable.
 */
class TableCommands(
    private val session: EditorSession
) {
    /**
     * Grid coordinates of the cell the user last interacted with, if any.
     * TODO10D D.3: Compose state (was a plain var) so activating an
     * *unchanged* cell still recomposes the table editor and toolbar.
     */
    var activeTableCell: Pair<Int, Int>? by mutableStateOf(null)
        private set

    /** Id of the [DocumentElement.Table] owning [activeTableCell], if known. */
    var activeTableId: String? by mutableStateOf(null)
        private set

    fun setActiveTableCell(row: Int, col: Int, tableId: String? = null) {
        activeTableCell = row to col
        if (tableId != null) activeTableId = tableId
    }

    private fun activeTableIndex(): Int? {
        val cell = activeTableCell ?: return null
        val byId = activeTableId?.let { id ->
            session.documentElements.indexOfFirst { it.id == id }
        } ?: -1
        val index = if (byId >= 0) {
            byId
        } else {
            session.documentElements.indexOfFirst { it is DocumentElement.Table }
        }
        return index.takeIf { it >= 0 && cell.first >= 0 }
    }

    private fun activeCellCoords(): Pair<Int, Int> = activeTableCell ?: (0 to 0)

    /**
     * Applies [operation] to the rich authority when the owning table resolves
     * to a rich block; returns false when the caller must use the flat command.
     */
    private fun commitRichTableOperation(label: String, operation: DocumentOperation): Boolean {
        val range = session.richSelectionRange()
        val transaction = DocumentTransaction(
            id = TransactionId("table:$label:${System.nanoTime()}"),
            revisionBefore = session.richDocumentStore.revision,
            operations = listOf(operation),
            selectionBefore = range,
            selectionAfter = range,
            label = label
        )
        return session.commitRichTransaction(transaction) is DocumentEditResult.Success
    }

    /** Resolves the rich block id of the projected table with [tableId]. */
    private fun richTableId(tableId: String): StableNodeId? =
        com.tosin.docprocessor.domain.editor.RichDocumentTraversal
            .allBlocks(session.richDocumentStore.document)
            .firstOrNull {
                it.id.value == tableId &&
                        it.block is com.tosin.docprocessor.domain.document.model.BlockNode.Table
            }
            ?.id

    /**
     * Guards the rich path: the projected table id must resolve to a rich
     * table *and* the edit must be expressible there (e.g. a horizontal merge
     * needs a cell to its right). Otherwise the flat command stays authoritative.
     */
    private fun richTableFor(
        index: Int,
        canApply: (DocumentElement.Table) -> Boolean
    ): Pair<DocumentElement.Table, StableNodeId>? {
        val table = session.documentElements.getOrNull(index) as? DocumentElement.Table
            ?: return null
        if (!canApply(table)) return null
        val richId = richTableId(table.id) ?: return null
        return table to richId
    }

    /** Inserts a new editable table at the active selection / caret (WF-H11). */
    fun insertTable(rowCount: Int = 2, columnCount: Int = 2, headerRow: Boolean = false) {
        if (!session.canEditBlocks()) return
        val elementId = session.uiState.value.activeSelection?.elementId
            ?: session.uiState.value.activeEditingElementId
            ?: return
        val index = session.documentElements.indexOfFirst { it.id == elementId }
        if (index < 0) return
        val next = DocumentEditCommands.insertTable(
            elements = session.documentElements,
            afterIndex = index,
            rowCount = rowCount,
            columnCount = columnCount,
            headerRow = headerRow
        )
        session.commitProjectedTransform("insert table", next, refreshOutline = true)
    }

    fun insertTableRow(rowIndex: Int? = null, atBeginning: Boolean = false) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val cell = activeTableCell
        val at = rowIndex ?: cell?.first?.let { if (atBeginning) it else it + 1 }
        ?: if (atBeginning) 0 else Int.MAX_VALUE
        session.commitProjectedTransform(
            "insert table row",
            DocumentEditCommands.insertTableRow(session.documentElements, index, at, atBeginning),
            refreshOutline = true
        )
    }

    fun insertTableColumn(columnIndex: Int? = null, atBeginning: Boolean = false) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val cell = activeTableCell
        val at = columnIndex ?: cell?.second?.let { if (atBeginning) it else it + 1 }
        session.commitProjectedTransform(
            "insert table column",
            DocumentEditCommands.insertTableColumn(session.documentElements, index, at, atBeginning),
            refreshOutline = true
        )
    }

    fun deleteTableRow(rowIndex: Int? = null) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val row = rowIndex ?: activeTableCell?.first ?: return
        session.commitProjectedTransform(
            "delete table row",
            DocumentEditCommands.deleteTableRow(session.documentElements, index, row),
            refreshOutline = true
        )
    }

    fun deleteTableColumn(columnIndex: Int? = null) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val col = columnIndex ?: activeTableCell?.second ?: return
        session.commitProjectedTransform(
            "delete table column",
            DocumentEditCommands.deleteTableColumn(session.documentElements, index, col),
            refreshOutline = true
        )
    }

    fun mergeCellsHorizontally(row: Int? = null, col: Int? = null) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeTableCell ?: (row ?: 0) to (col ?: 0)
        val rich = richTableFor(index) { table ->
            c + 1 < (table.rows.getOrNull(r)?.size ?: 0) && r < table.rows.size
        }
        if (rich != null && commitRichTableOperation(
                "merge cells horizontally",
                MergeRichTableCells(rich.second, r, c, r, c + 1)
            )
        ) return
        session.commitProjectedTransform(
            "merge cells horizontally",
            DocumentEditCommands.mergeCellsHorizontally(session.documentElements, index, r, c),
            refreshOutline = true
        )
    }

    fun mergeCellsVertically(row: Int? = null, col: Int? = null) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeTableCell ?: (row ?: 0) to (col ?: 0)
        val rich = richTableFor(index) { table -> r + 1 < table.rows.size }
        if (rich != null && commitRichTableOperation(
                "merge cells vertically",
                MergeRichTableCells(rich.second, r, c, r + 1, c)
            )
        ) return
        session.commitProjectedTransform(
            "merge cells vertically",
            DocumentEditCommands.mergeCellsVertically(session.documentElements, index, r, c),
            refreshOutline = true
        )
    }

    fun splitCell(row: Int? = null, col: Int? = null) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeTableCell ?: (row ?: 0) to (col ?: 0)
        val rich = richTableFor(index) { true }
        if (rich != null &&
            commitRichTableOperation("split cell", SplitRichTableCell(rich.second, r, c))
        ) return
        session.commitProjectedTransform(
            "split cell",
            DocumentEditCommands.splitCell(session.documentElements, index, r, c),
            refreshOutline = true
        )
    }

    /** Repeats (or stops repeating) [rowIndex] as a header row on every page. */
    fun setTableRowHeader(rowIndex: Int? = null, isHeader: Boolean = true) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val row = rowIndex ?: activeTableCell?.first ?: 0
        val rich = richTableFor(index) { table -> row < table.rows.size }
        if (rich != null && commitRichTableOperation(
                "table header row",
                SetRichTableRowHeader(rich.second, row, isHeader)
            )
        ) return

        // Flat fallback: `w:tblHeader` is a contiguous leading run, so the flag
        // is expressed as hasHeader/repeatHeaderRows on the projected table.
        val table = session.documentElements[index] as DocumentElement.Table
        val updated = if (isHeader) {
            table.copy(hasHeader = true, repeatHeaderRows = row + 1)
        } else {
            table.copy(hasHeader = false, repeatHeaderRows = 0)
        }
        session.commitProjectedTransform(
            "table header row",
            session.documentElements.toMutableList().also { it[index] = updated },
            refreshOutline = true
        )
    }

    fun sortTable(columnIndex: Int, ascending: Boolean) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.commitProjectedTransform(
            "sort table rows",
            DocumentEditCommands.sortTableRows(session.documentElements, index, columnIndex, ascending),
            refreshOutline = true
        )
    }

    fun setTableCellAlignment(align: TextAlignment) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeCellCoords()
        session.commitProjectedTransform(
            "set cell alignment",
            DocumentEditCommands.setTableCellAlignment(session.documentElements, index, r, c, align),
            refreshOutline = true
        )
    }

    fun setTableCellVerticalAlign(align: VerticalCellAlign) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeCellCoords()
        session.commitProjectedTransform(
            "set cell vertical alignment",
            DocumentEditCommands.setTableCellVerticalAlign(session.documentElements, index, r, c, align),
            refreshOutline = true
        )
    }

    fun setTableCellTextWrap(nowrap: Boolean) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeCellCoords()
        session.commitProjectedTransform(
            "set cell text wrap",
            DocumentEditCommands.setTableCellTextWrap(
                session.documentElements,
                index,
                r,
                c,
                if (nowrap) "nowrap" else null
            ),
            refreshOutline = true
        )
    }

    fun setTableAlignment(align: TextAlignment) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.commitProjectedTransform(
            "set table alignment",
            DocumentEditCommands.setTableAlignment(session.documentElements, index, align),
            refreshOutline = true
        )
    }

    fun setTableAnchorKind(kind: TableAnchorKind) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.commitProjectedTransform(
            "set table anchor",
            DocumentEditCommands.setTableAnchorKind(session.documentElements, index, kind),
            refreshOutline = true
        )
    }

    fun setTableAnchorPosition(position: TablePosition) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.commitProjectedTransform(
            "set table position",
            DocumentEditCommands.setTableAnchorPosition(session.documentElements, index, position),
            refreshOutline = true
        )
    }

    fun setTableCaption(caption: String?) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.commitProjectedTransform(
            "set table caption",
            DocumentEditCommands.setTableCaption(session.documentElements, index, caption),
            refreshOutline = true
        )
    }

    fun setTableDescription(description: String?) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.commitProjectedTransform(
            "set table description",
            DocumentEditCommands.setTableDescription(session.documentElements, index, description),
            refreshOutline = true
        )
    }

    /**
     * Moves the active cell by a grid step (Tab/Shift-Tab, arrow-out at a cell
     * edge). Clamps inside the table so the caret never leaves it silently.
     */
    fun moveActiveTableCell(rowDelta: Int, columnDelta: Int): Boolean {
        val current = activeTableCell ?: return false
        val index = activeTableIndex() ?: return false
        val table = session.documentElements[index] as? DocumentElement.Table ?: return false
        val row = (current.first + rowDelta).coerceIn(0, table.rows.size - 1)
        val columnCount = table.rows.getOrNull(row)?.size ?: return false
        if (columnCount == 0) return false
        var column = current.second + columnDelta
        if (columnDelta > 0 && column >= columnCount) {
            // Wrap forward to the next row (Tab behaviour).
            if (row + 1 > table.rows.lastIndex) return false
            activeTableCell = (row + 1) to 0
            return true
        }
        if (columnDelta < 0 && column < 0) {
            if (row - 1 < 0) return false
            val previousColumns = table.rows[row - 1].size
            activeTableCell = (row - 1) to (previousColumns - 1).coerceAtLeast(0)
            return true
        }
        column = column.coerceIn(0, columnCount - 1)
        if (row == current.first && column == current.second) return false
        activeTableCell = row to column
        return true
    }

    /** Clears the active cell (e.g. after leaving the table). */
    fun clearActiveTableCell() {
        activeTableCell = null
        activeTableId = null
    }

    /**
     * Commits edited cell content (TODO10D D.4).
     *
     * [newContent] is treated as an input event, not a style source —
     * [AnnotatedStringMappers.toTextSpans] diffs its plain text against the
     * cell's visible span projection, preserves untouched runs verbatim and
     * lets inserted text inherit the caret run's style plus any armed
     * collapsed-caret format ([EditorSession.pendingCharacterFormat]).
     * Cell surfaces always render hidden runs (matching `CellText`), so the
     * default `showHiddenText = true` keeps field offsets aligned.
     *
     * @param caretOffset field-coordinate caret/selection end; disambiguates
     *   repeated characters in the diff.
     * @param isComposing IME composition update — never consumes the pending
     *   collapsed-caret format (mirrors `TextEdits.updateParagraph`).
     */
    fun updateTableCell(
        tableId: String,
        row: Int,
        col: Int,
        newContent: AnnotatedString,
        caretOffset: Int? = null,
        isComposing: Boolean = false,
        showHiddenText: Boolean = true
    ) {
        if (!session.canEditBlocks()) return
        val index = session.documentElements.indexOfFirst { it.id == tableId }
        if (index < 0) return
        val table = session.documentElements[index] as? DocumentElement.Table ?: return
        val originalSpans = TableCellEditPolicy.spansForGridCell(table, row, col) ?: return
        val newSpans = AnnotatedStringMappers.toTextSpans(
            annotatedString = newContent,
            originalSpans = originalSpans.ifEmpty { listOf(TextSpan("")) },
            caretOffset = caretOffset,
            pendingPatch = session.pendingCharacterFormat,
            pendingClearFormatting = session.pendingClearFormatting,
            showHiddenText = showHiddenText
        )
        val updated = TableCellEditPolicy.updateGridCellSpans(table, row, col, newSpans) ?: return
        if (updated != table) {
            // Per-cell coalescing key: consecutive edits inside one cell merge
            // into a single undo step while edits in other cells stay separate
            // (TODO10A A.6).
            session.commitProjectedTransform(
                "edit table cell",
                session.documentElements.toMutableList().also { it[index] = updated },
                coalesceKey = "cell:$tableId:$row:$col"
            )
        }
        if (!isComposing) session.clearPendingCharacterFormat()
    }
}
