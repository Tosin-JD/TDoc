package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-C16/C17/C18: paste policies, span codec, merge formatting. */
class PastePoliciesTest {

    private fun para(text: String) = DocumentElement.Paragraph(
        spans = listOf(TextSpan(text))
    )

    private fun paraText(element: DocumentElement): String =
        ((element as DocumentElement.Paragraph).spans).joinToString("") { it.text }

    // --- PlainTextPastePolicy (WF-C17) ---

    @Test
    fun `plain text normalizes CRLF and lone CR`() {
        assertEquals("a\nb\nc", PlainTextPastePolicy.normalize("a\r\nb\rc"))
    }

    @Test
    fun `plain text splits blocks on blank lines`() {
        val blocks = PlainTextPastePolicy.toBlocks("one\n\ntwo\n\n\nthree")
        assertEquals(3, blocks.size)
        assertEquals("one", blocks[0].plainText)
        assertEquals("two", blocks[1].plainText)
        assertEquals("three", blocks[2].plainText)
    }

    @Test
    fun `plain text keeps single newline as soft break inside block`() {
        val blocks = PlainTextPastePolicy.toBlocks("line1\nline2")
        assertEquals(1, blocks.size)
        assertEquals("line1\nline2", blocks[0].plainText)
    }

    @Test
    fun `plain text preserves tabs and unicode`() {
        val blocks = PlainTextPastePolicy.toBlocks("a\tb café")
        assertEquals("a\tb café", blocks.single().plainText)
    }

    @Test
    fun `plain text whitespace-only produces no blocks`() {
        assertTrue(PlainTextPastePolicy.toBlocks("  \n\n ").isEmpty())
        assertTrue(PlainTextPastePolicy.toBlocks("").isEmpty())
    }

    // --- PastePolicy.blocksFromClipboard ---

    @Test
    fun `clipboard blocks map to paste blocks and drop empties`() {
        val payload = SelectionSerializer.ClipboardPayload(
            plainText = "Hi",
            html = "",
            blocks = listOf(
                SelectionSerializer.Block(
                    "e1", DocumentSelection.Kind.PARAGRAPH_TEXT,
                    spans = listOf(TextSpan("Hi", isBold = true)), text = ""
                ),
                SelectionSerializer.Block(
                    "e2", DocumentSelection.Kind.PARAGRAPH_TEXT,
                    spans = null, text = "", headingLevel = 0
                )
            )
        )
        val blocks = PastePolicy.blocksFromClipboard(payload)
        assertEquals(1, blocks.size)
        assertTrue(blocks[0].contentSpans[0].isBold)
    }

    // --- PastePolicy.insertBlocks ---

    @Test
    fun `single paragraph block splices inline without splitting`() {
        val elements = listOf(para("Hello world"))
        val result = PastePolicy.insertBlocks(
            elements, elements[0].id, 5,
            listOf(PastePolicy.PasteBlock(spans = listOf(TextSpan("!"))))
        )!!
        assertEquals(1, result.elements.size)
        assertEquals("Hello! world", paraText(result.elements[0]))
        assertEquals(6, result.caretOffset)
    }

    @Test
    fun `multi-block paste splits and merges head and tail`() {
        val elements = listOf(para("Hello world"))
        val blocks = listOf(
            PastePolicy.PasteBlock(spans = listOf(TextSpan("AAA"))),
            PastePolicy.PasteBlock(spans = listOf(TextSpan("BBB")))
        )
        val result = PastePolicy.insertBlocks(elements, elements[0].id, 5, blocks)!!
        // Expect: "HelloAAA" para + "BBB world" para
        assertEquals(2, result.elements.size)
        assertEquals("HelloAAA", paraText(result.elements[0]))
        assertEquals("BBB world", paraText(result.elements[1]))
        assertEquals(result.elements[1].id, result.caretElementId)
        assertEquals(3, result.caretOffset)
    }

    @Test
    fun `heading block stands alone between paragraphs`() {
        val elements = listOf(para("ab"))
        val blocks = listOf(
            PastePolicy.PasteBlock(spans = listOf(TextSpan("x"))),
            PastePolicy.PasteBlock(headingLevel = 2, text = "Title"),
            PastePolicy.PasteBlock(spans = listOf(TextSpan("y")))
        )
        val result = PastePolicy.insertBlocks(elements, elements[0].id, 1, blocks)!!
        val kinds = result.elements.map { it::class.simpleName }
        assertTrue(result.elements.any { it is DocumentElement.SectionHeader })
        val heading = result.elements.filterIsInstance<DocumentElement.SectionHeader>().single()
        assertEquals("Title", heading.text)
        assertEquals(2, heading.level)
    }

