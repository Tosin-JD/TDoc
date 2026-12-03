package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.layout.LayoutDependencyGraph
import com.tosin.docprocessor.domain.layout.RichLayoutScope
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.TableRenderLayout
import com.tosin.docprocessor.domain.model.layout.TableRowLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T05/P4-T06: the live paginator must share the rich policies' breakpoint
 * algebra. These tests exercise the bridge directly (no Android measurement).
 */
class RichFlowBridgeTest {

    private fun table(
        rowCount: Int,
        headerRows: Int = 0,
        cantSplit: Set<Int> = emptySet(),
        heights: List<Float> = emptyList()
    ) = DocumentElement.Table(
        id = "table-1",
        rows = List(rowCount) { index -> listOf("row$index") },
        hasHeader = headerRows > 0,
        rowHeightsPt = heights.ifEmpty { List(rowCount) { 10f } },
        rowCantSplit = List(rowCount) { it in cantSplit }
    )

    private fun layout(rowCount: Int, heightPt: Float = 10f) = TableRenderLayout(
        columnCount = 1,
        rowLayouts = List(rowCount) {
            TableRowLayout(heightPt = heightPt, cells = emptyList(), isHeader = false)
        },
        cellPaddingPt = 2f
    )

    @Test
    fun `table that fits produces no split`() {
        assertNull(RichFlowBridge.splitTable(table(3), layout(3), availableHeightPt = 100f))
    }

    @Test
    fun `table splits on a row boundary and repeats the header run`() {
        val element = table(rowCount = 6, headerRows = 1)
        val (first, rest) = RichFlowBridge.splitTable(
            element, layout(6), availableHeightPt = 25f
        )!!

        // 1 header (10pt) + 1 body row (10pt) fit in 25pt.
        assertEquals(2, first!!.rows.size)
        assertEquals(1, first.headerRowCount)
        // Continuation keeps the header plus the unconsumed body rows.
        assertEquals(1, rest!!.headerRowCount)
        // Repeated header + the 4 unconsumed body rows.
        assertEquals(5, rest.rows.size)
        assertEquals(element.id, rest.id)
    }

    @Test
    fun `cantSplit row moves whole to the next fragment instead of being sliced`() {
        val element = table(
            rowCount = 3,
            cantSplit = setOf(1),
            heights = listOf(10f, 40f, 10f)
        )
        val measured = TableRenderLayout(
            columnCount = 1,
            rowLayouts = listOf(
                TableRowLayout(10f, emptyList(), false),
                TableRowLayout(40f, emptyList(), false),
                TableRowLayout(10f, emptyList(), false)
            ),
            cellPaddingPt = 2f
        )
        val (first, rest) = RichFlowBridge.splitTable(element, measured, availableHeightPt = 25f)!!

        // The atomic 40pt row must not appear on the first fragment.
        assertEquals(listOf(listOf("row0")), first!!.rows)
        assertTrue(rest!!.rows.any { it.first() == "row1" })
    }

    @Test
    fun `oversized splittable row moves whole rather than overflowing its measured height`() {
        val element = table(rowCount = 2, heights = listOf(10f, 60f))
        val measured = TableRenderLayout(
            columnCount = 1,
            rowLayouts = listOf(
                TableRowLayout(10f, emptyList(), false),
                TableRowLayout(60f, emptyList(), false)
            ),
            cellPaddingPt = 2f
        )
        val (first, rest) = RichFlowBridge.splitTable(element, measured, availableHeightPt = 30f)!!

        // Only the 10pt row fits; the 60pt row keeps its full height on the
        // continuation so no cell content is clipped.
        assertEquals(listOf(listOf("row0")), first!!.rows)
        assertEquals(listOf(listOf("row1")), rest!!.rows)
        assertTrue(rest.rowHeightsPt.single() >= 60f)
    }

    @Test
    fun `rowsThatFit counts only whole rows that fit`() {
        val element = table(5)
        assertEquals(2, RichTableFragmentMaterializer.rowsThatFit(element, layout(5), 25f))
        assertEquals(5, RichTableFragmentMaterializer.rowsThatFit(element, layout(5), 100f))
        assertEquals(0, RichTableFragmentMaterializer.rowsThatFit(element, layout(5), 5f))
    }

    @Test
    fun `materializer keeps rich cell content aligned with selected rows`() {
        val element = DocumentElement.Table(
            id = "t",
            rows = listOf(listOf("a"), listOf("b"), listOf("c")),
            rowHeightsPt = listOf(5f, 5f, 5f)
        )
        val fragment = RichTablePaginationPolicy.TableFragment(
            fragmentIndex = 0,
            rows = listOf(
                RichTablePaginationPolicy.RowSlice(rowIndex = 1, heightPt = 5f),
                RichTablePaginationPolicy.RowSlice(rowIndex = 2, heightPt = 5f)
            ),
            repeatedHeaderRows = 0,
            bodyHeightPt = 10f
        )
        val flat = RichTableFragmentMaterializer.materialize(element, fragment)!!
        assertEquals(listOf(listOf("b"), listOf("c")), flat.rows)
        assertEquals(2, flat.rowHeightsPt.size)
    }

    @Test
    fun `rich scope distinguishes a pure suffix from a scattered dirty set`() {
        val suffix = RichLayoutScope(
            dirtyElementIndices = setOf(4, 5, 6),
            suffixStartIndex = 4,
            fullRelayout = false,
            reason = LayoutDependencyGraph.InvalidationReason.TextEdit("b4")
        )
        assertTrue(suffix.isPureSuffix)
        assertEquals(6, suffix.lastDirtyIndex)

        val scattered = suffix.copy(dirtyElementIndices = setOf(4, 9))
        assertFalse(scattered.isPureSuffix)

        assertFalse(RichLayoutScope.Full.isPureSuffix)
    }

    @Test
    fun `rich scope maps a table edit to a table block range`() {
        val plan = RichLayoutPaginationTestSupport.tablePlan()
        val scope = RichLayoutScope.from(plan)
        assertEquals(2, scope.suffixStartIndex)
        assertEquals(setOf(2, 3), scope.dirtyElementIndices)
        assertTrue(scope.reason is LayoutDependencyGraph.InvalidationReason.StructureEdit)
    }
}

/** Minimal fixture mirroring what [com.tosin.docprocessor.domain.layout.RichLayoutPlanMapper] emits. */
private object RichLayoutPaginationTestSupport {
    fun tablePlan() = com.tosin.docprocessor.domain.layout.RichLayoutPlanMapper.FlatPlan(
        fullRelayout = false,
        changedElementIndex = 2,
        dirtyElementIndices = linkedSetOf(2, 3),
        reason = LayoutDependencyGraph.InvalidationReason.StructureEdit(setOf("table-1"))
    )
}
