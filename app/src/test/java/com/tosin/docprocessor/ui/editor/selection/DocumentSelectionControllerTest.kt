package com.tosin.docprocessor.ui.editor.selection

import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.layout.SelectionRect
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentSelectionControllerTest {

    private fun elements() = listOf(
        DocumentElement.Paragraph(id = "p1", spans = listOf(TextSpan("hello world"))),
        DocumentElement.SectionHeader(id = "h1", text = "Title", level = 1),
        DocumentElement.Paragraph(id = "p2", spans = listOf(TextSpan("second paragraph"))),
        DocumentElement.Paragraph(id = "p3", spans = listOf(TextSpan("third")), listLabel = "7")
    )

    private fun hit(
        elementId: String,
        index: Int,
        contentOffset: Int,
        kind: DocumentSelection.Kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
        labelPrefix: Int = 0,
        contentLength: Int = 50
    ): SelectionSurfaceRegistry.Hit {
        val record = SelectionSurfaceRegistry.Record(
            surfaceKey = "mobile:$elementId",
            elementId = elementId,
            elementIndex = index,
            kind = kind,
            contentLength = contentLength,
            labelPrefixLength = labelPrefix,
            bounds = SelectionRect(0f, 0f, 100f, 50f),
            layoutLeft = 0f,
            layoutTop = 0f,
            layout = null
        )
        return SelectionSurfaceRegistry.Hit(
            record = record,
            renderedOffset = contentOffset + labelPrefix,
            contentOffset = contentOffset
        )
    }

    @Test
    fun `begin selects the word under the pointer`() {
        val controller = DocumentSelectionController()
        val els = elements()
        // "hello world": offset 7 is inside "world" (6..10)
        val selection = controller.begin(els, hit("p1", 0, 7, contentLength = 11))
        assertTrue(selection is DocumentSelection.Range)
        val range = selection as DocumentSelection.Range
        assertEquals("p1", range.elementId)
        assertEquals(6, range.min)
        assertEquals(11, range.max)
    }

    @Test
    fun `begin on non-word text collapses to caret`() {
        val controller = DocumentSelectionController()
        val els = listOf(
            DocumentElement.Paragraph(id = "ws", spans = listOf(TextSpan("   ")))
        )
        val selection = controller.begin(els, hit("ws", 0, 1, contentLength = 3))
        assertTrue(selection is DocumentSelection.Range)
        assertTrue(selection!!.collapsed)
    }

    @Test
    fun `update across paragraphs produces Parts`() {
        val controller = DocumentSelectionController()
        val els = elements()
        controller.begin(els, hit("p1", 0, 1, contentLength = 11))
        val selection = controller.update(els, hit("p2", 2, 4, contentLength = 16))
        assertTrue(selection is DocumentSelection.Parts)
        val parts = (selection as DocumentSelection.Parts).parts
        // p1 covered 0..end? begin word-snapped "hello" → anchor 0..5; focus p2:4
        // heading h1 (index1) fully inside → 3 parts
        assertEquals(3, parts.size)
        assertEquals("p1", parts[0].elementId)
        assertEquals("h1", parts[1].elementId)
        assertEquals(DocumentSelection.Kind.HEADING_TEXT, parts[1].kind)
        assertEquals("p2", parts[2].elementId)
    }

    @Test
    fun `reversed drag normalizes to same Parts`() {
        val controller = DocumentSelectionController()
        val els = elements()
        // Offset 8 is inside "paragraph" (7..16) → word-snapped anchor at 7,
        // so p2 remains covered when dragging back to p1.
        controller.begin(els, hit("p2", 2, 8, contentLength = 16))
        val selection = controller.update(els, hit("p1", 0, 1, contentLength = 11))
        assertTrue(selection is DocumentSelection.Parts)
        val parts = (selection as DocumentSelection.Parts).parts
        assertEquals("p1", parts.first().elementId)
        assertEquals("p2", parts.last().elementId)
    }

    @Test
    fun `drag ending on heading includes heading part`() {
        val controller = DocumentSelectionController()
        val els = elements()
        controller.begin(els, hit("p1", 0, 2, contentLength = 11))
        val selection = controller.update(
            els, hit("h1", 1, 3, kind = DocumentSelection.Kind.HEADING_TEXT, contentLength = 5)
        )
        assertTrue(selection is DocumentSelection.Parts)
        val parts = (selection as DocumentSelection.Parts).parts
        assertTrue(parts.any { it.elementId == "h1" })
    }

    @Test
    fun `update without begin returns null`() {
        val controller = DocumentSelectionController()
        assertNull(controller.update(elements(), hit("p1", 0, 1)))
        assertFalse(controller.isActive)
    }

    @Test
    fun `cancel clears state`() {
        val controller = DocumentSelectionController()
        val els = elements()
        controller.begin(els, hit("p1", 0, 1, contentLength = 11))
        assertTrue(controller.isActive)
        controller.cancel()
        assertFalse(controller.isActive)
        assertNull(controller.lastSelection)
    }

    @Test
    fun `label prefix offsets are handled by hit contentOffset`() {
        val controller = DocumentSelectionController()
        val els = elements()
        // p3 has listLabel "7" → prefix "7 ". Hit reports contentOffset
        // already converted; controller must treat it as content space.
        val selection = controller.begin(
            els, hit("p3", 3, 2, labelPrefix = 2, contentLength = 5)
        )
        assertTrue(selection is DocumentSelection.Range)
        assertEquals("p3", (selection as DocumentSelection.Range).elementId)
    }
}
