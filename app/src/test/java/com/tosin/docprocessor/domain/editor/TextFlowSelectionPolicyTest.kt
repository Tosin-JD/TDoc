package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure geometry tests for cross-block caret and selection rendering. */
class TextFlowSelectionPolicyTest {

    private fun surface(
        key: String,
        id: String,
        index: Int,
        contentLength: Int,
        top: Float = 0f,
        prefix: Int = 0,
        lines: List<LineBox> = listOf(
            LineBox(0, contentLength + prefix, 0f, 20f, 0f, 100f)
        )
    ) = SelectableSurface(
        surfaceKey = key,
        elementId = id,
        elementIndex = index,
        kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
        bounds = SelectionRect(0f, top, 100f, top + 20f),
        lines = lines.map { it.copy(top = it.top + top, bottom = it.bottom + top) },
        fieldLength = contentLength + prefix,
        fieldOffsetStart = prefix,
        contentStart = 0,
        contentEnd = contentLength,
        offsetBase = 0
    )

    @Test
    fun `caret crosses forward and backward between text blocks`() {
        val surfaces = listOf(
            surface("a", "a", 0, 5),
            surface("h", "h", 1, 7)
        )
        val forward = TextFlowSelectionPolicy.caretStep(
            surfaces,
            SelectionAnchor("a", "a", 5),
            CaretDirection.RIGHT
        )
        assertEquals(SelectionAnchor("h", "h", 0), forward)

        val backward = TextFlowSelectionPolicy.caretStep(
            surfaces,
            SelectionAnchor("h", "h", 0),
            CaretDirection.LEFT
        )
        assertEquals(SelectionAnchor("a", "a", 5), backward)
    }

    @Test
    fun `caret step returns null at document boundaries`() {
        val surfaces = listOf(surface("a", "a", 0, 5))
        assertNull(
            TextFlowSelectionPolicy.caretStep(
                surfaces, SelectionAnchor("a", "a", 0), CaretDirection.LEFT
            )
        )
        assertNull(
            TextFlowSelectionPolicy.caretStep(
                surfaces, SelectionAnchor("a", "a", 5), CaretDirection.RIGHT
            )
        )
    }

    @Test
    fun `vertical caret step uses neighbouring line geometry`() {
        val wrapped = surface(
            key = "a",
            id = "a",
            index = 0,
            contentLength = 11,
            lines = listOf(
                LineBox(0, 5, 0f, 20f, 0f, 50f),
                LineBox(5, 11, 20f, 40f, 0f, 50f)
            )
        ).copy(bounds = SelectionRect(0f, 0f, 100f, 40f))
        val heading = surface("h", "h", 1, 7, top = 40f)
        val surfaces = listOf(wrapped, heading)

        val target = TextFlowSelectionPolicy.caretStep(
            surfaces,
            SelectionAnchor("h", "h", 0),
            CaretDirection.UP
        )
        assertNotNull(target)
        assertEquals("a", target!!.elementId)
        assertEquals(5, target.offset)
    }

    @Test
    fun `hit test converts field offsets past a list label to content offsets`() {
        val paragraph = surface("a", "a", 0, 5, prefix = 3)
        val hit = TextFlowSelectionPolicy.hitTest(
            listOf(paragraph), SelectionPoint(40f, 10f)
        )
        assertNotNull(hit)
        assertEquals(3, hit!!.fieldOffset)
        assertEquals(0, hit.contentOffset)
    }

    @Test
    fun `list label prefix is excluded from content offsets`() {
        val paragraph = DocumentElement.Paragraph(
            id = "p",
            spans = listOf(TextSpan("one")),
            listLabel = "1."
        )
        assertEquals(3, ParagraphSplitPolicy.fieldOffsetForContentOffset(paragraph, 0))
        assertEquals(0, ParagraphSplitPolicy.contentOffsetForFieldOffset(paragraph, 3))
        assertEquals(2, ParagraphSplitPolicy.contentOffsetForFieldOffset(paragraph, 5))
    }

    @Test
    fun `highlight rectangles are emitted for every covered block`() {
        val surfaces = listOf(
            surface("a", "a", 0, 5),
            surface("h", "h", 1, 7, top = 24f)
        )
        val selection = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("a", 3, 5),
                DocumentSelection.Range("h", 0, 4, DocumentSelection.Kind.HEADING_TEXT)
            )
        )
        assertEquals(2, TextFlowSelectionPolicy.highlightRects(surfaces, selection).size)
    }
}
