package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.TableAnchorKind
import com.tosin.docprocessor.domain.document.model.style.TablePosition
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.editor.DocumentEditCommands
import com.tosin.docprocessor.domain.editor.TableCellEditPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers

/**
 * Edits table structure and cell content.
 */
class TableCommands(
    private val session: EditorSession
) {
    /** Grid coordinates of the cell the user last interacted with, if any. */
    var activeTableCell: Pair<Int, Int>? = null
        private set

    fun setActiveTableCell(row: Int, col: Int) {
        activeTableCell = row to col
    }

    private fun activeTableIndex(): Int? {
        val cell = activeTableCell ?: return null
        val index = session.documentElements.indexOfFirst { it is DocumentElement.Table }
        return index.takeIf { it >= 0 && cell.first >= 0 }
    }

    private fun activeCellCoords(): Pair<Int, Int> = activeTableCell ?: (0 to 0)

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
        session.applyMutation(next, "insert table", refreshOutline = true)
    }

    fun insertTableRow(rowIndex: Int? = null, atBeginning: Boolean = false) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val cell = activeTableCell
        val at = rowIndex ?: cell?.first?.let { if (atBeginning) it else it + 1 }
        ?: if (atBeginning) 0 else Int.MAX_VALUE
        session.applyMutation(
            DocumentEditCommands.insertTableRow(session.documentElements, index, at, atBeginning),
            "insert table row",
            refreshOutline = true
        )
    }

    fun insertTableColumn(columnIndex: Int? = null, atBeginning: Boolean = false) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val cell = activeTableCell
        val at = columnIndex ?: cell?.second?.let { if (atBeginning) it else it + 1 }
        session.applyMutation(
            DocumentEditCommands.insertTableColumn(session.documentElements, index, at, atBeginning),
            "insert table column",
            refreshOutline = true
        )
    }

    fun deleteTableRow(rowIndex: Int? = null) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val row = rowIndex ?: activeTableCell?.first ?: return
        session.applyMutation(
            DocumentEditCommands.deleteTableRow(session.documentElements, index, row),
            "delete table row",
            refreshOutline = true
        )
    }

    fun deleteTableColumn(columnIndex: Int? = null) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val col = columnIndex ?: activeTableCell?.second ?: return
        session.applyMutation(
            DocumentEditCommands.deleteTableColumn(session.documentElements, index, col),
            "delete table column",
            refreshOutline = true
        )
    }

    fun mergeCellsHorizontally(row: Int? = null, col: Int? = null) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeTableCell ?: (row ?: 0) to (col ?: 0)
        session.applyMutation(
            DocumentEditCommands.mergeCellsHorizontally(session.documentElements, index, r, c),
            "merge cells horizontally",
            refreshOutline = true
        )
    }

    fun mergeCellsVertically(row: Int? = null, col: Int? = null) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeTableCell ?: (row ?: 0) to (col ?: 0)
        session.applyMutation(
            DocumentEditCommands.mergeCellsVertically(session.documentElements, index, r, c),
            "merge cells vertically",
            refreshOutline = true
        )
    }

    fun splitCell(row: Int? = null, col: Int? = null) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeTableCell ?: (row ?: 0) to (col ?: 0)
        session.applyMutation(
            DocumentEditCommands.splitCell(session.documentElements, index, r, c),
            "split cell",
            refreshOutline = true
        )
    }

    fun sortTable(columnIndex: Int, ascending: Boolean) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.applyMutation(
            DocumentEditCommands.sortTableRows(session.documentElements, index, columnIndex, ascending),
            "sort table rows",
            refreshOutline = true
        )
    }

    fun setTableCellAlignment(align: TextAlignment) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeCellCoords()
        session.applyMutation(
            DocumentEditCommands.setTableCellAlignment(session.documentElements, index, r, c, align),
            "set cell alignment",
            refreshOutline = true
        )
    }

    fun setTableCellVerticalAlign(align: VerticalCellAlign) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeCellCoords()
        session.applyMutation(
            DocumentEditCommands.setTableCellVerticalAlign(session.documentElements, index, r, c, align),
            "set cell vertical alignment",
            refreshOutline = true
        )
    }

    fun setTableCellTextWrap(nowrap: Boolean) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        val (r, c) = activeCellCoords()
        session.applyMutation(
            DocumentEditCommands.setTableCellTextWrap(session.documentElements, index, r, c, if (nowrap) "nowrap" else null),
            "set cell text wrap",
            refreshOutline = true
        )
    }

    fun setTableAlignment(align: TextAlignment) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.applyMutation(
            DocumentEditCommands.setTableAlignment(session.documentElements, index, align),
            "set table alignment",
            refreshOutline = true
        )
    }

    fun setTableAnchorKind(kind: TableAnchorKind) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.applyMutation(
            DocumentEditCommands.setTableAnchorKind(session.documentElements, index, kind),
            "set table anchor",
            refreshOutline = true
        )
    }

    fun setTableAnchorPosition(position: TablePosition) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.applyMutation(
            DocumentEditCommands.setTableAnchorPosition(session.documentElements, index, position),
            "set table position",
            refreshOutline = true
        )
    }

    fun setTableCaption(caption: String?) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.applyMutation(
            DocumentEditCommands.setTableCaption(session.documentElements, index, caption),
            "set table caption",
            refreshOutline = true
        )
    }

    fun setTableDescription(description: String?) {
        if (!session.canEditBlocks()) return
        val index = activeTableIndex() ?: return
        session.applyMutation(
            DocumentEditCommands.setTableDescription(session.documentElements, index, description),
            "set table description",
            refreshOutline = true
        )
    }

    fun updateTableCell(tableId: String, row: Int, col: Int, newContent: AnnotatedString) {
        if (!session.canEditBlocks()) return
        val index = session.documentElements.indexOfFirst { it.id == tableId }
        if (index < 0) return
        val table = session.documentElements[index] as? DocumentElement.Table ?: return
        val originalSpans = TableCellEditPolicy.spansForGridCell(table, row, col) ?: return
        val newSpans = AnnotatedStringMappers.toTextSpans(
            annotatedString = newContent,
            originalSpans = originalSpans.ifEmpty { listOf(TextSpan("")) }
        )
        val updated = TableCellEditPolicy.updateGridCellSpans(table, row, col, newSpans) ?: return
        if (updated == table) return
        session.applyMutation(
            session.documentElements.toMutableList().also { it[index] = updated },
            "edit table cell"
        )
    }
}
