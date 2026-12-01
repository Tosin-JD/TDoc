package com.tosin.docprocessor.domain.model

import com.tosin.docprocessor.domain.editor.DocumentSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** TODO2 Phase 4: canvas-facing selection snapshot derived from editor state. */
class SelectionStateTest {

    @Test
    fun `empty state reports no selection and no cursor`() {
        assertTrue(SelectionState.Empty.isEmpty())
        assertFalse(SelectionState.Empty.intersects("p1"))
    }

    @Test
    fun `collapsed range carries a cursor position and intersects its block`() {
        val selection = DocumentSelection.Range("p1", start = 4, end = 4)
        val state = SelectionState.from(selection, activeEditingElementId = "p1")

        assertEquals(4, state.cursorPosition)
        assertEquals("p1", state.anchorElementId)
        assertTrue(state.intersects("p1"))
        assertFalse(state.isEmpty())
    }

    @Test
    fun `multi-part selection exposes every selected block id`() {
        val selection = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("p1", 0, 3),
                DocumentSelection.Range("p2", 1, 5)
            )
        )
        val state = SelectionState.from(selection)

        assertEquals(setOf("p1", "p2"), state.selectedElementIds)
        assertTrue(state.intersects("p2"))
        assertEquals(null, state.cursorPosition)
    }

    @Test
    fun `active editing id supplies an anchor when no explicit selection exists`() {
        val state = SelectionState.from(null, activeEditingElementId = "h1")

        assertEquals(setOf("h1"), state.selectedElementIds)
        assertEquals("h1", state.anchorElementId)
        assertEquals(null, state.cursorPosition)
    }
}
