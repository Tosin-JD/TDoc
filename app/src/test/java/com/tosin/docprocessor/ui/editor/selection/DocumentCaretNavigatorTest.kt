package com.tosin.docprocessor.ui.editor.selection

import androidx.compose.ui.input.key.Key
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentCaretNavigatorTest {

    private fun blocks() = CrossSelectionPolicy.textBlocks(
        listOf(
            DocumentElement.Paragraph(id = "p1", spans = listOf(TextSpan("aaa"))),
            DocumentElement.SectionHeader(id = "h1", text = "Head"),
            DocumentElement.Paragraph(id = "p2", spans = listOf(TextSpan("bbb")))
        )
    )

    private fun action(
        key: Key,
        shift: Boolean = false,
        ctrl: Boolean = false,
        elementId: String = "p1",
        offset: Int = 0,
        length: Int = 3,
        firstLine: Boolean = true,
        lastLine: Boolean = false,
        collapsed: Boolean = true,
        selection: DocumentSelection? = null
    ) = DocumentCaretNavigator.actionFor(
        key = key,
        shiftPressed = shift,
        ctrlOrMetaPressed = ctrl,
        elementId = elementId,
        contentOffset = offset,
        contentLength = length,
        kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
        isFirstLine = firstLine,
        isLastLine = lastLine,
        fieldSelectionCollapsed = collapsed,
        selection = selection,
        blocks = blocks()
    )

    @Test
    fun `arrow right at content end moves to next block start`() {
        val result = action(Key.DirectionRight, elementId = "p1", offset = 3)
        assertTrue(result is DocumentCaretNavigator.Action.PlaceCaret)
        val caret = result as DocumentCaretNavigator.Action.PlaceCaret
        assertEquals("h1", caret.elementId)
        assertEquals(0, caret.offset)
        assertEquals(DocumentSelection.Kind.HEADING_TEXT, caret.kind)
    }

    @Test
    fun `arrow left at content start moves to previous block end`() {
        val result = action(Key.DirectionLeft, elementId = "p2", offset = 0, length = 3)
        assertTrue(result is DocumentCaretNavigator.Action.PlaceCaret)
        val caret = result as DocumentCaretNavigator.Action.PlaceCaret
        assertEquals("h1", caret.elementId)
        assertEquals(4, caret.offset)
    }

    @Test
    fun `arrow right inside content is not handled`() {
        assertNull(action(Key.DirectionRight, elementId = "p1", offset = 1))
    }

    @Test
    fun `arrow at document edges returns null`() {
        // p1 is first block: Left at 0 has no previous.
        assertNull(action(Key.DirectionLeft, elementId = "p1", offset = 0))
        // p2 is last block: Right at end has no next.
        assertNull(
            action(Key.DirectionRight, elementId = "p2", offset = 3, length = 3)
        )
    }

    @Test
    fun `arrow up on first line crosses to previous block`() {
        val result = action(
            Key.DirectionUp, elementId = "h1", offset = 2, length = 4,
            firstLine = true
        )
        assertTrue(result is DocumentCaretNavigator.Action.PlaceCaret)
        assertEquals("p1", (result as DocumentCaretNavigator.Action.PlaceCaret).elementId)
    }

    @Test
    fun `arrow down on last line crosses to next block`() {
        val result = action(
            Key.DirectionDown, elementId = "p1", offset = 1, length = 3,
            firstLine = false, lastLine = true
        )
        assertTrue(result is DocumentCaretNavigator.Action.PlaceCaret)
        assertEquals("h1", (result as DocumentCaretNavigator.Action.PlaceCaret).elementId)
    }

    @Test
    fun `ctrl home jumps to document start`() {
        val result = action(Key.MoveHome, ctrl = true, elementId = "p2", offset = 2)
        assertTrue(result is DocumentCaretNavigator.Action.PlaceCaret)
        val caret = result as DocumentCaretNavigator.Action.PlaceCaret
        assertEquals("p1", caret.elementId)
        assertEquals(0, caret.offset)
    }

    @Test
    fun `ctrl end jumps to document end`() {
        val result = action(Key.MoveEnd, ctrl = true, elementId = "p1", offset = 0)
        assertTrue(result is DocumentCaretNavigator.Action.PlaceCaret)
        val caret = result as DocumentCaretNavigator.Action.PlaceCaret
        assertEquals("p2", caret.elementId)
        assertEquals(3, caret.offset)
    }

    @Test
    fun `home without ctrl is not handled`() {
        assertNull(action(Key.MoveHome, elementId = "p1", offset = 1))
        assertNull(action(Key.MoveEnd, elementId = "p1", offset = 1))
    }

    @Test
    fun `shift arrow at boundary extends selection`() {
        val result = action(
            Key.DirectionRight, shift = true, elementId = "p1", offset = 3
        )
        assertTrue(result is DocumentCaretNavigator.Action.Extend)
        val extend = result as DocumentCaretNavigator.Action.Extend
        assertEquals("p1", extend.anchor.elementId)
        assertEquals(3, extend.anchor.offset)
        assertEquals("h1", extend.focus.elementId)
        assertEquals(0, extend.focus.offset)
    }

    @Test
    fun `shift arrow inside content is not handled`() {
        assertNull(action(Key.DirectionRight, shift = true, elementId = "p1", offset = 1))
    }

    @Test
    fun `non-collapsed field selection without shift defers to native`() {
        assertNull(
            action(
                Key.DirectionRight, elementId = "p1", offset = 3,
                collapsed = false
            )
        )
    }

    @Test
    fun `unknown element returns null`() {
        assertNull(action(Key.DirectionRight, elementId = "missing", offset = 0))
    }

    @Test
    fun `navigation key set covers arrows and move keys`() {
        assertTrue(DocumentCaretNavigator.isNavigationKey(Key.DirectionLeft))
        assertTrue(DocumentCaretNavigator.isNavigationKey(Key.DirectionRight))
        assertTrue(DocumentCaretNavigator.isNavigationKey(Key.DirectionUp))
        assertTrue(DocumentCaretNavigator.isNavigationKey(Key.DirectionDown))
        assertTrue(DocumentCaretNavigator.isNavigationKey(Key.MoveHome))
        assertTrue(DocumentCaretNavigator.isNavigationKey(Key.MoveEnd))
        assertTrue(!DocumentCaretNavigator.isNavigationKey(Key.Enter))
    }
}

