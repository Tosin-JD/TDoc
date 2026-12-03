package com.tosin.docprocessor.ui.editor.selection

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.SelectionPoint
import com.tosin.docprocessor.domain.editor.SelectionRect
import com.tosin.docprocessor.domain.layout.LayoutFragment
import com.tosin.docprocessor.domain.layout.SelectionRect as LayoutSelectionRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionSurfaceRegistryTest {

    @Test
    fun `offscreen selection works from layout fragments when page is not composed`() {
        val registry = SelectionSurfaceRegistry()
        registry.setLayoutFragmentsProvider {
            listOf(
                LayoutFragment(
                    pageIndex = 2,
                    blockId = "p-offscreen",
                    charStart = 0,
                    charEnd = 20,
                    bounds = LayoutSelectionRect(0f, 500f, 200f, 520f),
                    modelStart = DocumentPosition(StableNodeId("p-offscreen"), utf16Offset = 0),
                    modelEnd = DocumentPosition(StableNodeId("p-offscreen"), utf16Offset = 20)
                )
            )
        }

        val hit = registry.hitTest(SelectionPoint(100f, 510f))
        assertNotNull(hit)
        assertEquals("p-offscreen", hit!!.surface.elementId)
        assertEquals(10, hit.contentOffset)

        val rects = registry.highlightRects(
            DocumentSelection.Range(
                elementId = "p-offscreen",
                start = 2,
                end = 12,
                kind = DocumentSelection.Kind.PARAGRAPH_TEXT
            )
        )
        assertTrue(rects.isNotEmpty())
    }

    @Test
    fun `scroll unmount keeps layout-derived selection intact`() {
        val registry = SelectionSurfaceRegistry()
        val fragment = LayoutFragment(
            pageIndex = 0,
            blockId = "p1",
            charStart = 0,
            charEnd = 10,
            bounds = LayoutSelectionRect(0f, 0f, 100f, 20f),
            modelStart = DocumentPosition(StableNodeId("p1"), utf16Offset = 0),
            modelEnd = DocumentPosition(StableNodeId("p1"), utf16Offset = 10)
        )
        registry.setLayoutFragmentsProvider { listOf(fragment) }

        // Composed surface registers, then unmounts on scroll.
        registry.registerBounds(
            surfaceKey = "compose:p1",
            elementId = "p1",
            elementIndex = 0,
            kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
            bounds = SelectionRect(0f, 0f, 100f, 20f),
            fieldLength = 10,
            contentStart = 0,
            contentEnd = 10,
            offsetBase = 0
        )
        assertEquals(1, registry.snapshot().size)

        registry.unregister("compose:p1")
        // Falls back to layout fragment seamlessly.
        val snapshot = registry.snapshot()
        assertEquals(1, snapshot.size)
        assertEquals("p1", snapshot.first().elementId)
    }

    @Test
    fun `page split exposes both fragments for cross-page selection`() {
        val registry = SelectionSurfaceRegistry()
        registry.setLayoutFragmentsProvider {
            listOf(
                LayoutFragment(
                    pageIndex = 0,
                    blockId = "p-split",
                    charStart = 0,
                    charEnd = 10,
                    bounds = LayoutSelectionRect(0f, 100f, 200f, 120f),
                    modelStart = DocumentPosition(StableNodeId("p-split"), utf16Offset = 0),
                    modelEnd = DocumentPosition(StableNodeId("p-split"), utf16Offset = 10)
                ),
                LayoutFragment(
                    pageIndex = 1,
                    blockId = "p-split",
                    charStart = 10,
                    charEnd = 20,
                    bounds = LayoutSelectionRect(0f, 200f, 200f, 220f),
                    modelStart = DocumentPosition(StableNodeId("p-split"), utf16Offset = 10),
                    modelEnd = DocumentPosition(StableNodeId("p-split"), utf16Offset = 20)
                )
            )
        }

        val rects = registry.highlightRects(
            DocumentSelection.Range(
                elementId = "p-split",
                start = 5,
                end = 15,
                kind = DocumentSelection.Kind.PARAGRAPH_TEXT
            )
        )
        assertEquals(2, rects.size)
    }
}
