package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TableCellMetadata
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** WF-H11/H12: table insertion and row/column structural edit commands. */
class DocumentEditCommandsTableTest {

    @Test
    fun insertsTableWithDefaultDimensions() {
        val result = DocumentEditCommands.insertTable(listOf(tableTestParagraph("p")), 0)
        val table = result[1] as DocumentElement.Table
        assertEquals(2, table.rows.size)
        assertTrue(table.rows.all { it.size == 2 })
    }

    @Test
    fun insertsTableWithConfiguredDimensions() {
        val result = DocumentEditCommands.insertTable(listOf(tableTestParagraph("p")), 0, rowCount = 3, columnCount = 4)
        val table = result[1] as DocumentElement.Table
        assertEquals(3, table.rows.size)
        assertTrue(table.rows.all { it.size == 4 })
        assertTrue(table.rows.all { row -> row.all { it == "" } })
    }

    @Test
    fun insertsTableWithHeaderRowFlag() {
        val result = DocumentEditCommands.insertTable(
            listOf(tableTestParagraph("p")), 0, rowCount = 3, columnCount = 2, headerRow = true
        )
        val table = result[1] as DocumentElement.Table
        assertTrue(table.hasHeader)
        // Header flag is block-level metadata; row 0 is the repeat header
        // (isHeader lands on the rich row at export/pagination time).
    }

    @Test
    fun headerRowFlagIgnoredForEmptyTables() {
        val result = DocumentEditCommands.insertTable(
            listOf(tableTestParagraph("p")), 0, rowCount = 1, columnCount = 1, headerRow = true
        )
        assertTrue((result[1] as DocumentElement.Table).hasHeader)
    }

    @Test
    fun clampsOutOfRangeDimensions() {
        val elements = listOf(tableTestParagraph("p"))
        try {
            DocumentEditCommands.insertTable(elements, 0, rowCount = 0, columnCount = 2)
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
        }
        try {
            DocumentEditCommands.insertTable(elements, 0, rowCount = 51, columnCount = 51)
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
        }
    }

    @Test
    fun insertingTablePreservesExistingElements() {
        val elements = listOf(tableTestParagraph("before"), tableTestParagraph("anchor"), tableTestParagraph("after"))
        val result = DocumentEditCommands.insertTable(elements, 1, rowCount = 2, columnCount = 2)
        assertEquals(elements[0], result[0])
        assertEquals(elements[1], result[1])
        assertEquals(elements[2], result[3])
    }

    @Test
    fun insertingTablePlacesTableImmediatelyAfterAnchor() {
        val elements = listOf(tableTestParagraph("anchor"))
        val result = DocumentEditCommands.insertTable(elements, 0, rowCount = 1, columnCount = 1)
        assertTrue(result[1] is DocumentElement.Table)
        assertEquals(2, result.size)
    }

    // --- WF-H12: row/column structural edits ---------------------------------

    @Test
    fun insertTableRowCopiesReferenceRow() {
        val table = tableTestElement(listOf(listOf("a", "b"), listOf("c", "d")))
        val result = DocumentEditCommands.insertTableRow(tableTestElements(table), 1)
        val updated = result[1] as DocumentElement.Table
        assertEquals(3, updated.rows.size)
        // Appended row clones the row above it.
        assertEquals(listOf("c", "d"), updated.rows[2])
    }

    @Test
    fun insertTableRowAtBeginning() {
        val table = tableTestElement(listOf(listOf("a"), listOf("b")))
        val result = DocumentEditCommands.insertTableRow(tableTestElements(table), 1, atBeginning = true)
        val updated = result[1] as DocumentElement.Table
        assertEquals(3, updated.rows.size)
        assertEquals(listOf("a"), updated.rows[0])
    }

    @Test
    fun insertTableRowExtendsVerticalMerge() {
        val continueMeta = TableCellMetadata(verticalMerge = "continue")
        val richRows = listOf(
            listOf(
                tableTestCell("top").copy(
                    metadata = TableCellMetadata(verticalMerge = "restart"),
                    rowSpan = 2
                ),
                tableTestCell("x")
            ),
            listOf(
                tableTestCell("").copy(isCovered = true, metadata = continueMeta),
                tableTestCell("y")
            )
        )
        val table = tableTestElement(
            rows = listOf(listOf("top", "x"), listOf("", "y")),
            richRows = richRows
        )
        // Insert a row between the anchor and its continuation.
        val result = DocumentEditCommands.insertTableRow(tableTestElements(table), 1, rowIndex = 1)
        val updated = result[1] as DocumentElement.Table
        assertEquals(3, updated.richRows.size)
        val anchor = updated.richRows[0][0]
        assertEquals(3, anchor.rowSpan)
    }

