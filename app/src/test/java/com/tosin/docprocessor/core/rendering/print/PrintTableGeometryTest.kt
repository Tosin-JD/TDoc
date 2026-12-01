package com.tosin.docprocessor.core.rendering.print

import org.junit.Assert.assertEquals
import org.junit.Test

class PrintTableGeometryTest {

    @Test
    fun `authored grid wins and scales to the laid out width`() {
        val widths = PrintTableGeometry.rawColumnWidthsPx(
            gridWidthsPt = listOf(100f, 100f),
            columnCount = 2,
            uncoveredWidthsPtByColumn = listOf(listOf(10f), listOf(20f)),
            cellPaddingPt = 5f,
            ptToPx = { it }
        )
        assertEquals(listOf(100f, 100f), widths)
        assertEquals(listOf(50f, 50f), PrintTableGeometry.scaleToWidth(widths, 100f))
    }

    @Test
    fun `heuristic uses per column maximum and padding fallback`() {
        assertEquals(
            listOf(30f, 20f, 20f),
            PrintTableGeometry.rawColumnWidthsPx(
                gridWidthsPt = emptyList(),
                columnCount = 3,
                uncoveredWidthsPtByColumn = listOf(listOf(10f, 30f), listOf(20f), emptyList()),
                cellPaddingPt = 5f,
                ptToPx = { it }
            )
        )
    }

    @Test
    fun `rounding drift is absorbed by the last column`() {
        val scaled = PrintTableGeometry.scaleToWidth(listOf(33.3f, 33.3f, 33.4f), 100f)
        assertEquals(100f, scaled.sum(), 0.001f)
    }

    @Test
    fun `heuristic is not capped by the declared column count`() {
        assertEquals(
            listOf(10f, 20f, 30f),
            PrintTableGeometry.rawColumnWidthsPx(
                gridWidthsPt = emptyList(),
                columnCount = 2,
                uncoveredWidthsPtByColumn = listOf(listOf(10f), listOf(20f), listOf(30f)),
                cellPaddingPt = 5f,
                ptToPx = { it }
            )
        )
    }

    @Test
    fun `grid widths are floored at half a pixel`() {
        assertEquals(
            listOf(0.5f),
            PrintTableGeometry.rawColumnWidthsPx(
                gridWidthsPt = listOf(0.1f),
                columnCount = 1,
                uncoveredWidthsPtByColumn = listOf(listOf(9f)),
                cellPaddingPt = 5f,
                ptToPx = { it }
            )
        )
    }

    @Test
    fun `zero total widths are shared equally`() {
        assertEquals(
            listOf(50f, 50f),
            PrintTableGeometry.scaleToWidth(listOf(0f, 0f), 100f)
        )
    }
}
