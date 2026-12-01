package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.layout.PageDimensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColumnLayoutPolicyTest {

    @Test
    fun `single column returns no flow columns`() {
        assertTrue(ColumnLayoutPolicy.columns(PageDimensions.Default).isEmpty())
        assertEquals(
            PageDimensions.Default,
            ColumnLayoutPolicy.flowDimensions(PageDimensions.Default, 0)
        )
    }

    @Test
    fun `two equal columns split printable width minus spacing`() {
        val dims = PageDimensions.Default.copy(columnCount = 2, columnSpacingPt = 12f)
        val cols = ColumnLayoutPolicy.columns(dims)
        assertEquals(2, cols.size)
        assertEquals(dims.marginLeft, cols[0].leftPt, 0.01f)
        assertEquals(cols[0].leftPt + cols[0].widthPt + 12f, cols[1].leftPt, 0.01f)
        val total = cols.sumOf { it.widthPt.toDouble() } + 12.0
        assertEquals(dims.printableWidth.toDouble(), total, 0.5)
    }

    @Test
    fun `flow dimensions restrict printable width to the column`() {
        val dims = PageDimensions.Default.copy(columnCount = 2, columnSpacingPt = 0f)
        val flow = ColumnLayoutPolicy.flowDimensions(dims, 1)
        val cols = ColumnLayoutPolicy.columns(dims)
        assertEquals(cols[1].widthPt, flow.printableWidth, 0.01f)
        assertEquals(cols[1].leftPt, flow.marginLeft, 0.01f)
    }

    @Test
    fun `explicit widths are scaled to fit`() {
        val dims = PageDimensions.Default.copy(
            columnCount = 2, columnSpacingPt = 0f, columnWidthsPt = listOf(100f, 300f)
        )
        val cols = ColumnLayoutPolicy.columns(dims)
        assertEquals(1f / 3f, cols[0].widthPt / cols[1].widthPt, 0.01f)
    }
}
