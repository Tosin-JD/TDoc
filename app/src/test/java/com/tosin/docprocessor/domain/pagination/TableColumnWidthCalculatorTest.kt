package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for pure table column width resolution. */
class TableColumnWidthCalculatorTest {

    private fun table(
        widths: List<Float> = emptyList(),
        rows: List<List<String>> = listOf(listOf("a", "b"))
    ) = DocumentElement.Table(id = "t", rows = rows, gridColumnWidthsPt = widths)

    @Test
    fun `column count uses the widest authored source`() {
        assertEquals(2, TableColumnWidthCalculator.columnCount(table()))
        assertEquals(3, TableColumnWidthCalculator.columnCount(table(widths = listOf(1f, 2f, 3f))))
    }

    @Test
    fun `authored grid widths are scaled to the target width`() {
        val widths = TableColumnWidthCalculator.resolve(
            table(widths = listOf(100f, 300f)), targetWidthPt = 400f, columnCount = 2
        )
        assertEquals(2, widths.size)
        assertEquals(400f, widths.sum(), 0.01f)
        assertTrue(widths[1] > widths[0])
    }

    @Test
    fun `heuristic widths cover the full target and respect the minimum`() {
        val widths = TableColumnWidthCalculator.resolve(
            table(rows = listOf(listOf("x", "a much longer cell value"))),
            targetWidthPt = 300f,
            columnCount = 2
        )
        assertEquals(2, widths.size)
        assertEquals(300f, widths.sum(), 0.01f)
        assertTrue(widths.all { it >= 24f })
    }

    @Test
    fun `single column claims the whole width`() {
        val widths = TableColumnWidthCalculator.resolve(
            table(rows = listOf(listOf("only"))), targetWidthPt = 180f, columnCount = 1
        )
        assertEquals(listOf(180f), widths)
    }

    @Test
    fun `autofit hugs content below the available width`() {
        val widths = TableColumnWidthCalculator.resolveAutofit(
            table(), maxWidthPt = 400f, columnCount = 2,
            contentWidthsPt = listOf(100f, 120f)
        )
        // Preferred total (220) is below the cap: no stretching to 400.
        assertEquals(listOf(100f, 120f), widths)
    }

    @Test
    fun `autofit scales down only when content exceeds the available width`() {
        val widths = TableColumnWidthCalculator.resolveAutofit(
            table(), maxWidthPt = 200f, columnCount = 2,
            contentWidthsPt = listOf(100f, 300f)
        )
        assertEquals(200f, widths.sum(), 0.01f)
        assertTrue(widths[1] > widths[0])
    }

    @Test
    fun `autofit honours authored grid widths as preferred minimums`() {
        val widths = TableColumnWidthCalculator.resolveAutofit(
            table(widths = listOf(150f, 50f)), maxWidthPt = 400f, columnCount = 2,
            contentWidthsPt = listOf(0f, 0f)
        )
        // Grid (200 total) beats empty content but still hugs below the cap.
        assertEquals(listOf(150f, 50f), widths)
    }

    @Test
    fun `autofit floors empty content at the minimum column width`() {
        val widths = TableColumnWidthCalculator.resolveAutofit(
            table(), maxWidthPt = 400f, columnCount = 2,
            contentWidthsPt = listOf(10f, 10f)
        )
        // Preferred total (2 x MIN) is below the cap: columns keep the floor.
        assertTrue(widths.all { it >= 24f })
        assertEquals(96f, widths.sum(), 0.01f)
    }

    @Test
    fun `autofit scales below the floor only when the page forces it`() {
        val widths = TableColumnWidthCalculator.resolveAutofit(
            table(), maxWidthPt = 90f, columnCount = 2,
            contentWidthsPt = listOf(10f, 10f)
        )
        assertEquals(90f, widths.sum(), 0.5f)
    }
}
