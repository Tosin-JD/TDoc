package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextRevision
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Caret typing-style resolution and text diffing (TODO6). */
class CaretStylePolicyTest {

    // --- typingSpan: boundary gravity ---

    @Test
    fun `typingSpan inside a run returns that run's style`() {
        val spans = listOf(
            TextSpan("Hello "),
            TextSpan("World", isBold = true, fontFamily = "Times New Roman", fontSize = 12f)
        )
        val style = CaretStylePolicy.typingSpan(spans, 8)
        assertTrue(style.isBold)
        assertEquals("Times New Roman", style.fontFamily)
        assertEquals(12f, style.fontSize ?: 0f, 0.001f)
        assertEquals("", style.text)
    }

    @Test
    fun `typingSpan at run boundary prefers the preceding run`() {
        val spans = listOf(TextSpan("AB", isBold = true), TextSpan("CD"))
        assertTrue(CaretStylePolicy.typingSpan(spans, 2).isBold)
        // offset 0 uses the following (first) run — which is the bold one here
        assertTrue(CaretStylePolicy.typingSpan(spans, 0).isBold)
    }

    @Test
    fun `typingSpan at offset zero uses first run and at end uses last run`() {
        val spans = listOf(TextSpan("AB", isBold = true), TextSpan("CD", isItalic = true))
        assertTrue(CaretStylePolicy.typingSpan(spans, 0).isBold)
        val end = CaretStylePolicy.typingSpan(spans, 4)
        assertTrue(end.isItalic)
        assertFalse(end.isBold)
    }

    @Test
    fun `typingSpan skips empty spans`() {
        val spans = listOf(TextSpan(""), TextSpan("AB", isBold = true), TextSpan(""))
        assertTrue(CaretStylePolicy.typingSpan(spans, 1).isBold)
        assertTrue(CaretStylePolicy.typingSpan(spans, 2).isBold)
    }

    @Test
    fun `typingSpan on empty input returns blank span`() {
        val style = CaretStylePolicy.typingSpan(emptyList(), 3)
        assertEquals("", style.text)
        assertFalse(style.isBold)
    }

    @Test
    fun `typingSpan strips richInline payload but keeps range metadata`() {
        val link = HyperlinkInfo(address = "https://example.com")
        val spans = listOf(
            TextSpan(
                "link", hyperlink = link,
                revision = TextRevision(TextRevision.Kind.INSERTION),
                richInline = null
            )
        )
        val style = CaretStylePolicy.typingSpan(spans, 2)
        assertEquals(link, style.hyperlink)
        assertEquals(TextRevision.Kind.INSERTION, style.revision?.kind)
    }

    // --- typingSpan: pending format ---

    @Test
    fun `typingSpan applies pending patch over caret style`() {
        val spans = listOf(TextSpan("plain"))
        val style = CaretStylePolicy.typingSpan(
            spans, 2, CharacterFormat(bold = true), clearFirst = false
        )
        assertTrue(style.isBold)
    }

    @Test
    fun `typingSpan pending patch can toggle off inherited bold`() {
        val spans = listOf(TextSpan("bold", isBold = true))
        val style = CaretStylePolicy.typingSpan(
            spans, 2, CharacterFormat(bold = false), clearFirst = false
        )
        assertFalse(style.isBold)
    }

    @Test
    fun `typingSpan clear-first then patch`() {
        val spans = listOf(
            TextSpan("styled", isBold = true, fontFamily = "Calibri", fontSize = 14f)
        )
        val cleared = CaretStylePolicy.typingSpan(spans, 3, null, clearFirst = true)
        assertFalse(cleared.isBold)
        assertNull(cleared.fontFamily)
        assertNull(cleared.fontSize)

        val patched = CaretStylePolicy.typingSpan(
            spans, 3,
            CharacterFormat(bold = true, fontSizePoints = CharacterValue.Set(20f)),
            clearFirst = true
        )
        assertTrue(patched.isBold)
        assertEquals(20f, patched.fontSize ?: 0f, 0.001f)
        assertNull(patched.fontFamily)
    }

    // --- editRange ---

    @Test
    fun `editRange detects pure insertion at end`() {
        val edit = CaretStylePolicy.editRange("hello", "hello!")
        assertEquals(CaretStylePolicy.EditRange(5, 5, 5, 6), edit)
    }

    @Test
    fun `editRange detects mid-text insertion`() {
        val edit = CaretStylePolicy.editRange("Hello World", "Hello Wor!ld")
        assertEquals(CaretStylePolicy.EditRange(9, 9, 9, 10), edit)
    }

    @Test
    fun `editRange detects deletion`() {
        val edit = CaretStylePolicy.editRange("abc", "ac")
        assertEquals(CaretStylePolicy.EditRange(1, 2, 1, 1), edit)
    }

    @Test
    fun `editRange detects replacement`() {
        val edit = CaretStylePolicy.editRange("hello world", "hello there")
        assertEquals(CaretStylePolicy.EditRange(6, 11, 6, 11), edit)
    }

    @Test
    fun `editRange returns null for identical texts`() {
        assertNull(CaretStylePolicy.editRange("same", "same"))
    }

    @Test
    fun `editRange handles composition-style shrinking and regrowth`() {
        // IME: committed "nih" replaced by longer composition then committed.
        val edit = CaretStylePolicy.editRange("say nih", "say nih2")
        assertEquals(CaretStylePolicy.EditRange(7, 7, 7, 8), edit)
        val shrink = CaretStylePolicy.editRange("say nih2", "say ni")
        assertEquals(CaretStylePolicy.EditRange(6, 8, 6, 6), shrink)
    }

    // --- refineCaret ---

    @Test
    fun `refineCaret disambiguates repeated characters`() {
        val diff = CaretStylePolicy.editRange("aa", "aaa")!!
        // Diff alone reports the insertion at the end; caret at 1 means start.
        val refined = CaretStylePolicy.refineCaret(diff, "aa", "aaa", caretAfter = 1)
        assertEquals(CaretStylePolicy.EditRange(0, 0, 0, 1), refined)
    }

    @Test
    fun `refineCaret rejects caret that does not reproduce the text`() {
        val diff = CaretStylePolicy.editRange("ab", "acb")!!
        val refined = CaretStylePolicy.refineCaret(diff, "ab", "acb", caretAfter = 99)
        assertEquals(diff, refined)
    }

    @Test
    fun `refineCaret ignores non-insertion edits`() {
        val diff = CaretStylePolicy.editRange("abc", "axc")!!
        assertEquals(diff, CaretStylePolicy.refineCaret(diff, "abc", "axc", caretAfter = 2))
    }
}