    @Test
    fun `paste into heading keeps head text and tails as paragraph`() {
        val heading = DocumentElement.SectionHeader(text = "Hello world", level = 1)
        val result = PastePolicy.insertBlocks(
            listOf(heading), heading.id, 5,
            listOf(PastePolicy.PasteBlock(spans = listOf(TextSpan("!"))))
        )!!
        val updated = result.elements[0] as DocumentElement.SectionHeader
        assertEquals("Hello! world", updated.text)
    }

    @Test
    fun `insertBlocks returns null for unknown element`() {
        assertNull(
            PastePolicy.insertBlocks(
                listOf(para("x")), "missing", 0,
                listOf(PastePolicy.PasteBlock(spans = listOf(TextSpan("y"))))
            )
        )
    }

    @Test
    fun `blocksFromElements converts paragraphs headings and placeholders`() {
        val elements = listOf(
            para("body"),
            DocumentElement.SectionHeader(text = "H", level = 3),
            DocumentElement.Image(id = "i", sourceUri = "u", altText = "pic", caption = null)
        )
        val blocks = PastePolicy.blocksFromElements(elements)
        assertEquals(3, blocks.size)
        assertEquals(3, blocks[1].headingLevel)
        assertEquals("pic", blocks[2].plainText)
    }

    // --- SpanCodec (WF-C16 native round-trip) ---

    @Test
    fun `span codec round-trips all TextSpan fields`() {
        val span = TextSpan(
            text = "styled",
            isBold = true, isItalic = true, isUnderline = true,
            isStrikethrough = true, isSuperscript = false, isSubscript = true,
            isHidden = false,
            fontFamily = "Serif", fontSize = 14.5f,
            color = "FF0000", highlightColor = "FFFF00",
            shading = Shading(fill = "00FF00", color = "000000", pattern = "solid"),
            characterSpacing = 2, language = "en-US",
            hasShadow = true, hasOutline = false,
            isEmbossed = false, isEngraved = true,
            isSmallCaps = true, isAllCaps = false,
            hyperlink = HyperlinkInfo(address = "https://example.com", tooltip = "tip")
        )
        val payload = SelectionSerializer.ClipboardPayload(
            plainText = "styled",
            html = "<p>styled</p>",
            blocks = listOf(
                SelectionSerializer.Block(
                    "e1", DocumentSelection.Kind.PARAGRAPH_TEXT,
                    spans = listOf(span), text = "", headingLevel = 0
                )
            )
        )
        val decoded = SpanCodec.decode(SpanCodec.encode(payload))!!
        val roundTripped = decoded.blocks.single().spans!!.single()
        assertEquals(span, roundTripped)
    }

    @Test
    fun `span codec returns null for malformed input`() {
        assertNull(SpanCodec.decode(null))
        assertNull(SpanCodec.decode(""))
        assertNull(SpanCodec.decode("not json"))
        assertNull(SpanCodec.decode("{\"v\":99}"))
    }

    // --- MergeFormatPolicy (WF-C18) ---

    @Test
    fun `merge keeps emphasis and hyperlink, adopts destination props`() {
        val source = TextSpan(
            text = "x", isBold = true, color = "FF0000", fontSize = 20f,
            highlightColor = "FFFF00",
            hyperlink = HyperlinkInfo(address = "https://a.b")
        )
        val dest = TextSpan(
            text = "", color = "0000FF", fontSize = 12f, fontFamily = "Sans"
        )
        val merged = MergeFormatPolicy.merge(listOf(source), dest).single()
        assertTrue(merged.isBold)
        assertEquals("0000FF", merged.color)
        assertEquals(12f, merged.fontSize)
        assertEquals("Sans", merged.fontFamily)
        assertNull(merged.highlightColor)
        assertEquals("https://a.b", merged.hyperlink?.address)
    }

    // --- PasteOptionsPolicy (WF-C18) ---

    @Test
    fun `plain-only clipboard pastes directly as plain text`() {
        val decision = PasteOptionsPolicy.decide(
            hasRichContent = false, preferredMode = PasteMode.KEEP_SOURCE,
            alwaysAsk = true
        )
        assertEquals(
            PasteOptionsPolicy.Decision.Direct(PasteMode.PLAIN_TEXT), decision
        )
    }

    @Test
    fun `rich clipboard with remembered mode pastes directly`() {
        val decision = PasteOptionsPolicy.decide(
            hasRichContent = true, preferredMode = PasteMode.MERGE_FORMATTING,
            alwaysAsk = false
        )
        assertEquals(
            PasteOptionsPolicy.Decision.Direct(PasteMode.MERGE_FORMATTING), decision
        )
    }

    @Test
    fun `rich clipboard without preference asks user`() {
        val decision = PasteOptionsPolicy.decide(
            hasRichContent = true, preferredMode = null, alwaysAsk = false
        )
        assertEquals(PasteOptionsPolicy.Decision.AskUser, decision)
    }
}
