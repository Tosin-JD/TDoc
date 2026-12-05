package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** TODO10D D.3/D.5 — cell-scoped selection policy coverage. */
class TableCellSelectionPolicyTest {

    private fun cell(vararg spans: TextSpan) = RichTableCell(spans = spans.toList())

    private fun table(
        id: String = "t1",
        rows: List<List<String>> = emptyList(),
        richRows: List<List<RichTableCell>> = emptyList()
    ) = DocumentElement.Table(id = id, rows = rows, richRows = richRows)

    private fun cursor(row: Int, col: Int, offset: Int = 0, tableId: String = "t1") =
        TableCellCursor(StableNodeId(tableId), row, col, utf16Offset = offset)

    private fun range(
        anchorRow: Int, anchorCol: Int, anchorOff: Int,
        focusRow: Int, focusCol: Int, focusOff: Int,
        tableId: String = "t1"
    ) = TableCellRange(
        anchor = cursor(anchorRow, anchorCol, anchorOff, tableId),
        focus = cursor(focusRow, focusCol, focusOff, tableId)
    )

    private fun twoByTwo() = table(
        rows = listOf(listOf("a1", "b1"), listOf("a2", "b2")),
        richRows = listOf(
            listOf(cell(TextSpan("a1")), cell(TextSpan("b1"))),
            listOf(cell(TextSpan("a2")), cell(TextSpan("b2")))
        )
    )

    // --- editableGridCells ---

    @Test
    fun `editableGridCells lists grid cells in row-major order`() {
        assertEquals(
            listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1),
            TableCellEditPolicy.editableGridCells(twoByTwo())
        )
    }

    @Test
    fun `editableGridCells accounts for merge spans and covered cells`() {
        val t = table(
            rows = listOf(listOf("wide", "wide", "x")),
            richRows = listOf(
                listOf(
                    cell(TextSpan("wide")).copy(colSpan = 2),
                    cell(TextSpan("x"))
                )
            )
        )
        assertEquals(listOf(0 to 0, 0 to 2), TableCellEditPolicy.editableGridCells(t))
    }

    // --- serialize ---

    @Test
    fun `serialize collapsed range returns null`() {
        val t = twoByTwo()
        val r = range(0, 0, 1, 0, 0, 1)
        assertTrue(TableCellSelectionPolicy.isCollapsed(r))
        assertNull(TableCellSelectionPolicy.serialize(t, r))
    }

    @Test
    fun `serialize same-cell range slices styled spans`() {
        val t = table(
            rows = listOf(listOf("hello world")),
            richRows = listOf(
                listOf(
                    cell(
                        TextSpan("hello "),
                        TextSpan("world", isBold = true)
                    )
                )
            )
        )
        val payload = TableCellSelectionPolicy.serialize(t, range(0, 0, 6, 0, 0, 11))
        assertNotNull(payload)
        assertEquals("world", payload!!.plainText)
        assertEquals(1, payload.blocks.size)
        assertEquals(DocumentSelection.Kind.TABLE, payload.blocks[0].kind)
        assertTrue(payload.html.contains("<b>"))
    }

    @Test
    fun `serialize reversed same-cell range normalizes`() {
        val t = table(
            rows = listOf(listOf("abcdef")),
            richRows = listOf(listOf(cell(TextSpan("abcdef"))))
        )
        val payload = TableCellSelectionPolicy.serialize(t, range(0, 0, 4, 0, 0, 1))
        assertEquals("bcd", payload!!.plainText)
    }

    @Test
    fun `serialize multi-cell range joins row-major plain text`() {
        val t = twoByTwo()
        // From middle of (0,0) — offset beyond text clamps — through (1,0).
        val payload = TableCellSelectionPolicy.serialize(t, range(0, 0, 0, 1, 0, 2))
        assertNotNull(payload)
        // covered cells: (0,0),(0,1),(1,0); anchor cell full, focus cell "a2"[..2]="a2"
        assertEquals("a1\tb1\na2", payload!!.plainText)
        assertNull(payload.blocks[0].spans)
    }

    // --- delete ---

    @Test
    fun `delete same-cell range removes text and preserves outer spans`() {
        val t = table(
            rows = listOf(listOf("hello world")),
            richRows = listOf(
                listOf(
                    cell(
                        TextSpan("hello "),
                        TextSpan("world", isBold = true)
                    )
                )
            )
        )
        val updated = TableCellSelectionPolicy.delete(t, range(0, 0, 0, 0, 0, 6))
        assertNotNull(updated)
        val spans = updated!!.richRows[0][0].spans
        assertEquals("world", TextSpanPolicy.text(spans))
        assertTrue(spans.any { it.isBold })
        assertEquals("world", updated.rows[0][0])
    }

    @Test
    fun `delete multi-cell range clears covered cells`() {
        val t = twoByTwo()
        val updated = TableCellSelectionPolicy.delete(t, range(0, 0, 0, 1, 1, 2))
        assertNotNull(updated)
        assertEquals("", TextSpanPolicy.text(updated!!.richRows[0][0].spans))
        assertEquals("", TextSpanPolicy.text(updated.richRows[0][1].spans))
        assertEquals("", TextSpanPolicy.text(updated.richRows[1][1].spans))
    }

    @Test
    fun `delete collapsed or unknown table cells returns null`() {
        val t = twoByTwo()
        assertNull(TableCellSelectionPolicy.delete(t, range(0, 0, 1, 0, 0, 1)))
        // A range starting beyond the grid covers no cells.
        assertNull(
            TableCellSelectionPolicy.delete(t, range(5, 5, 0, 9, 9, 0))
        )
    }

    @Test
    fun `caretAfterDelete collapses to range start`() {
        val r = range(0, 1, 3, 1, 1, 2)
        val caret = TableCellSelectionPolicy.caretAfterDelete(r)
        assertEquals(0, caret.rowIndex)
        assertEquals(1, caret.columnIndex)
        assertEquals(3, caret.utf16Offset)
    }

    // --- coveredCells / tableFor ---

    @Test
    fun `coveredCells returns row-major editable cells in range`() {
        val t = twoByTwo()
        val cells = TableCellSelectionPolicy.coveredCells(t, range(0, 1, 0, 1, 0, 0))
        assertEquals(listOf(0 to 1, 1 to 0), cells.map { it.rowIndex to it.columnIndex })
    }

    @Test
    fun `tableFor resolves table id and index`() {
        val elements = listOf(
            DocumentElement.Paragraph(id = "p1", spans = listOf(TextSpan("x"))),
            twoByTwo()
        )
        val found = TableCellSelectionPolicy.tableFor(elements, "t1")
        assertNotNull(found)
        assertEquals(1, found!!.first)
        assertEquals("t1", found.second.id)
        assertNull(TableCellSelectionPolicy.tableFor(elements, "missing"))
    }

    // --- TableCellRange ordering ---

    @Test
    fun `TableCellRange normalized orders row-major`() {
        val r = range(1, 0, 0, 0, 1, 0)
        val n = r.normalized()
        assertEquals(0, n.anchor.rowIndex)
        assertEquals(1, n.anchor.columnIndex)
        assertEquals(1, n.focus.rowIndex)
        assertEquals(0, n.focus.columnIndex)
        assertFalse(n.contains(cursor(0, 0, 0)))
        assertTrue(n.contains(cursor(0, 1, 0)))
    }
}
