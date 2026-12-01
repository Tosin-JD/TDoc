package com.tosin.docprocessor.domain.editor

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure geometry mapping checks used by the mobile and print selection overlays. */
class SelectionGeometryMapperTest {

    @Test
    fun `translated rect moves highlight into container coordinates`() {
        val rect = SelectionRect(120f, 340f, 180f, 360f)
        assertEquals(
            SelectionRect(20f, 40f, 80f, 60f),
            rect.translated(100f, 300f)
        )
    }

    @Test
    fun `line box maps offsets to horizontal positions and back`() {
        val line = LineBox(2, 8, 4f, 24f, 10f, 110f)
        assertEquals(10f, line.xAt(2), 0.001f)
        assertEquals(110f, line.xAt(8), 0.001f)
        assertEquals(2, line.offsetAtX(10f))
        assertEquals(8, line.offsetAtX(110f))
    }

    @Test
    fun `caret at a wrap boundary belongs to the following line`() {
        val lines = listOf(
            LineBox(0, 5, 0f, 20f, 0f, 50f),
            LineBox(5, 10, 20f, 40f, 0f, 50f)
        )
        assertEquals(20f, lines.lineAt(5)!!.top, 0.001f)
        assertEquals(0f, lines.lineAt(4)!!.top, 0.001f)
    }

    @Test
    fun `rtl line produces ordered highlight rectangle`() {
        val surface = SelectableSurface(
            surfaceKey = "rtl",
            elementId = "rtl",
            elementIndex = 0,
            kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
            bounds = SelectionRect(0f, 0f, 100f, 20f),
            lines = listOf(LineBox(0, 4, 0f, 20f, 100f, 0f)),
            fieldLength = 4,
            fieldOffsetStart = 0,
            contentStart = 0,
            contentEnd = 4,
            offsetBase = 0
        )
        val rects = TextFlowSelectionPolicy.highlightRects(
            listOf(surface),
            DocumentSelection.Range("rtl", 0, 4)
        )
        assertEquals(1, rects.size)
        assertEquals(0f, rects[0].left, 0.001f)
        assertEquals(100f, rects[0].right, 0.001f)
    }

    @Test
    fun `auto scroll delta is zero in the safe middle band`() {
        val viewport = SelectionRect(0f, 0f, 100f, 600f)
        assertEquals(0f, viewport.autoScrollDelta(300f, 56f, 14f), 0.001f)
        assertEquals(-14f, viewport.autoScrollDelta(0f, 56f, 14f), 0.001f)
        assertEquals(14f, viewport.autoScrollDelta(600f, 56f, 14f), 0.001f)
    }

    @Test
    fun `highlight rectangles are clipped to the covered content slice`() {
        val surface = SelectableSurface(
            surfaceKey = "a",
            elementId = "a",
            elementIndex = 0,
            kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
            bounds = SelectionRect(0f, 0f, 100f, 40f),
            lines = listOf(
                LineBox(0, 5, 0f, 20f, 0f, 50f),
                LineBox(5, 10, 20f, 40f, 0f, 50f)
            ),
            fieldLength = 10,
            fieldOffsetStart = 0,
            contentStart = 0,
            contentEnd = 10,
            offsetBase = 0
        )
        val rects = TextFlowSelectionPolicy.highlightRects(
            listOf(surface),
            DocumentSelection.Range("a", 2, 7)
        )
        assertEquals(2, rects.size)
        assertEquals(20f, rects[0].left, 0.001f)
        assertEquals(50f, rects[0].right, 0.001f)
        assertEquals(0f, rects[1].left, 0.001f)
        assertEquals(20f, rects[1].right, 0.001f)
    }
}
