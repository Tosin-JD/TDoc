package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.domain.document.model.style.TableAnchorKind
import com.tosin.docprocessor.domain.document.model.style.TablePosition
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Cell/table alignment, wrapping, anchoring and caption edits (WF-H16..H18).
 *
 * Cell edits go through the shared grid lookup and rebuild plain rows from the
 * rich grid; table-level edits update the resolved presentation DTO.
 */
internal object TablePresentationEditPolicy {

    /** Updates one rich cell's style fields; rebuilds plain rows. */
    private fun updateCell(
        table: DocumentElement.Table,
        row: Int,
        col: Int,
        transform: (RichTableCell) -> RichTableCell
    ): DocumentElement.Table? {
        val rich = TableCellEditPolicy.effectiveRichRows(table).toMutableList()
        val rowCells = rich.getOrNull(row) ?: return null
        val index = TableStructureEditPolicy.cellIndexAtColumn(rowCells, col) ?: return null
        if (TableStructureEditPolicy.gridStarts(rowCells)[index] != col) return null
        val cell = rowCells[index]
        if (cell.isCovered) return null
        rich[row] = rowCells.toMutableList().also { it[index] = transform(cell) }
        return TableStructureEditPolicy.rebuildPlain(table, rich)
    }

    /** Sets the horizontal alignment of one cell. */
    fun setCellHorizontalAlign(
        table: DocumentElement.Table,
        row: Int,
        col: Int,
        align: TextAlignment
    ): DocumentElement.Table? = updateCell(table, row, col) { it.copy(horizontalAlignment = align) }

    /** Sets the vertical alignment of one cell. */
    fun setCellVerticalAlign(
        table: DocumentElement.Table,
        row: Int,
        col: Int,
        align: VerticalCellAlign
    ): DocumentElement.Table? = updateCell(table, row, col) { it.copy(verticalAlignment = align) }

    /** wrap: "nowrap" disables wrapping; null restores auto behaviour. */
    fun setCellTextWrap(
        table: DocumentElement.Table,
        row: Int,
        col: Int,
        wrap: String?
    ): DocumentElement.Table? = updateCell(table, row, col) { it.copy(textWrap = wrap) }

    /** Table-level alignment via the resolved presentation (WF-H16). */
    fun setTableAlignment(
        table: DocumentElement.Table,
        align: TextAlignment
    ): DocumentElement.Table? {
        val presentation = table.presentation ?: return null
        return table.copy(presentation = presentation.copy(alignment = align))
    }

    /** Changes the table's inline/floating anchor kind (WF-H17). */
    fun setAnchorKind(
        table: DocumentElement.Table,
        kind: TableAnchorKind
    ): DocumentElement.Table? {
        val presentation = table.presentation ?: return null
        val anchor = presentation.anchor.copy(kind = kind)
        return table.copy(presentation = presentation.copy(anchor = anchor))
    }

    /** Changes the floating table's position (WF-H17). */
    fun setAnchorPosition(
        table: DocumentElement.Table,
        position: TablePosition
    ): DocumentElement.Table? {
        val presentation = table.presentation ?: return null
        return table.copy(
            presentation = presentation.copy(anchor = presentation.anchor.copy(position = position))
        )
    }

    /** Sets or clears the table caption (WF-H18). */
    fun setCaption(table: DocumentElement.Table, caption: String?): DocumentElement.Table? {
        val presentation = table.presentation ?: return null
        if (presentation.caption == caption) return table
        return table.copy(presentation = presentation.copy(caption = caption))
    }

    /** Sets or clears the table description (WF-H18). */
    fun setDescription(table: DocumentElement.Table, description: String?): DocumentElement.Table? {
        val presentation = table.presentation ?: return null
        if (presentation.description == description) return table
        return table.copy(presentation = presentation.copy(description = description))
    }
}
