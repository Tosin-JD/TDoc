package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TableCellMetadata
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.document.model.style.TableAnchorKind
import com.tosin.docprocessor.domain.document.model.style.TablePosition
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-H13/H15–H17: merge/split, sort, alignment/wrap and anchor commands. */
class TableStructurePolicyTest {

    // --- WF-H13: merge / split -------------------------------------------------

    @Test
    fun mergeHorizontallyCollapsesRun() {
        val table = tableTestElement(listOf(listOf("a", "b", "c")))
        val result = DocumentEditCommands.mergeCellsHorizontally(tableTestElements(table), 1, 0, 0)
        val updated = result[1] as DocumentElement.Table
        assertEquals(1, updated.rows[0].size)
        assertEquals("a", updated.rows[0][0])
        assertEquals(3, updated.richRows[0][0].colSpan)
    }

    @Test
    fun mergeVerticallyExtendsRowSpan() {
        val table = tableTestElement(listOf(listOf("top"), listOf("bot")))
        val result = DocumentEditCommands.mergeCellsVertically(tableTestElements(table), 1, 0, 0)
        val updated = result[1] as DocumentElement.Table
        assertEquals(2, updated.richRows[0][0].rowSpan)
        assertTrue(updated.richRows[1][0].isCovered)
    }

    @Test
    fun mergeOnCoveredCellIsNoop() {
        val richRows = listOf(
            listOf(
                tableTestCell("top").copy(
                    metadata = TableCellMetadata(verticalMerge = "restart"),
                    rowSpan = 2
                )
            ),
            listOf(
                tableTestCell("").copy(
                    isCovered = true,
                    metadata = TableCellMetadata(verticalMerge = "continue")
                )
            )
        )
        val table = tableTestElement(
            rows = listOf(listOf("top"), listOf("")),
            richRows = richRows
        )
        val before = tableTestElements(table)
        val result = DocumentEditCommands.mergeCellsVertically(before, 1, 1, 0)
        assertEquals(before, result)
    }

    @Test
    fun splitCellRestoresGrid() {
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
        val result = DocumentEditCommands.splitCell(tableTestElements(table), 1, 0, 0)
        val updated = result[1] as DocumentElement.Table
        assertEquals(3, updated.richRows[0].size)
        assertTrue(updated.richRows[0].all { it.colSpan == 1 })
        assertEquals("wide", updated.rows[0][0])
    }

    @Test
    fun splitOnSingleCellIsNoop() {
        val table = tableTestElement(listOf(listOf("a", "b")))
        val before = tableTestElements(table)
        val result = DocumentEditCommands.splitCell(before, 1, 0, 0)
        assertEquals(before, result)
    }

    // --- WF-H15: row sort -------------------------------------------------------

    @Test
    fun sortsAscendingAndDescendingNumbers() {
        val table = tableTestElement(listOf(listOf("3"), listOf("1"), listOf("2")))
        val asc = (DocumentEditCommands.sortTableRows(tableTestElements(table), 1, 0, true)[1]
                as DocumentElement.Table)
        assertEquals(listOf("1", "2", "3"), asc.rows.map { it[0] })
        val desc = (DocumentEditCommands.sortTableRows(tableTestElements(table), 1, 0, false)[1]
                as DocumentElement.Table)
        assertEquals(listOf("3", "2", "1"), desc.rows.map { it[0] })
    }

    @Test
    fun sortsAscendingTextCaseInsensitive() {
        val table = tableTestElement(listOf(listOf("banana"), listOf("Apple"), listOf("cherry")))
        val sorted = (DocumentEditCommands.sortTableRows(tableTestElements(table), 1, 0, true)[1]
                as DocumentElement.Table)
        assertEquals(listOf("Apple", "banana", "cherry"), sorted.rows.map { it[0] })
    }

