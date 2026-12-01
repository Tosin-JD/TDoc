package com.tosin.docprocessor.domain.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentSelectionTest {

    @Test
    fun `factory produces Range`() {
        val sel: DocumentSelection =
            DocumentSelection("p", 3, 1, DocumentSelection.Kind.HEADING_TEXT)
        assertEquals(DocumentSelection.Range("p", 3, 1, DocumentSelection.Kind.HEADING_TEXT), sel)
        assertEquals("p", sel.elementId)
        assertEquals(1, sel.min)
        assertEquals(3, sel.max)
        assertEquals(DocumentSelection.Kind.HEADING_TEXT, sel.kind)
    }

    @Test
    fun `Range normalized swaps reversed endpoints`() {
        val sel = DocumentSelection.Range("p", 5, 2).normalized()
        assertEquals(2, sel.start)
        assertEquals(5, sel.end)
        assertTrue(sel.contains(2))
        assertTrue(sel.contains(5))
        assertFalse(sel.contains(1))
    }

    @Test
    fun `Range collapsed when start equals end`() {
        val sel = DocumentSelection.Range("p", 4, 4)
        assertTrue(sel.collapsed)
        assertEquals(4..4, sel.range)
    }

    @Test
    fun `Parts exposes first part metadata and sliceFor`() {
        val parts = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("a", 0, 3),
                DocumentSelection.Range("b", 1, 4, DocumentSelection.Kind.HEADING_TEXT)
            )
        )
        assertEquals("a", parts.elementId)
        assertEquals(0, parts.start)
        assertEquals(3, parts.end)
        assertFalse(parts.collapsed)
        assertFalse(parts.isSingleElement())
        assertEquals(DocumentSelection.Range("b", 1, 4, DocumentSelection.Kind.HEADING_TEXT), parts.sliceFor("b"))
        assertNull(parts.sliceFor("zzz"))
        assertEquals(2, parts.ranges().size)
    }

    @Test
    fun `Parts collapsed only when every part is collapsed`() {
        val collapsed = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("a", 1, 1),
                DocumentSelection.Range("b", 2, 2)
            )
        )
        assertTrue(collapsed.collapsed)
        val mixed = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("a", 1, 1),
                DocumentSelection.Range("b", 0, 2)
            )
        )
        assertFalse(mixed.collapsed)
    }

    @Test
    fun `Parts normalized normalizes each range`() {
        val parts = DocumentSelection.Parts(
            listOf(DocumentSelection.Range("a", 4, 1))
        ).normalized()
        assertEquals(1, parts.parts[0].start)
        assertEquals(4, parts.parts[0].end)
    }
}
