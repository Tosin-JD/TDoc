package com.tosin.docprocessor.ui.editor.input

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentIdentity
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.layout.DocumentLayoutFragment
import com.tosin.docprocessor.domain.layout.DocumentLayoutSnapshot
import com.tosin.docprocessor.domain.layout.LayoutRevision
import com.tosin.docprocessor.domain.layout.SelectionRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentGestureControllerTest {

    private val controller = DocumentGestureController()

    private fun paragraph(text: String) = BlockNode.Paragraph(listOf(InlineNode.Text(text)))

    private fun document(text: String): Pair<ParsedDocument, String> {
        val block = paragraph(text)
        val id = DocumentIdentity.blockId(block.anchor, "root:0").value
        return ParsedDocument(blocks = listOf(block)) to id
    }

    private fun snapshot(vararg fragments: DocumentLayoutFragment) = DocumentLayoutSnapshot(
        revision = LayoutRevision(DocumentRevision(1), widthKey = 100, fontScaleKey = 100),
        fragments = fragments.toList()
    )

    private fun fragment(
        page: Int,
        block: String,
        start: Int,
        end: Int,
        bounds: SelectionRect
    ) = DocumentLayoutFragment(
        pageIndex = page,
        blockId = block,
        modelStart = DocumentPosition(StableNodeId(block), utf16Offset = start),
        modelEnd = DocumentPosition(StableNodeId(block), utf16Offset = end),
        bounds = bounds
    )

    @Test
    fun `tap creates a collapsed model range at the hit position`() {
        val (doc, id) = document("hello")
        val snap = snapshot(fragment(0, id, 0, 5, SelectionRect(0f, 0f, 100f, 20f)))

        val selection = controller.tap(doc, snap, 0, 60f, 10f)

        assertNotNull(selection)
        assertEquals(selection!!.range.anchor, selection.range.focus)
        assertEquals(id, selection.range.focus.blockId.value)
        assertEquals(3, selection.range.focus.utf16Offset)
    }

    @Test
    fun `double tap selects a whole word`() {
        val (doc, id) = document("hello world")
        val snap = snapshot(fragment(0, id, 0, 11, SelectionRect(0f, 0f, 220f, 20f)))

        val selection = controller.doubleTap(doc, snap, 0, 40f, 10f)!!

        assertEquals(0, selection.range.anchor.utf16Offset)
        assertEquals(5, selection.range.focus.utf16Offset)
    }

    @Test
    fun `long press selects a word and exposes handles`() {
        val (doc, id) = document("alpha beta")
        val snap = snapshot(fragment(0, id, 0, 10, SelectionRect(0f, 0f, 200f, 20f)))

        val selection = controller.longPress(doc, snap, 0, 130f, 10f)!!

        assertEquals(6, selection.range.anchor.utf16Offset)
        assertEquals(10, selection.range.focus.utf16Offset)
        assertNotNull(selection.startHandle)
        assertNotNull(selection.endHandle)
    }

    @Test
    fun `drag creates a cross page model range`() {
        val (doc, id) = document("abcdefghij")
        val snap = snapshot(
            fragment(0, id, 0, 5, SelectionRect(0f, 0f, 100f, 20f)),
            fragment(1, id, 5, 10, SelectionRect(0f, 400f, 100f, 420f))
        )

        val start = controller.beginDrag(doc, snap, 0, 20f, 10f)!!
        assertEquals(1, start.range.focus.utf16Offset)

        val dragged = controller.drag(doc, snap, 1, 80f, 410f)!!
        assertEquals(1, dragged.range.anchor.utf16Offset)
        assertEquals(9, dragged.range.focus.utf16Offset)
    }

    @Test
    fun `dragging start handle keeps the focus endpoint fixed`() {
        val (doc, id) = document("abcdef")
        val snap = snapshot(fragment(0, id, 0, 6, SelectionRect(0f, 0f, 120f, 20f)))
        val initial = DocumentRange(
            DocumentPosition(StableNodeId(id), utf16Offset = 1),
            DocumentPosition(StableNodeId(id), utf16Offset = 5)
        )

        assertTrue(
            controller.beginHandleDrag(
                doc,
                snap,
                DocumentGestureController.HandleSide.START,
                initial
            )
        )
        val dragged = controller.dragHandle(doc, snap, 0, 60f, 10f)!!

        assertEquals(3, dragged.range.anchor.utf16Offset)
        assertEquals(5, dragged.range.focus.utf16Offset)
    }

    @Test
    fun `handle drag invokes magnifier hook`() {
        val (doc, id) = document("abcdef")
        val snap = snapshot(fragment(0, id, 0, 6, SelectionRect(0f, 0f, 120f, 20f)))
        var requests = 0
        controller.onMagnifier = { requests++ }

        controller.beginHandleDrag(
            doc,
            snap,
            DocumentGestureController.HandleSide.END,
            DocumentRange(
                DocumentPosition(StableNodeId(id), utf16Offset = 0),
                DocumentPosition(StableNodeId(id), utf16Offset = 2)
            )
        )
        controller.dragHandle(doc, snap, 0, 100f, 10f)

        assertEquals(1, requests)
    }
}
