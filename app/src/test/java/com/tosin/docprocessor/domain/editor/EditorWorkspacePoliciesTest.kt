package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.DocumentDiffPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Domain-policy coverage for editor workspace features. */
class EditorWorkspacePoliciesTest {

    private fun para(text: String, id: String? = null) =
        DocumentElement.Paragraph(
            id = id ?: java.util.UUID.randomUUID().toString(),
            spans = listOf(TextSpan(text))
        )

    // --- DocumentEditCommands.moveBlock ---

    @Test
    fun `moveBlock reorders elements and rejects bad indices`() {
        val base = listOf(para("a"), para("b"), para("c"))
        val moved = DocumentEditCommands.moveBlock(base, 0, 2)
        assertEquals(listOf("b", "c", "a"), moved.map { (it as DocumentElement.Paragraph).spans[0].text })
        assertEquals(base, DocumentEditCommands.moveBlock(base, 0, 9))
        assertEquals(base, DocumentEditCommands.moveBlock(base, 1, 1))
    }

    // --- LinkPolicy (WF-B19) ---

    @Test
    fun `link policy only allows http urls`() {
        assertTrue(LinkPolicy.isOpenableHttpUrl("https://example.com"))
        assertTrue(LinkPolicy.isOpenableHttpUrl("http://example.com"))
        assertFalse(LinkPolicy.isOpenableHttpUrl("file:///etc/passwd"))
        assertFalse(LinkPolicy.isOpenableHttpUrl("javascript:alert(1)"))
        assertFalse(LinkPolicy.isOpenableHttpUrl(null))

        val spans = listOf(
            TextSpan("safe", hyperlink = HyperlinkInfo(address = "https://ok.com")),
            TextSpan("bad", hyperlink = HyperlinkInfo(address = "file:///x"))
        )
        assertEquals("https://ok.com", LinkPolicy.firstOpenableUrl(spans))
    }

    // --- DocumentDiffPolicy (WF-B23) ---

    @Test
    fun `diff reports added removed and changed paragraphs`() {
        val left = listOf(para("same"), para("old"), para("gone"))
        val right = listOf(para("same"), para("new"), para("extra"))
        val result = DocumentDiffPolicy.compare(left, right)
        assertTrue(result.hasDifferences)
        assertTrue(result.rows.any { it.kind == DocumentDiffPolicy.DiffKind.ADDED })
        assertTrue(result.rows.any { it.kind == DocumentDiffPolicy.DiffKind.REMOVED })
        assertTrue(result.rows.any { it.kind == DocumentDiffPolicy.DiffKind.SAME })
    }

    @Test
    fun `diff identical documents have no differences`() {
        val docs = listOf(para("a"), para("b"))
        val result = DocumentDiffPolicy.compare(docs, docs)
        assertFalse(result.hasDifferences)
        assertTrue(result.rows.all { it.kind == DocumentDiffPolicy.DiffKind.SAME })
    }

    // --- FormattingMarksPolicy (WF-B27) ---

    @Test
    fun `formatting marks toggle whitespace glyphs`() {
        assertEquals("", FormattingMarksPolicy.paragraphSuffix(false))
        assertEquals("¶", FormattingMarksPolicy.paragraphSuffix(true))
        assertEquals("a b", FormattingMarksPolicy.markWhitespace("a b", false))
        assertTrue(FormattingMarksPolicy.markWhitespace("a\tb", true).contains("→"))
    }

    // --- EditorShortcutPolicy (WF-B30) ---

    @Test
    fun `shortcut policy maps ctrl combos`() {
        assertEquals(
            EditorShortcutPolicy.ShortcutAction.SAVE,
            EditorShortcutPolicy.resolve(EditorShortcutPolicy.KEY_S, ctrl = true, meta = false, shift = false)
        )
        assertEquals(
            EditorShortcutPolicy.ShortcutAction.SAVE_AS,
            EditorShortcutPolicy.resolve(EditorShortcutPolicy.KEY_S, ctrl = true, meta = false, shift = true)
        )
        assertEquals(
            EditorShortcutPolicy.ShortcutAction.REDO,
            EditorShortcutPolicy.resolve(EditorShortcutPolicy.KEY_Z, ctrl = true, meta = false, shift = true)
        )
        assertEquals(
            EditorShortcutPolicy.ShortcutAction.NONE,
            EditorShortcutPolicy.resolve(EditorShortcutPolicy.KEY_S, ctrl = false, meta = false, shift = false)
        )
        assertEquals(
            EditorShortcutPolicy.ShortcutAction.EXIT_EDIT_MODE,
            EditorShortcutPolicy.resolve(EditorShortcutPolicy.KEY_ESCAPE, ctrl = false, meta = false, shift = false)
        )
    }

    // --- AdaptiveLayoutPolicy (WF-B32) ---

    @Test
    fun `adaptive layout breakpoints`() {
        assertEquals(
            AdaptiveLayoutPolicy.EditorLayout.COMPACT,
            AdaptiveLayoutPolicy.resolve(600f)
        )
        assertEquals(
            AdaptiveLayoutPolicy.EditorLayout.MEDIUM,
            AdaptiveLayoutPolicy.resolve(900f)
        )
        assertEquals(
            AdaptiveLayoutPolicy.EditorLayout.EXPANDED,
            AdaptiveLayoutPolicy.resolve(1300f)
        )
        assertTrue(AdaptiveLayoutPolicy.showsPersistentPane(AdaptiveLayoutPolicy.EditorLayout.EXPANDED))
    }

    // --- StylusInputPolicy (WF-B31) ---

    @Test
    fun `stylus policy classifies tool types`() {
        assertTrue(StylusInputPolicy.isStylus(StylusInputPolicy.TOOL_TYPE_STYLUS))
        assertTrue(StylusInputPolicy.isEraser(StylusInputPolicy.TOOL_TYPE_ERASER))
        assertFalse(StylusInputPolicy.isStylus(1)) // finger
        assertTrue(StylusInputPolicy.singleTapActivatesEdit(isStylus = true, isEditable = true))
        assertFalse(StylusInputPolicy.singleTapActivatesEdit(isStylus = false, isEditable = true))
    }
}