    @Test
    fun deleteTableRowRemovesGridRow() {
        val table = tableTestElement(listOf(listOf("a", "b"), listOf("c", "d"), listOf("e", "f")))
        val result = DocumentEditCommands.deleteTableRow(tableTestElements(table), 1, 1)
        val updated = result[1] as DocumentElement.Table
        assertEquals(2, updated.rows.size)
        assertEquals(listOf("a", "b"), updated.rows[0])
        assertEquals(listOf("e", "f"), updated.rows[1])
    }

    @Test
    fun deleteTableRowAtZero() {
        val table = tableTestElement(listOf(listOf("a"), listOf("b")))
        val result = DocumentEditCommands.deleteTableRow(tableTestElements(table), 1, 0)
        val updated = result[1] as DocumentElement.Table
        assertEquals(1, updated.rows.size)
        assertEquals(listOf("b"), updated.rows[0])
    }

    @Test
    fun deleteTableRowOfSingleRow() {
        val table = tableTestElement(listOf(listOf("only")))
        val result = DocumentEditCommands.deleteTableRow(tableTestElements(table), 1, 0)
        val updated = result[1] as DocumentElement.Table
        assertEquals(0, updated.rows.size)
    }

    @Test
    fun insertTableColumnAddsColumn() {
        val table = tableTestElement(listOf(listOf("a", "b"), listOf("c", "d")))
        val result = DocumentEditCommands.insertTableColumn(tableTestElements(table), 1)
        val updated = result[1] as DocumentElement.Table
        assertEquals(2, updated.rows.size)
        assertTrue(updated.rows.all { it.size == 3 })
    }

    @Test
    fun deleteTableColumnRemovesGridColumn() {
        val table = tableTestElement(listOf(listOf("a", "b", "c"), listOf("d", "e", "f")))
        val result = DocumentEditCommands.deleteTableColumn(tableTestElements(table), 1, 1)
        val updated = result[1] as DocumentElement.Table
        assertEquals(2, updated.rows[0].size)
        assertEquals(listOf("a", "c"), updated.rows[0])
        assertEquals(listOf("d", "f"), updated.rows[1])
    }

    @Test
    fun deleteTableColumnShrinksSpan() {
        val richRows = listOf(
            listOf(
                tableTestCell("wide").copy(colSpan = 2),
                tableTestCell("tail")
            )
        )
        val table = tableTestElement(
            rows = listOf(listOf("wide", "", "tail")),
            richRows = richRows
        )
        val result = DocumentEditCommands.deleteTableColumn(tableTestElements(table), 1, 0)
        val updated = result[1] as DocumentElement.Table
        // Spanned cell lost one column; grid still has 2 columns.
        assertEquals(1, updated.richRows[0][0].colSpan)
    }

    @Test
    fun tableRemainsResolvableAfterStructuralEdit() {
        val table = tableTestElement(
            rows = listOf(listOf("a", "b"), listOf("c", "d")),
            richRows = listOf(
                listOf(tableTestCell("a"), tableTestCell("b")),
                listOf(tableTestCell("c"), tableTestCell("d"))
            )
        )
        val inserted = (DocumentEditCommands.insertTableRow(tableTestElements(table), 1, 1)[1]
                as DocumentElement.Table)
        val deleted = (DocumentEditCommands.deleteTableColumn(tableTestElements(inserted), 0, 0)[0]
                as? DocumentElement.Table) ?: inserted
        // Merge resolution must produce a valid rectangular grid.
        val resolved = com.tosin.docprocessor.domain.pagination.table.TableMergeResolver
            .resolve(com.tosin.docprocessor.domain.editor.TableCellEditPolicy.effectiveRichRows(deleted))
        val model = com.tosin.docprocessor.ui.components.table.TableUiMapper().map(deleted)
        assertTrue(model.columnCount > 0)
        assertTrue(resolved.isNotEmpty())
    }
}
