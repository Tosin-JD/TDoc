package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.ui.input.key.Key
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.SelectionGranularityPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.ui.editor.selection.DocumentCaretNavigator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TODO10C C.7: fragment-aware caret navigation.
 *
 * Fixture: paragraph "p" (10 chars) split into fragment 0 `[0,4)` and
 * fragment 1 `[4,10)`; paragraph "q" (5 chars) follows. `blocks` is the
 * document-order block list `PrintLayout` builds via
 * `CrossSelectionPolicy.textBlocks`.
 */
class PrintCaretNavigatorTest {

    private val p = DocumentElement.Paragraph(
        id = "p", spans = listOf(TextSpan("abcdefghij"))
    )
    private val q = DocumentElement.Paragraph(
        id = "q", spans = listOf(TextSpan("vwxyz"))
    )
    private val elements = listOf(p, q)
    private val blocks = CrossSelectionPolicy.textBlocks(elements)

    private fun action(
        key: Key,
        fragmentStart: Int,
        fragmentEnd: Int,
        contentOffset: Int,
        contentLength: Int = 10,
        elementId: String = "p",
        shift: Boolean = false,
        ctrl: Boolean = false,
        collapsed: Boolean = true,
        firstLine: Boolean = false,
        lastLine: Boolean = false,
        selection: DocumentSelection? = null
    ) = PrintCaretNavigator.actionFor(
        key = key,
        shiftPressed = shift,
        ctrlOrMetaPressed = ctrl,
        elementId = elementId,
        fragmentStart = fragmentStart,
        fragmentEnd = fragmentEnd,
        contentOffset = contentOffset,
        contentLength = contentLength,
        kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
        isFirstLine = firstLine,
        isLastLine = lastLine,
        fieldSelectionCollapsed = collapsed,
        selection = selection,
        blocks = blocks
    )

    // --- fragment-internal keys stay native ---

    @Test
    fun `arrow inside a fragment returns null for native handling`() {
        assertNull(action(Key.DirectionRight, 0, 4, 2))
        assertNull(action(Key.DirectionLeft, 4, 10, 6))
        assertNull(action(Key.DirectionDown, 0, 4, 2, lastLine = false))
        assertNull(action(Key.DirectionUp, 0, 4, 2, firstLine = false))
    }

    @Test
    fun `non-collapsed field selection without shift stays native`() {
        assertNull(
            action(Key.DirectionRight, 0, 4, 4, collapsed = false)
        )
    }

    // --- same-element fragment boundaries ---

    @Test
    fun `right arrow at fragment end places caret at shared logical boundary`() {
        // caret at logical 4 = end of frag0 / start of frag1. resolve()
        // assigns offset 4 to frag1, so the caret lands at frag1 start.
        val result = action(Key.DirectionRight, 0, 4, 4) as
                DocumentCaretNavigator.Action.PlaceCaret
        assertEquals("p", result.elementId)
        assertEquals(4, result.offset)
    }

    @Test
    fun `left arrow at fragment start steps to previous fragment`() {
        // caret at logical 4 = start of frag1 → target fragmentStart - 1 = 3,
        // inside frag0 one char before its end (TODO10A boundary rule).
        val result = action(Key.DirectionLeft, 4, 10, 4) as
                DocumentCaretNavigator.Action.PlaceCaret
        assertEquals("p", result.elementId)
        assertEquals(3, result.offset)
    }

    @Test
    fun `down arrow on last line crosses fragment boundary`() {
        val result = action(
            Key.DirectionDown, 0, 4, 4, lastLine = true
        ) as DocumentCaretNavigator.Action.PlaceCaret
        assertEquals(4, result.offset)
    }

    @Test
    fun `up arrow on first line crosses fragment boundary backward`() {
        val result = action(
            Key.DirectionUp, 4, 10, 4, firstLine = true
        ) as DocumentCaretNavigator.Action.PlaceCaret
        assertEquals(3, result.offset)
    }

    @Test
    fun `element end delegates to next block`() {
        // frag1 covers [4,10); caret at logical end of the element.
        val result = action(Key.DirectionRight, 4, 10, 10) as
                DocumentCaretNavigator.Action.PlaceCaret
        assertEquals("q", result.elementId)
        assertEquals(0, result.offset)
    }

    @Test
    fun `element start has no previous block`() {
        assertNull(action(Key.DirectionLeft, 0, 4, 0))
    }

    @Test
    fun `ctrl arrow stays native for field word-jump`() {
        assertNull(action(Key.DirectionRight, 0, 4, 4, ctrl = true))
    }

    @Test
    fun `line-level home end stay native`() {
        assertNull(action(Key.MoveHome, 0, 4, 4))
        assertNull(action(Key.MoveEnd, 0, 4, 4))
    }

    // --- Shift extension ---

    @Test
    fun `shift right at fragment end extends selection into next fragment`() {
        val result = action(Key.DirectionRight, 0, 4, 4, shift = true) as
                DocumentCaretNavigator.Action.Extend
        assertEquals(CrossSelectionPolicy.Anchor("p", 4), result.focus)
    }

    @Test
    fun `shift left at fragment start extends selection backward`() {
        val result = action(Key.DirectionLeft, 4, 10, 4, shift = true) as
                DocumentCaretNavigator.Action.Extend
        assertEquals(CrossSelectionPolicy.Anchor("p", 3), result.focus)
    }

    @Test
    fun `shift extension keeps document anchor from existing selection`() {
        val existing = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("p", 1, 4),
                DocumentSelection.Range("q", 0, 2)
            )
        )
        val result = action(
            Key.DirectionRight, 0, 4, 4, shift = true, selection = existing
        ) as DocumentCaretNavigator.Action.Extend
        // Forward extension anchors at the document-order selection start.
        assertEquals(CrossSelectionPolicy.Anchor("p", 1), result.anchor)
        assertEquals(CrossSelectionPolicy.Anchor("p", 4), result.focus)
    }

    // --- sanity: block list mirrors production construction ---

    @Test
    fun `blocks carry logical content lengths`() {
        assertEquals(
            listOf("p" to 10, "q" to 5),
            blocks.map { it.elementId to it.length }
        )
        assertTrue(
            SelectionGranularityPolicy.contentLength(p) == 10
        )
    }
}
