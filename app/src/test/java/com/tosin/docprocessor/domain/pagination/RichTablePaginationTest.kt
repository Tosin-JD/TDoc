package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.BlockNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T06/P4-T11: rich table fragmentation — repeated headers, cantSplit rows,
 * oversized row slicing, and stable row-index fragment mapping.
 */
class RichTablePaginationTest {

    private fun cell(text: String) = BlockNode.TableCell(
        blocks = listOf(BlockNode.Paragraph(listOf(com.tosin.docprocessor.domain.document.model.InlineNode.Text(text))))
    )

    private fun row(header: Boolean = false, cantSplit: Boolean = false) =
        BlockNode.TableRow(cells = listOf(cell("x")), isHeader = header, cantSplit = cantSplit)

    private fun table(rowCount: Int, headerRows: Int = 0): BlockNode.Table =
        BlockNode.Table(
            rows = List(rowCount) { index -> row(header = index < headerRows) }
        )

    @Test
    fun `short table produces a single fragment`() {
        val fragments = RichTablePaginationPolicy.paginate(
            table = table(rowCount = 3),
            rowHeightsPt = List(3) { 10f },
            pageHeightPt = 100f
        )
        assertEquals(1, fragments.size)
        assertEquals(3, fragments[0].rows.size)
        assertEquals(0, fragments[0].repeatedHeaderRows)
    }

    @Test
    fun `header rows repeat on every fragment`() {
        // 2 header rows (10pt each) + 5 body rows (10pt), page 35pt.
        // usable body space = 15pt per fragment.
        val fragments = RichTablePaginationPolicy.paginate(
            table = table(rowCount = 7, headerRows = 2),
            rowHeightsPt = List(7) { 10f },
            pageHeightPt = 35f
        )
        assertTrue(fragments.size >= 3)
        fragments.forEach { fragment ->
            assertEquals(2, fragment.repeatedHeaderRows)
        }
        // Every body row is fully covered across fragments.
        val covered = fragments.flatMap { it.rows }
            .filter { !it.isContinuation }
            .map { it.rowIndex }.toSet()
        assertEquals(setOf(2, 3, 4, 5, 6), covered)
        // Slice heights per row sum to the row height.
        (2..6).forEach { rowIndex ->
            val total = fragments.flatMap { it.rows }
                .filter { it.rowIndex == rowIndex }
                .sumOf { it.heightPt.toDouble() }
            assertEquals(10.0, total, 0.001)
        }
    }

    @Test
    fun `cantSplit row moves whole to next fragment`() {
        // rows: r0=10, r1=10(cantSplit), r2=5; page 15.
        // frag0 fits only r0 (r1 can't split and doesn't fit remaining 5);
        // frag1 fits r1 + r2 whole.
        val t = BlockNode.Table(
            rows = listOf(row(), row(cantSplit = true), row())
        )
        val fragments = RichTablePaginationPolicy.paginate(
            table = t,
            rowHeightsPt = listOf(10f, 10f, 5f),
            pageHeightPt = 15f
        )
        assertEquals(2, fragments.size)
        assertEquals(listOf(0), fragments[0].rows.map { it.rowIndex })
        assertEquals(listOf(1, 2), fragments[1].rows.map { it.rowIndex })
        fragments.forEach { f -> assertTrue(f.rows.all { !it.isContinuation && !it.isContinued }) }
    }

    @Test
    fun `oversized splittable row slices across fragments`() {
        val t = BlockNode.Table(rows = listOf(row()))
        val fragments = RichTablePaginationPolicy.paginate(
            table = t,
            rowHeightsPt = listOf(25f),
            pageHeightPt = 10f
        )
        assertEquals(3, fragments.size)
        // 10 + 10 + 5
        assertEquals(listOf(10f, 10f, 5f), fragments.map { it.rows.single().heightPt })
        assertTrue(!fragments[0].rows.single().isContinuation)
        assertTrue(fragments[1].rows.single().isContinuation)
        assertTrue(fragments[2].rows.single().isContinuation)
    }

    @Test
    fun `oversized cantSplit row occupies its own fragment`() {
        val t = BlockNode.Table(rows = listOf(row(cantSplit = true)))
        val fragments = RichTablePaginationPolicy.paginate(
            table = t,
            rowHeightsPt = listOf(30f),
            pageHeightPt = 10f
        )
        assertEquals(1, fragments.size)
        assertEquals(30f, fragments[0].rows.single().heightPt)
    }

    @Test
    fun `fragment lookup maps rows to fragments`() {
        val fragments = RichTablePaginationPolicy.paginate(
            table = table(rowCount = 6, headerRows = 1),
            rowHeightsPt = List(6) { 10f },
            pageHeightPt = 25f
        )
        assertTrue(fragments.size > 1)
        val row4 = fragments.firstOrNull { f -> f.rows.any { it.rowIndex == 4 } }
        assertTrue(row4 != null)
        assertEquals(row4!!.fragmentIndex, RichTablePaginationPolicy.fragmentIndexForRow(fragments, 4))
    }

    @Test
    fun `empty table yields no fragments`() {
        assertTrue(
            RichTablePaginationPolicy.paginate(
                table = BlockNode.Table(rows = emptyList()),
                pageHeightPt = 100f
            ).isEmpty()
        )
    }
}
