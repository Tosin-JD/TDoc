package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextRevision
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Span-preserving edit commit (TODO6): typed text inherits document run
 * style at the caret; authored fields (font slots, theme colours, rich
 * payloads) are never rebuilt from resolved display `SpanStyle`s.
 */
class AnnotatedStringMappersToTextSpansTest {

    private fun text(spans: List<TextSpan>): String = spans.joinToString("") { it.text }

    // --- mid-run inheritance ---

    @Test
    fun `typed text inside a run inherits the full authored run style`() {
        val link = HyperlinkInfo(address = "https://example.com")
        val source = listOf(
            TextSpan("Hello "),
            TextSpan(
                "World",
                isBold = true,
                isItalic = true,
                isUnderline = true,
                isStrikethrough = true,
                fontFamily = "Times New Roman",
                fontHAnsi = "Times New Roman",
                fontSize = 12f,
                color = "C00000",
                highlightColor = "FFFF00",
                shading = Shading(fill = "D9E2F3"),
                language = "en-US",
                hyperlink = link,
                revision = TextRevision(TextRevision.Kind.INSERTION),
                characterStyleId = "Strong"
            )
        )

        // Insert "!" inside "World" (between "Wor" and "ld").
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("Hello Wor!ld"), source
        )

        // Same style throughout "World" merges into a single run.
        assertEquals(listOf("Hello ", "Wor!ld"), result.map { it.text })
        val typed = result[1]
        assertTrue(typed.isBold)
        assertTrue(typed.isItalic)
        assertTrue(typed.isUnderline)
        assertTrue(typed.isStrikethrough)
        assertEquals("Times New Roman", typed.fontFamily)
        assertEquals("Times New Roman", typed.fontHAnsi)
        assertEquals(12f, typed.fontSize ?: 0f, 0.001f)
        assertEquals("C00000", typed.color)
        assertEquals("FFFF00", typed.highlightColor)
        assertEquals(Shading(fill = "D9E2F3"), typed.shading)
        assertEquals("en-US", typed.language)
        assertEquals(link, typed.hyperlink)
        assertEquals(TextRevision.Kind.INSERTION, typed.revision?.kind)
        assertEquals("Strong", typed.characterStyleId)
    }

    // --- boundary gravity ---

    @Test
    fun `typing at a run boundary continues the preceding run`() {
        val source = listOf(TextSpan("AB", isBold = true), TextSpan("CD"))
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("ABxCD"), source
        )
        assertEquals(listOf("ABx", "CD"), result.map { it.text })
        assertTrue(result[0].isBold)
        assertFalse(result[1].isBold)
    }

    @Test
    fun `typing at start of text uses the first run`() {
        val source = listOf(TextSpan("AB", isBold = true), TextSpan("CD"))
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("xABCD"), source
        )
        assertEquals(listOf("xAB", "CD"), result.map { it.text })
        assertTrue(result[0].isBold)
    }

    @Test
    fun `typing at end of text uses the last run`() {
        val source = listOf(TextSpan("AB"), TextSpan("CD", isBold = true))
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("ABCDx"), source
        )
        assertEquals(listOf("AB", "CDx"), result.map { it.text })
        assertFalse(result[0].isBold)
        assertTrue(result[1].isBold)
    }

    // --- replacement / neighbour isolation ---

    @Test
    fun `selection replacement styles inserted text at the caret run only`() {
        val source = listOf(
            TextSpan("Hello "),
            TextSpan("World", isBold = true, hyperlink = HyperlinkInfo(address = "https://x"))
        )
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("Hello there"), source
        )
        // "there" inherits the plain "Hello " run and merges with it.
        assertEquals("Hello there", text(result))
        val merged = result.single()
        assertFalse(merged.isBold)
        assertNull(merged.hyperlink)
        assertTrue(result.none { it.hyperlink != null })
    }

    @Test
    fun `inserted text does not leak neighbour link or revision metadata`() {
        val source = listOf(
            TextSpan("AAA"),
            TextSpan(
                "BBB", hyperlink = HyperlinkInfo(address = "https://x"),
                revision = TextRevision(TextRevision.Kind.INSERTION),
                characterStyleId = "Hyperlink"
            ),
            TextSpan("CCC")
        )
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("AAxABBBCCC"), source
        )
        assertEquals("AAxABBBCCC", text(result))
        // "x" sits inside the first plain run and inherits only its style.
        val inserted = result.first { it.text.contains('x') }
        assertNull(inserted.hyperlink)
        assertNull(inserted.revision)
        assertNull(inserted.characterStyleId)
        // The untouched link run is preserved verbatim.
        val linkRun = result.first { it.text == "BBB" }
        assertEquals("https://x", linkRun.hyperlink?.address)
        assertEquals(TextRevision.Kind.INSERTION, linkRun.revision?.kind)
        assertEquals("Hyperlink", linkRun.characterStyleId)
    }

    // --- pending toolbar format ---

    @Test
    fun `pending patch applies to typed text`() {
        val source = listOf(TextSpan("plain"))
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("plain!"), source,
            pendingPatch = CharacterFormat(bold = true)
        )
        val typed = result.last()
        assertEquals("!", typed.text)
        assertTrue(typed.isBold)
    }

    @Test
    fun `pending clear formatting strips inherited run style`() {
        val source = listOf(
            TextSpan("styled", isBold = true, fontFamily = "Calibri", fontSize = 14f)
        )
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("styled!"), source, pendingClearFormatting = true
        )
        val typed = result.last()
        assertEquals("!", typed.text)
        assertFalse(typed.isBold)
        assertNull(typed.fontFamily)
        assertNull(typed.fontSize)
    }

    @Test
    fun `pending clear plus patch produces cleared then patched style`() {
        val source = listOf(TextSpan("styled", isBold = true, fontFamily = "Calibri"))
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("styled!"), source,
            pendingPatch = CharacterFormat(
                bold = true,
                fontSizePoints = CharacterValue.Set(20f)
            ),
            pendingClearFormatting = true
        )
        val typed = result.last()
        assertTrue(typed.isBold)
        assertEquals(20f, typed.fontSize ?: 0f, 0.001f)
        assertNull(typed.fontFamily)
    }

    // --- IME / autocorrect sequences ---

    @Test
    fun `composition updates keep inserted text in the caret run`() {
        val source = listOf(TextSpan("say "), TextSpan("nih", isBold = true))
        // Step 1: composition inserts "n" before committed "nih" -> "say nnih"
        val step1 = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("say nnih"), source
        )
        // Step 2: composition grows -> "say nihnih"
        val step2 = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("say nihnih"), step1
        )
        // Step 3: commit replaces composition with "" -> "say nih"
        val step3 = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("say nih"), step2
        )
        assertEquals("say nih", text(step3))
        // Every inserted character stayed inside the bold run's style.
        assertEquals("nih", step3.filter { it.isBold }.joinToString("") { it.text })
    }

    @Test
    fun `caret disambiguates insertion among repeated characters`() {
        // "aa" = plain "a" + bold "a". Typing another "a" at offset 0 yields
        // "aaa"; the raw diff reports the insertion at the end, but the caret
        // (after = 1) pins it to the start so it keeps the plain style.
        val source = listOf(TextSpan("a"), TextSpan("a", isBold = true))
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("aaa"), source, caretOffset = 1
        )
        assertEquals("aaa", text(result))
        assertEquals(listOf("aa", "a"), result.map { it.text })
        assertFalse(result[0].isBold)
        assertTrue(result[1].isBold)
    }

    // --- list label ---

    @Test
    fun `list label prefix is stripped before diffing`() {
        val source = listOf(TextSpan("Item"))
        // Field shows "1. Item"; user appends "x" -> "1. Itemx".
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("1. Itemx"), source, listLabel = "1."
        )
        assertEquals(listOf("Itemx"), result.map { it.text })
    }

    // --- no-op ---

    @Test
    fun `unchanged text returns the original span list`() {
        val source = listOf(TextSpan("same"))
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("same"), source
        )
        assertSame(source, result)
    }

    @Test
    fun `resolved spanStyles on the input are ignored`() {
        // Even if the platform hands back styled spans (IME/autofill), the
        // model only trusts the plain-text diff.
        val source = listOf(TextSpan("hi", fontSize = 11f))
        val styled = androidx.compose.ui.text.buildAnnotatedString {
            withStyle(androidx.compose.ui.text.SpanStyle(fontSize = 30.sp)) {
                append("hi!")
            }
        }
        val result = AnnotatedStringMappers.toTextSpans(styled, source)
        // "!" inherits the document run's 11pt size and merges into one run.
        val merged = result.single()
        assertEquals("hi!", merged.text)
        assertEquals(11f, merged.fontSize ?: 0f, 0.001f)
    }
}