    @Test
    fun sortIsStable() {
        val table = tableTestElement(listOf(listOf("b", "1"), listOf("a", "1"), listOf("c", "1")))
        val sorted = (DocumentEditCommands.sortTableRows(tableTestElements(table), 1, 1, true)[1]
                as DocumentElement.Table)
        assertEquals(listOf("b", "a", "c"), sorted.rows.map { it[0] })
    }

    @Test
    fun sortDoesNotChangeRowCount() {
        val table = tableTestElement(listOf(listOf("b"), listOf("a"), listOf("c")))
        val sorted = (DocumentEditCommands.sortTableRows(tableTestElements(table), 1, 0, true)[1]
                as DocumentElement.Table)
        assertEquals(3, sorted.rows.size)
    }

    @Test
    fun sortOnSingleRowReturnsSame() {
        val table = tableTestElement(listOf(listOf("only")))
        val before = tableTestElements(table)
        assertEquals(before, DocumentEditCommands.sortTableRows(before, 1, 0, true))
    }

    // --- WF-H16: alignment & text wrap ------------------------------------------

    @Test
    fun setTableCellAlignment() {
        val table = tableTestElement(
            rows = listOf(listOf("a", "b")),
            richRows = listOf(listOf(tableTestCell("a"), tableTestCell("b")))
        )
        val result = DocumentEditCommands.setTableCellAlignment(
            tableTestElements(table), 1, 0, 0, TextAlignment.CENTER
        )
        val updated = result[1] as DocumentElement.Table
        assertEquals(TextAlignment.CENTER, updated.richRows[0][0].horizontalAlignment)
        assertEquals(TextAlignment.START, updated.richRows[0][1].horizontalAlignment)
    }

    @Test
    fun setTableCellTextWrap() {
        val table = tableTestElement(listOf(listOf("a")))
        val result = DocumentEditCommands.setTableCellTextWrap(tableTestElements(table), 1, 0, 0, "nowrap")
        val updated = result[1] as DocumentElement.Table
        assertEquals("nowrap", updated.richRows[0][0].textWrap)
        val reset = DocumentEditCommands.setTableCellTextWrap(tableTestElements(updated), 1, 0, 0, null)
        assertEquals(null, (reset[1] as DocumentElement.Table).richRows[0][0].textWrap)
    }

    @Test
    fun commandsAreImmutable() {
        val table = tableTestElement(
            rows = listOf(listOf("a", "b")),
            richRows = listOf(listOf(tableTestCell("a"), tableTestCell("b")))
        )
        val before = tableTestElements(table)
        DocumentEditCommands.setTableCellAlignment(before, 1, 0, 0, TextAlignment.END)
        assertEquals(
            TextAlignment.START,
            (before[1] as DocumentElement.Table).richRows[0][0].horizontalAlignment
        )
    }

    // --- WF-H17: anchor / position -----------------------------------------------

    @Test
    fun setTableAnchorKind() {
        val table = tableTestWithPresentation()
        val result = DocumentEditCommands.setTableAnchorKind(
            tableTestElements(table), 1, TableAnchorKind.FLOAT_LEFT
        )
        val updated = result[1] as DocumentElement.Table
        assertEquals(TableAnchorKind.FLOAT_LEFT, updated.presentation?.anchor?.kind)
    }

    @Test
    fun setTableAnchorPosition() {
        val table = tableTestWithPresentation()
        val position = TablePosition(marginLeft = 24.0, marginTop = 12.0)
        val result = DocumentEditCommands.setTableAnchorPosition(tableTestElements(table), 1, position)
        val updated = result[1] as DocumentElement.Table
        assertEquals(24.0, updated.presentation?.anchor?.position?.marginLeft)
        assertEquals(12.0, updated.presentation?.anchor?.position?.marginTop)
    }

    @Test
    fun anchorDefaultsToInline() {
        assertEquals(
            TableAnchorKind.INLINE,
            com.tosin.docprocessor.domain.document.model.style.TableAnchor().kind
        )
    }
}
