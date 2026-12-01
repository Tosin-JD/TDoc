package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.Charset

/** Basics, inline formatting, links and encoding coverage for HtmlDocumentParser. */
class HtmlDocumentParserTest {

    private val parser = HtmlDocumentParser()

    private fun parseHtml(html: String) = runBlocking {
        parser.parseWithReport(ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)))
    }

    private fun textOf(block: BlockNode): String = when (block) {
        is BlockNode.Paragraph -> block.inlines.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }

        is BlockNode.Heading -> block.inlines.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }

        else -> ""
    }

    private fun allText(document: com.tosin.docprocessor.domain.document.model.ParsedDocument): String =
        document.blocks.joinToString("\n") { textOf(it) }

    // region basics

    @Test
    fun `minimal document produces one paragraph`() {
        val result = parseHtml("<!DOCTYPE html><html><body><p>Hello</p></body></html>")
            .getOrThrow()
        val doc = result.document
        assertEquals(SourceFormat.HTML, doc.sourceFormat)
        assertEquals(MimeTypes.HTML, result.sourceMimeType)
        val paragraphs = doc.blocks.filterIsInstance<BlockNode.Paragraph>()
        assertEquals(1, paragraphs.size)
        assertEquals("Hello", textOf(paragraphs[0]))
    }

    @Test
    fun `fragment without html wrapper parses`() {
        val result = parseHtml("<p>only a fragment</p>").getOrThrow()
        val paragraphs = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
        assertEquals(1, paragraphs.size)
        assertEquals("only a fragment", textOf(paragraphs[0]))
    }

    @Test
    fun `headings map to heading levels`() {
        val html = (1..6).joinToString("") { "<h$it>Title $it</h$it>" }
        val result = parseHtml(html).getOrThrow()
        val headings = result.document.blocks.filterIsInstance<BlockNode.Heading>()
        assertEquals(6, headings.size)
        headings.forEachIndexed { index, heading ->
            assertEquals(index + 1, heading.level)
            assertEquals(
                "Title ${index + 1}",
                heading.inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text })
        }
    }

    @Test
    fun `title element becomes document metadata title`() {
        val result = parseHtml(
            "<html><head><title>My Page</title>" +
                    "<meta name=\"author\" content=\"Jane\"></head>" +
                    "<body><p>x</p></body></html>"
        ).getOrThrow()
        assertEquals("My Page", result.document.metadata.title)
        assertEquals("Jane", result.document.metadata.creator)
    }

    // endregion

    // region inline formatting

    @Test
    fun `nested inline formatting accumulates styles`() {
        val result = parseHtml("<p>a <b>bold <i>both</i></b> tail</p>").getOrThrow()
        val paragraph = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        val texts = paragraph.inlines.filterIsInstance<InlineNode.Text>()
        val plain = texts.first { it.text == "a " }
        val bold = texts.first { it.text == "bold " }
        val both = texts.first { it.text == "both" }
        val tail = texts.first { it.text == " tail" }
        assertNull(plain.style.bold)
        assertEquals(true, bold.style.bold)
        assertEquals(true, both.style.bold == true && both.style.italic == true)
        assertNull(tail.style.bold)
        assertNull(tail.style.italic)
    }

    @Test
    fun `underline strike sub sup and code map to text style`() {
        val result = parseHtml(
            "<p><u>u</u><s>s</s><sub>sub</sub><sup>sup</sup><code>c</code></p>"
        ).getOrThrow()
        val texts = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
        assertEquals(
            com.tosin.docprocessor.domain.document.model.style.UnderlineKind.SINGLE,
            texts.first { it.text == "u" }.style.underline
        )
        assertEquals(true, texts.first { it.text == "s" }.style.strike)
        assertEquals(VerticalAlign.SUBSCRIPT, texts.first { it.text == "sub" }.style.verticalAlign)
        assertEquals(VerticalAlign.SUPERSCRIPT, texts.first { it.text == "sup" }.style.verticalAlign)
        assertEquals("monospace", texts.first { it.text == "c" }.style.fontAscii)
    }

    @Test
    fun `inline style attribute maps color size and weight`() {
        val result = parseHtml(
            "<p><span style=\"color:#ff0000;font-weight:bold\">red</span>" +
                    "<span style=\"font-size:20pt\">big</span></p>"
        ).getOrThrow()
        val texts = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
        val red = texts.first { it.text == "red" }
        assertEquals("#FF0000", red.style.color)
        assertEquals(true, red.style.bold)
        assertEquals(20.0, texts.first { it.text == "big" }.style.fontSizePoints)
    }

    @Test
    fun `font color and size attributes map`() {
        val result = parseHtml("<p><font color=\"blue\" size=\"5\">x</font></p>").getOrThrow()
        val text = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>().first()
        assertEquals("#0000FF", text.style.color)
        assertEquals(18.0, text.style.fontSizePoints)
    }

    @Test
    fun `entities are decoded`() {
        val result = parseHtml("<p>fish &amp; chips &lt;tag&gt; &#233;</p>").getOrThrow()
        val text = textOf(result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first())
        assertEquals("fish & chips <tag> é", text)
    }

    @Test
    fun `whitespace collapses like html`() {
        val result = parseHtml("<p>a   b\n\tc <b> d </b> e</p>").getOrThrow()
        val text = textOf(result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first())
        assertEquals("a b c d e", text)
    }

    @Test
    fun `br maps to line break inline`() {
        val result = parseHtml("<p>one<br>two</p>").getOrThrow()
        val inlines = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first().inlines
        assertTrue(inlines.any { it is InlineNode.Break })
        val texts = inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        assertEquals("onetwo", texts)
    }

    // endregion

    // region links

    @Test
    fun `anchor maps to hyperlink with target`() {
        val result = parseHtml("<p><a href=\"https://example.com\">site</a></p>").getOrThrow()
        val link = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Hyperlink>().first()
        assertEquals("https://example.com", link.target)
        assertEquals(
            "site", link.children.filterIsInstance<InlineNode.Text>()
                .joinToString("") { it.text })
    }

    @Test
    fun `javascript link renders as plain text with warning`() {
        val result = parseHtml("<p><a href=\"javascript:alert(1)\">click</a></p>").getOrThrow()
        val paragraph = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        assertTrue(paragraph.inlines.none { it is InlineNode.Hyperlink })
        assertEquals("click", textOf(paragraph))
        assertTrue(result.diagnostics.any {
            it.severity == com.tosin.docprocessor.domain.document.ParseDiagnostic.Severity.WARNING &&
                    it.message.contains("unsafe scheme")
        })
    }

    // endregion

    // region encoding & robustness

    @Test
    fun `charset meta is honored`() {
        // "Héllo" in windows-1252: é = 0xE9
        val body = "<html><head><meta charset=\"windows-1252\"></head>" +
                "<body><p>H" + 0xE9.toChar() + "llo</p></body></html>"
        val bytes = body.toByteArray(Charset.forName("windows-1252"))
        val result = runBlocking {
            parser.parseWithReport(ByteArrayInputStream(bytes))
        }.getOrThrow()
        val text = textOf(result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first())
        assertEquals("Héllo", text)
    }

    @Test
    fun `utf16 document parses via bom`() {
        val html = "<p>utf16 text</p>"
        val bytes = html.toByteArray(Charsets.UTF_16) // emits BOM
        val result = runBlocking {
            parser.parseWithReport(ByteArrayInputStream(bytes))
        }.getOrThrow()
        val text = allText(result.document)
        assertTrue(text.contains("utf16 text"))
    }

    @Test
    fun `malformed html does not throw`() {
        val result = parseHtml("<div><p>unclosed<b>bold</div><table><tr><td>x</table>")
            .getOrThrow()
        assertTrue(result.document.blocks.isNotEmpty())
    }

    @Test
    fun `empty document yields empty blocks`() {
        val result = parseHtml("").getOrThrow()
        assertTrue(result.document.blocks.isEmpty())
    }

    @Test
    fun `legacy content projection is populated`() {
        val result = parseHtml("<h1>Title</h1><p>body</p>").getOrThrow()
        assertTrue(result.content.isNotEmpty())
        assertTrue(
            result.compatibility ==
                    com.tosin.docprocessor.domain.document.CompatibilityLevel.RENDERED_SUPPORTED
        )
    }

    // endregion
}
