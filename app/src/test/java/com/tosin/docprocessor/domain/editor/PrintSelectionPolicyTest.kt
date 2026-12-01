package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.editor.PrintSelectionPolicy.Point
import com.tosin.docprocessor.domain.editor.PrintSelectionPolicy.Range
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-C32 print-preview selection policy coverage. */
class PrintSelectionPolicyTest {

    private val order = mapOf("a" to 0, "b" to 1, "c" to 2)

    @Test
    fun `ordered normalizes backward drags`() {
        val forward = PrintSelectionPolicy.ordered(Point("a", 2), Point("b", 5), order)
        assertEquals(Point("a", 2), forward.start)
        assertEquals(Point("b", 5), forward.end)

        val backward = PrintSelectionPolicy.ordered(Point("c", 1), Point("a", 3), order)
        assertEquals(Point("a", 3), backward.start)
        assertEquals(Point("c", 1), backward.end)
    }

    @Test
    fun `ordered handles same-element and collapsed points`() {
        val r = PrintSelectionPolicy.ordered(Point("b", 7), Point("b", 2), order)
        assertEquals(Point("b", 2), r.start)
        assertEquals(Point("b", 7), r.end)
        assertTrue(PrintSelectionPolicy.isCollapsed(Range(Point("b", 2), Point("b", 2))))
        assertFalse(PrintSelectionPolicy.isCollapsed(r))
    }

    @Test
    fun `elementSlice extracts partial middle and full edges`() {
        val range = Range(Point("a", 2), Point("c", 3))
        // First element: tail only.
        assertEquals("cdef", PrintSelectionPolicy.elementSlice(range, "a", "abcdef"))
        // Middle element: whole text.
        assertEquals("middle", PrintSelectionPolicy.elementSlice(range, "b", "middle"))
        // Last element: head only.
        assertEquals("xyz", PrintSelectionPolicy.elementSlice(range, "c", "xyzuvw"))
        // Outside the range returns null only via intersects gating; slice of
        // an unrelated key falls into the middle branch by contract.
    }

    @Test
    fun `elementSlice single element substring`() {
        val range = Range(Point("b", 1), Point("b", 4))
        assertEquals("ell", PrintSelectionPolicy.elementSlice(range, "b", "hello"))
        // Reversed offsets clamp to empty.
        val empty = Range(Point("b", 4), Point("b", 1))
        assertEquals("", PrintSelectionPolicy.elementSlice(empty, "b", "hello"))
    }

    @Test
    fun `intersects respects document order`() {
        val range = Range(Point("a", 0), Point("b", 2))
        assertTrue(PrintSelectionPolicy.intersects(range, "a", order))
        assertTrue(PrintSelectionPolicy.intersects(range, "b", order))
        assertFalse(PrintSelectionPolicy.intersects(range, "c", order))
        assertFalse(PrintSelectionPolicy.intersects(range, "unknown", order))
    }

    @Test
    fun `joinText joins fragments with newlines`() {
        assertEquals("one\ntwo", PrintSelectionPolicy.joinText(listOf("one", "two")))
        assertEquals("one", PrintSelectionPolicy.joinText(listOf("one")))
        assertEquals("", PrintSelectionPolicy.joinText(emptyList()))
    }
}
