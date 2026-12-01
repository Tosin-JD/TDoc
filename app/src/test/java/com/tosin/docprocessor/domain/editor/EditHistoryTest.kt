package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHistoryTest {

    private var fakeNow = 0L

    private fun history(
        maxSteps: Int = 100,
        coalesceWindowMs: Long = 1_000L
    ) = EditHistory(
        maxSteps = maxSteps,
        coalesceWindowMs = coalesceWindowMs,
        now = { fakeNow }
    )

    private fun para(id: String, text: String) =
        DocumentElement.Paragraph(id = id, spans = listOf(TextSpan(text)))

    private fun docs(vararg texts: String): List<DocumentElement> =
        texts.mapIndexed { index, text -> para("p$index", text) }

    private fun textOf(elements: List<DocumentElement>): String =
        elements.joinToString("|") { (it as DocumentElement.Paragraph).spans.joinToString("") { s -> s.text } }

    @Test
    fun `LIFO undo and redo restore prior states`() {
        val h = history()
        val s0 = docs("a")
        val s1 = docs("ab")
        val s2 = docs("abc")

        h.recordBefore(s0, "type")
        h.recordBefore(s1, "type")
        assertTrue(h.canUndo)
        assertFalse(h.canRedo)

        val undone1 = h.undo(s2)!!
        assertEquals("ab", textOf(undone1))
        assertTrue(h.canUndo)
        assertTrue(h.canRedo)

        val undone0 = h.undo(undone1)!!
        assertEquals("a", textOf(undone0))
        assertFalse(h.canUndo)
        assertTrue(h.canRedo)

        val redone1 = h.redo(undone0)!!
        assertEquals("ab", textOf(redone1))
        val redone2 = h.redo(redone1)!!
        assertEquals("abc", textOf(redone2))
        assertTrue(h.canUndo)
        assertFalse(h.canRedo)
    }

    @Test
    fun `undo with empty stack returns null`() {
        val h = history()
        assertNull(h.undo(docs("x")))
        assertFalse(h.canUndo)
    }

    @Test
    fun `redo with empty stack returns null`() {
        val h = history()
        assertNull(h.redo(docs("x")))
        assertFalse(h.canRedo)
    }

    @Test
    fun `new edit after undo clears redo`() {
        val h = history()
        val s0 = docs("a")
        val s1 = docs("ab")
        val s2 = docs("abc")

        h.recordBefore(s0, "type")
        h.recordBefore(s1, "type")
        h.undo(s2)
        assertTrue(h.canRedo)

        val branched = docs("abX")
        h.recordBefore(docs("ab"), "type")
        assertFalse(h.canRedo)
        assertNull(h.redo(branched))

        val restored = h.undo(branched)!!
        assertEquals("ab", textOf(restored))
    }

    @Test
    fun `capacity eviction drops oldest undo entries`() {
        val h = history(maxSteps = 3)
        val states = (0..4).map { docs("v$it") }

        for (i in 0 until 4) {
            fakeNow = i * 10_000L
            h.recordBefore(states[i], "edit-$i")
        }
        // Stack holds pre-states for edits into v1,v2,v3,v4 → oldest (v0) dropped.
        assertTrue(h.canUndo)

        val u3 = h.undo(states[4])!!
        assertEquals("v3", textOf(u3))
        val u2 = h.undo(u3)!!
        assertEquals("v2", textOf(u2))
        val u1 = h.undo(u2)!!
        assertEquals("v1", textOf(u1))
        assertNull(h.undo(u1)) // v0 was evicted
    }

    @Test
    fun `fifty keystrokes with same coalesce key yield one undo step`() {
        val h = history()
        var current = docs("")
        repeat(50) { i ->
            fakeNow = i * 10L // well inside the window
            h.recordBefore(current, "type", coalesceKey = "text:p0")
            current = docs("x".repeat(i + 1))
        }

        assertTrue(h.canUndo)
        val restored = h.undo(current)!!
        assertEquals("", textOf(restored))
        assertFalse(h.canUndo)
    }

    @Test
    fun `coalesce key change starts a new undo step`() {
        val h = history()
        fakeNow = 0L
        h.recordBefore(docs("a"), "type", coalesceKey = "text:p0")
        fakeNow = 50L
        h.recordBefore(docs("ab"), "type", coalesceKey = "text:p1")

        val afterSecond = docs("ab!")
        val firstUndo = h.undo(afterSecond)!!
        assertEquals("ab", textOf(firstUndo))
        val secondUndo = h.undo(firstUndo)!!
        assertEquals("a", textOf(secondUndo))
        assertFalse(h.canUndo)
    }

    @Test
    fun `coalesce window expiry starts a new undo step`() {
        val h = history(coalesceWindowMs = 1_000L)
        fakeNow = 0L
        h.recordBefore(docs("a"), "type", coalesceKey = "text:p0")
        fakeNow = 999L
        h.recordBefore(docs("ab"), "type", coalesceKey = "text:p0") // still coalesced
        fakeNow = 999L + 1_000L // window expired since last coalesced stamp
        h.recordBefore(docs("abc"), "type", coalesceKey = "text:p0")

        val after = docs("abcd")
        val first = h.undo(after)!!
        assertEquals("abc", textOf(first))
        val second = h.undo(first)!!
        assertEquals("a", textOf(second))
        assertFalse(h.canUndo)
    }

    @Test
    fun `null coalesce key never merges with prior burst`() {
        val h = history()
        fakeNow = 0L
        h.recordBefore(docs("a"), "type", coalesceKey = "text:p0")
        fakeNow = 10L
        h.recordBefore(docs("ab"), "paste", coalesceKey = null)

        val after = docs("ab!")
        assertEquals("ab", textOf(h.undo(after)!!))
        assertEquals("a", textOf(h.undo(docs("ab"))!!))
    }

    @Test
    fun `undo then edit clears redo branch`() {
        val h = history()
        h.recordBefore(docs("a"), "type")
        h.recordBefore(docs("ab"), "type")
        val afterUndo = h.undo(docs("abc"))!!
        assertTrue(h.canRedo)

        h.recordBefore(afterUndo, "type", coalesceKey = "text:p0")
        assertFalse(h.canRedo)
        assertEquals("ab", textOf(h.undo(docs("abZ"))!!))
    }

    @Test
    fun `clear resets undo redo and coalesce state`() {
        val h = history()
        fakeNow = 0L
        h.recordBefore(docs("a"), "type", coalesceKey = "text:p0")
        h.undo(docs("ab"))
        assertTrue(h.canRedo)

        h.clear()
        assertFalse(h.canUndo)
        assertFalse(h.canRedo)
        assertNull(h.undo(docs("x")))
        assertNull(h.redo(docs("x")))

        // Coalesce markers cleared: next record pushes even with same key soon after.
        fakeNow = 5L
        h.recordBefore(docs("z"), "type", coalesceKey = "text:p0")
        assertTrue(h.canUndo)
        assertEquals("z", textOf(h.undo(docs("zz"))!!))
    }

    @Test
    fun `rolling coalesce window refreshes on each keystroke`() {
        val h = history(coalesceWindowMs = 1_000L)
        var current = docs("")
        // Each keystroke 900ms after the previous — still one step if window rolls.
        repeat(5) { i ->
            fakeNow = i * 900L
            h.recordBefore(current, "type", coalesceKey = "text:p0")
            current = docs("x".repeat(i + 1))
        }
        assertEquals("", textOf(h.undo(current)!!))
        assertFalse(h.canUndo)
    }
}
