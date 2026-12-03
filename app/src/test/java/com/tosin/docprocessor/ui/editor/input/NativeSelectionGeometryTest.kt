package com.tosin.docprocessor.ui.editor.input

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.layout.DocumentLayoutFragment
import com.tosin.docprocessor.domain.layout.DocumentLayoutSnapshot
import com.tosin.docprocessor.domain.layout.LayoutRevision
import com.tosin.docprocessor.domain.layout.SelectionRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NativeSelectionGeometryTest {

    private val geometry = NativeSelectionGeometry()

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
    fun `collapsed caret aligns to fragment line bounds`() {
        val snap = snapshot(
            fragment(0, "p", 0, 10, SelectionRect(5f, 30f, 105f, 50f))
        )
        val overlay = geometry.overlayFor(
            snap,
            DocumentRange(
                DocumentPosition(StableNodeId("p"), utf16Offset = 5),
                DocumentPosition(StableNodeId("p"), utf16Offset = 5)
            )
        )

        assertNotNull(overlay.caretRect)
        assertEquals(30f, overlay.caretRect!!.top, 0.01f)
        assertEquals(50f, overlay.caretRect!!.bottom, 0.01f)
        assertEquals(55f, (overlay.caretRect!!.left + overlay.caretRect!!.right) / 2f, 0.01f)
    }

    @Test
    fun `selection emits one rect per visual fragment`() {
        val snap = snapshot(
            fragment(0, "p", 0, 10, SelectionRect(0f, 0f, 100f, 20f)),
            fragment(1, "p", 10, 20, SelectionRect(0f, 400f, 100f, 420f))
        )
        val overlay = geometry.overlayFor(
            snap,
            DocumentRange(
                DocumentPosition(StableNodeId("p"), utf16Offset = 3),
                DocumentPosition(StableNodeId("p"), utf16Offset = 14)
            )
        )

        assertEquals(2, overlay.selectionRects.size)
        assertEquals(0f, overlay.selectionRects[0].top, 0.01f)
        assertEquals(400f, overlay.selectionRects[1].top, 0.01f)
        assertNull(overlay.caretRect)
    }

    @Test
    fun `mixed style lines preserve per-fragment vertical geometry`() {
        val snap = snapshot(
            fragment(0, "a", 0, 4, SelectionRect(0f, 0f, 50f, 18f)),
            fragment(0, "b", 0, 4, SelectionRect(0f, 18f, 50f, 40f))
        )
        val overlay = geometry.overlayFor(
            snap,
            DocumentRange(
                DocumentPosition(StableNodeId("a"), utf16Offset = 2),
                DocumentPosition(StableNodeId("b"), utf16Offset = 2)
            )
        )

        assertEquals(2, overlay.selectionRects.size)
        assertEquals(18f, overlay.selectionRects[0].bottom, 0.01f)
        assertEquals(18f, overlay.selectionRects[1].top, 0.01f)
    }

    @Test
    fun `null selection paints nothing`() {
        val snap = snapshot(fragment(0, "p", 0, 2, SelectionRect(0f, 0f, 10f, 20f)))
        val overlay = geometry.overlayFor(snap, null)

        assertEquals(0, overlay.selectionRects.size)
        assertNull(overlay.caretRect)
        assertNull(overlay.startHandle)
        assertNull(overlay.endHandle)
    }
}
