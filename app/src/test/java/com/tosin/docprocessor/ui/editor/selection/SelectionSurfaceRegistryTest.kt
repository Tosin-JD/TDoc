package com.tosin.docprocessor.ui.editor.selection

import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.layout.SelectionRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionSurfaceRegistryTest {

    private fun record(
        key: String,
        elementId: String,
        index: Int,
        kind: DocumentSelection.Kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
        contentLength: Int = 10,
        labelPrefix: Int = 0
    ) = SelectionSurfaceRegistry.Record(
        surfaceKey = key,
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

    private fun SelectionSurfaceRegistry.add(
        key: String,
        elementId: String,
        index: Int,
        kind: DocumentSelection.Kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
        contentLength: Int = 10,
        labelPrefix: Int = 0
    ) = registerLayout(
        surfaceKey = key,
        elementId = elementId,
        elementIndex = index,
        kind = kind,
        contentLength = contentLength,
        labelPrefixLength = labelPrefix,
        bounds = SelectionRect(0f, index * 100f, 100f, index * 100f + 50f),
        layoutLeft = 0f,
        layoutTop = index * 100f,
        layout = null
    )

    @Test
    fun `surfaces are returned in document order`() {
        val registry = SelectionSurfaceRegistry()
        registry.add("mobile:c", "c", 2)
        registry.add("mobile:a", "a", 0)
        registry.add("mobile:b", "b", 1)
        assertEquals(
            listOf("a", "b", "c"),
            registry.surfacesInDocumentOrder().map { it.elementId }
        )
    }

    @Test
    fun `retainOnly drops stale records`() {
        val registry = SelectionSurfaceRegistry()
        registry.add("mobile:a", "a", 0)
        registry.add("mobile:b", "b", 1)
        registry.retainOnly(setOf("mobile:b"))
        assertEquals(
            listOf("b"),
            registry.surfacesInDocumentOrder().map { it.elementId }
        )
    }

    @Test
    fun `unregister removes record and bumps version`() {
        val registry = SelectionSurfaceRegistry()
        registry.add("mobile:a", "a", 0)
        val before = registry.version.value
        registry.unregister("mobile:a")
        assertTrue(registry.surfacesInDocumentOrder().isEmpty())
        assertTrue(registry.version.value > before)
    }

    @Test
    fun `content offset mapping excludes label prefix`() {
        val rec = record("mobile:p", "p", 0, contentLength = 8, labelPrefix = 3)
        // rendered offsets 0..2 are inside the label → clamp to content 0
        assertEquals(0, rec.contentOffsetOf(0))
        assertEquals(0, rec.contentOffsetOf(2))
        assertEquals(1, rec.contentOffsetOf(4))
        assertEquals(8, rec.contentOffsetOf(100))
        // content → rendered adds the prefix back
        assertEquals(3, rec.renderedOffsetOf(0))
        assertEquals(6, rec.renderedOffsetOf(3))
    }

    @Test
    fun `hit test returns null when the surface has no layout yet`() {
        val registry = SelectionSurfaceRegistry()
        registry.add("mobile:a", "a", 0)
        // Bounds cover (0,0)-(100,50); layoutTop=0 so (10,10) is inside, but
        // with no TextLayoutResult there is no offset to resolve.
        assertNull(registry.hitTest(10f, 10f))
    }

    @Test
    fun `highlight rects are empty for collapsed or unregistered selections`() {
        val registry = SelectionSurfaceRegistry()
        assertTrue(
            registry.highlightRects(
                DocumentSelection("p", 0, 0, DocumentSelection.Kind.PARAGRAPH_TEXT)
            ).isEmpty()
        )
        assertTrue(
            registry.highlightRects(
                DocumentSelection("p", 0, 5, DocumentSelection.Kind.PARAGRAPH_TEXT)
            ).isEmpty()
        )
    }

    @Test
    fun `record exposes kind and content length`() {
        val rec = record(
            "mobile:h", "h", 2,
            kind = DocumentSelection.Kind.HEADING_TEXT,
            contentLength = 12
        )
        assertEquals(DocumentSelection.Kind.HEADING_TEXT, rec.kind)
        assertEquals(12, rec.contentLength)
        assertEquals("mobile:h", rec.surfaceKey)
    }

}