class SelectionRenderAuthorityPolicyTest {

    @Test
    fun `null and collapsed selections use native field`() {
        assertEquals(
            SelectionRenderAuthority.NATIVE_FIELD,
            SelectionRenderAuthorityPolicy.forSelection(null, "p1")
        )
        assertEquals(
            SelectionRenderAuthority.NATIVE_FIELD,
            SelectionRenderAuthorityPolicy.forSelection(
                DocumentSelection("p1", 1, 1), "p1"
            )
        )
    }

    @Test
    fun `single range on active element uses native field`() {
        assertEquals(
            SelectionRenderAuthority.NATIVE_FIELD,
            SelectionRenderAuthorityPolicy.forSelection(
                DocumentSelection("p1", 0, 3), "p1"
            )
        )
    }

    @Test
    fun `range on another element uses overlay`() {
        assertEquals(
            SelectionRenderAuthority.OVERLAY_ALL,
            SelectionRenderAuthorityPolicy.forSelection(
                DocumentSelection("h1", 0, 3, DocumentSelection.Kind.HEADING_TEXT), "p1"
            )
        )
    }

    @Test
    fun `parts always use overlay`() {
        val parts = DocumentSelection.Parts(
            listOf(
                DocumentSelection("p1", 0, 2),
                DocumentSelection("p2", 0, 2)
            )
        )
        assertEquals(
            SelectionRenderAuthority.OVERLAY_ALL,
            SelectionRenderAuthorityPolicy.forSelection(parts, "p1")
        )
    }

    @Test
    fun `single range on field-less element uses overlay`() {
        // Headings have no IME field: even a single-element Range must be
        // painted by the overlay.
        assertEquals(
            SelectionRenderAuthority.OVERLAY_ALL,
            SelectionRenderAuthorityPolicy.forSelection(
                DocumentSelection("h1", 0, 3, DocumentSelection.Kind.HEADING_TEXT),
                "h1",
                activeElementHasField = false
            )
        )
    }

    @Test
    fun `degenerate single part parts treated as range`() {
        val parts = DocumentSelection.Parts(listOf(DocumentSelection("p1", 0, 2)))
        assertEquals(
            SelectionRenderAuthority.NATIVE_FIELD,
            SelectionRenderAuthorityPolicy.forSelection(parts, "p1")
        )
    }
}
