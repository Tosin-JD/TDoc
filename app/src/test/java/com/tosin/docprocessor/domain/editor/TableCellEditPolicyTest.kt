package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TableCellMetadata
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-C23 table-cell editing policy coverage. */
class TableCellEditPolicyTest {

    private fun cell(text: String, colSpan: Int = 1, covered: Boolean = false) =
        RichTableCell(
            spans = listOf(TextSpan(text)),
            colSpan = colSpan,
            isCovered = covered
        )

    private fun table(
        rows: List<List<String>> = emptyList(),
        richRows: List<List<RichTableCell>> = emptyList()
    ) = DocumentElement.Table(rows = rows, richRows = richRows)

    // --- updateCellSpans (rich coordinates) ---

    @Test
    fun `updateCellSpans replaces spans and syncs plain rows`() {
        val t = table(
            rows = listOf(listOf("a", "b"), listOf("c", "d")),
            richRows = listOf(listOf(cell("a"), cell("b")), listOf(cell("c"), cell("d")))
        )
        val updated = TableCellEditPolicy.updateCellSpans(
            t, row = 0, col = 1, newSpans = listOf(TextSpan("B2", isBold = true))
        )
        assertNotNull(updated)
        assertEquals("B2", updated!!.richRows[0][1].spans[0].text)
        assertTrue(updated.richRows[0][1].spans[0].isBold)
        assertEquals("B2", updated.rows[0][1])
        // Untouched cells preserved.
        assertEquals("a", updated.richRows[0][0].spans[0].text)
        assertEquals("c", updated.rows[1][0])
    }

    @Test
    fun `updateCellSpans preserves merge metadata`() {
        val merged = cell("wide", colSpan = 2).copy(
            metadata = TableCellMetadata(gridSpan = 2, verticalMerge = "restart")
        )
        val t = table(
            rows = listOf(listOf("wide", "x")),
            richRows = listOf(listOf(merged, cell("x")))
        )
        val updated = TableCellEditPolicy.updateCellSpans(
            t, row = 0, col = 0, newSpans = listOf(TextSpan("new"))
        )!!
        val edited = updated.richRows[0][0]
        assertEquals(2, edited.colSpan)
        assertEquals("restart", edited.metadata.verticalMerge)
        assertEquals(2, edited.metadata.gridSpan)
    }

    @Test
    fun `covered and out-of-range cells are rejected`() {
        val t = table(
            rows = listOf(listOf("a", "b")),
            richRows = listOf(listOf(cell("a"), cell("", covered = true)))
        )
        assertNull(TableCellEditPolicy.updateCellSpans(t, 0, 1, listOf(TextSpan("x"))))
        assertNull(TableCellEditPolicy.updateCellSpans(t, 5, 0, listOf(TextSpan("x"))))
        assertNull(TableCellEditPolicy.updateCellSpans(t, 0, 9, listOf(TextSpan("x"))))
        assertFalse(TableCellEditPolicy.isEditableCell(t, 0, 1))
    }

    @Test
    fun `empty spans are accepted`() {
        val t = table(
            rows = listOf(listOf("a")),
            richRows = listOf(listOf(cell("a")))
        )
        val updated = TableCellEditPolicy.updateCellSpans(t, 0, 0, emptyList())
        assertNotNull(updated)
        assertEquals("", updated!!.rows[0][0])
        assertTrue(updated.richRows[0][0].spans.isEmpty())
    }

    // --- Grid coordinate mapping ---

    @Test
    fun `richCellIndex maps grid columns across spans`() {
        // Grid: [wide(2 cols)] [x] -> rich indices 0, 1 at grid columns 0, 2.
        val t = table(
            rows = listOf(listOf("wide", "wide", "x")),
            richRows = listOf(listOf(cell("wide", colSpan = 2), cell("x")))
        )
        assertEquals(0, TableCellEditPolicy.richCellIndex(t, 0, 0))
        assertNull(TableCellEditPolicy.richCellIndex(t, 0, 1)) // covered by span
        assertEquals(1, TableCellEditPolicy.richCellIndex(t, 0, 2))
        assertNull(TableCellEditPolicy.richCellIndex(t, 0, 3))
    }

    @Test
    fun `updateGridCellSpans edits through grid coordinates`() {
        val t = table(
            rows = listOf(listOf("wide", "wide", "x")),
            richRows = listOf(listOf(cell("wide", colSpan = 2), cell("x")))
        )
        val updated = TableCellEditPolicy.updateGridCellSpans(
            t, row = 0, gridColumn = 2, newSpans = listOf(TextSpan("X!"))
        )
        assertNotNull(updated)
        assertEquals("X!", updated!!.richRows[0][1].spans[0].text)
        // rows mirror is rebuilt from richRows when dimensions differ.
        assertTrue(updated.rows[0].contains("X!"))
        assertNull(TableCellEditPolicy.updateGridCellSpans(t, 0, 1, listOf(TextSpan("y"))))
    }

    // --- Plain-rows synthesis ---

    @Test
    fun `plain-only tables are editable via synthesized rich rows`() {
        val t = table(rows = listOf(listOf("a", "b"), listOf("c", "d")))
        assertTrue(TableCellEditPolicy.isEditableGridCell(t, 1, 1))
        val updated = TableCellEditPolicy.updateGridCellSpans(
            t, row = 1, gridColumn = 0, newSpans = listOf(TextSpan("C2"))
        )
        assertNotNull(updated)
        assertEquals("C2", updated!!.rows[1][0])
        assertEquals("C2", updated.richRows[1][0].spans[0].text)
        assertEquals("d", updated.rows[1][1])
    }

    @Test
    fun `spansForGridCell returns styled spans or null`() {
        val t = table(
            rows = listOf(listOf("a")),
            richRows = listOf(listOf(cell("a", covered = true)))
        )
        assertNull(TableCellEditPolicy.spansForGridCell(t, 0, 0))
        assertNull(TableCellEditPolicy.spansForGridCell(t, 9, 0))
    }
}
