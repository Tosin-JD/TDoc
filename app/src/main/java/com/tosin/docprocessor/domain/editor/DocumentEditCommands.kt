package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Pure block/table editing commands. Every command returns a NEW element list;
 * callers decide whether the result is applied (read-only/preview guards live in
 * the ViewModel). Indices refer to positions in the full `documentElements` list.
 */
object DocumentEditCommands {

    /**
     * Inserts an empty editable table after [afterIndex] (WF-H11). Dimensions
     * are clamped to [MIN_TABLE_SIZE]..[MAX_TABLE_SIZE]; out-of-range values
     * fail loudly so callers cannot silently create degenerate grids.
     */
    fun insertTable(
        elements: List<DocumentElement>,
        afterIndex: Int,
        rowCount: Int = 2,
        columnCount: Int = 2,
        headerRow: Boolean = false
    ): List<DocumentElement> {
        require(rowCount in MIN_TABLE_SIZE..MAX_TABLE_SIZE) {
            "rowCount must be in $MIN_TABLE_SIZE..$MAX_TABLE_SIZE, was $rowCount"
        }
        require(columnCount in MIN_TABLE_SIZE..MAX_TABLE_SIZE) {
            "columnCount must be in $MIN_TABLE_SIZE..$MAX_TABLE_SIZE, was $columnCount"
        }
        return insert(
            elements, afterIndex,
            DocumentElement.Table(
                rows = List(rowCount) { List(columnCount) { "" } },
                hasHeader = headerRow && rowCount > 0
            )
        )
    }

    fun moveBlock(elements: List<DocumentElement>, fromIndex: Int, toIndex: Int): List<DocumentElement> {
        if (fromIndex !in elements.indices || toIndex !in elements.indices || fromIndex == toIndex) {
            return elements
        }
        return elements.toMutableList().also { list ->
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
        }
    }

    // --- Table structure edits (WF-H12) -------------------------------------
    // [tableIndex] indexes [elements]; [rowIndex]/[columnIndex] are grid
    // coordinates. Null row/column indices append/prepend via [atBeginning].

    fun insertTableRow(
        elements: List<DocumentElement>,
        tableIndex: Int,
        rowIndex: Int? = null,
        atBeginning: Boolean = false
    ): List<DocumentElement> = updateTable(elements, tableIndex) { table ->
        val rich = com.tosin.docprocessor.domain.editor.TableCellEditPolicy
            .effectiveRichRows(table)
        val at = rowIndex ?: if (atBeginning) 0 else rich.size
        TableStructureEditPolicy.insertRow(table, at)
    }

    fun insertTableColumn(
        elements: List<DocumentElement>,
        tableIndex: Int,
        columnIndex: Int? = null,
        atBeginning: Boolean = false
    ): List<DocumentElement> = updateTable(elements, tableIndex) { table ->
        val rich = com.tosin.docprocessor.domain.editor.TableCellEditPolicy
            .effectiveRichRows(table)
        val count = rich.maxOfOrNull { row ->
            var c = 0; row.forEach { c += it.colSpan.coerceAtLeast(1) }; c
        } ?: 0
        val at = columnIndex ?: if (atBeginning) 0 else count
        TableStructureEditPolicy.insertColumn(table, at)
    }

    fun deleteTableRow(elements: List<DocumentElement>, tableIndex: Int, rowIndex: Int): List<DocumentElement> =
        updateTable(elements, tableIndex) { TableStructureEditPolicy.deleteRow(it, rowIndex) }

    fun deleteTableColumn(elements: List<DocumentElement>, tableIndex: Int, columnIndex: Int): List<DocumentElement> =
        updateTable(elements, tableIndex) { TableStructureEditPolicy.deleteColumn(it, columnIndex) }

    // --- Merge / split (WF-H13) ------------------------------------------------

    fun mergeCellsHorizontally(
        elements: List<DocumentElement>,
        tableIndex: Int,
        row: Int,
        col: Int
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.mergeHorizontally(it, row, col)
    }

    fun mergeCellsVertically(
        elements: List<DocumentElement>,
        tableIndex: Int,
        row: Int,
        col: Int
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.mergeVertically(it, row, col)
    }

    fun splitCell(
        elements: List<DocumentElement>,
        tableIndex: Int,
        row: Int,
        col: Int
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.splitCell(it, row, col)
    }

    /** Stable row sort by grid column (WF-H15). */
    fun sortTableRows(
        elements: List<DocumentElement>,
        tableIndex: Int,
        columnIndex: Int,
        ascending: Boolean
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.sortRows(it, columnIndex, ascending)
    }

    // --- Cell / table alignment & wrap (WF-H16) ---------------------------------

    fun setTableCellAlignment(
        elements: List<DocumentElement>,
        tableIndex: Int,
        row: Int,
        col: Int,
        align: com.tosin.docprocessor.domain.document.model.style.TextAlignment
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.setCellHorizontalAlign(it, row, col, align)
    }

    fun setTableCellVerticalAlign(
        elements: List<DocumentElement>,
        tableIndex: Int,
        row: Int,
        col: Int,
        align: com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.setCellVerticalAlign(it, row, col, align)
    }

    fun setTableCellTextWrap(
        elements: List<DocumentElement>,
        tableIndex: Int,
        row: Int,
        col: Int,
        wrap: String?
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.setCellTextWrap(it, row, col, wrap)
    }

    fun setTableAlignment(
        elements: List<DocumentElement>,
        tableIndex: Int,
        align: com.tosin.docprocessor.domain.document.model.style.TextAlignment
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.setTableAlignment(it, align)
    }

    // --- Anchor / position (WF-H17) ---------------------------------------------

    fun setTableAnchorKind(
        elements: List<DocumentElement>,
        tableIndex: Int,
        kind: com.tosin.docprocessor.domain.document.model.style.TableAnchorKind
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.setAnchorKind(it, kind)
    }

    fun setTableAnchorPosition(
        elements: List<DocumentElement>,
        tableIndex: Int,
        position: com.tosin.docprocessor.domain.document.model.style.TablePosition
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.setAnchorPosition(it, position)
    }

    // --- Caption / description (WF-H18) ------------------------------------------

    fun setTableCaption(
        elements: List<DocumentElement>,
        tableIndex: Int,
        caption: String?
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.setCaption(it, caption)
    }

    fun setTableDescription(
        elements: List<DocumentElement>,
        tableIndex: Int,
        description: String?
    ): List<DocumentElement> = updateTable(elements, tableIndex) {
        TableStructureEditPolicy.setDescription(it, description)
    }

    private fun updateTable(
        elements: List<DocumentElement>,
        tableIndex: Int,
        transform: (DocumentElement.Table) -> DocumentElement.Table?
    ): List<DocumentElement> {
        val table = elements.getOrNull(tableIndex) as? DocumentElement.Table ?: return elements
        val updated = transform(table) ?: return elements
        return elements.toMutableList().also { it[tableIndex] = updated }
    }

    private fun insert(
        elements: List<DocumentElement>,
        afterIndex: Int,
        element: DocumentElement
    ): List<DocumentElement> {
        val position = (afterIndex + 1).coerceIn(0, elements.size)
        return elements.toMutableList().also { it.add(position, element) }
    }

    private const val MIN_TABLE_SIZE = 1
    private const val MAX_TABLE_SIZE = 50
}
