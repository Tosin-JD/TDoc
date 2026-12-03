package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.StableNodeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LayoutContractsTest {
    @Test
    fun `hit test and caret use the same fragment geometry`() {
        val start = DocumentPosition(StableNodeId("p1"), utf16Offset = 2)
        val end = DocumentPosition(StableNodeId("p1"), utf16Offset = 8)
        val fragment = LayoutFragment(
            pageIndex = 0,
            blockId = "p1",
            charStart = 2,
            charEnd = 8,
            bounds = SelectionRect(10f, 20f, 70f, 40f),
            modelStart = start,
            modelEnd = end
        )
        val hitTest: LayoutHitTest = FragmentLayoutHitTest(listOf(fragment))

        val position = hitTest.hitTest(0, 40f, 30f)
        assertNotNull(position)
        assertEquals("p1", position?.blockId?.value)
        assertEquals(position, hitTest.selectionFor(position!!, position).range.anchor)

        val rect = hitTest.caretFor(position)
        assertNotNull(rect)
        assertEquals(rect?.top, 20f)
        assertEquals(rect?.bottom, 40f)
    }

    @Test
    fun `range rectangles are fragment derived`() {
        val start = DocumentPosition(StableNodeId("p1"), utf16Offset = 0)
        val end = DocumentPosition(StableNodeId("p1"), utf16Offset = 4)
        val fragment = LayoutFragment(
            pageIndex = 0,
            blockId = "p1",
            charStart = 0,
            charEnd = 4,
            bounds = SelectionRect(0f, 0f, 40f, 20f),
            modelStart = start,
            modelEnd = end
        )
        val rects = FragmentLayoutHitTest(listOf(fragment))
            .rectsFor(DocumentRange(start, end))
        assertEquals(1, rects.size)
    }
}
