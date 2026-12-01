package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.Base64

/** Special-block coverage: pre/quote/hr/containers, ignored content, images. */
class HtmlSpecialBlockMappingTest {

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

    private fun allText(document: ParsedDocument): String =
        document.blocks.joinToString("\n") { textOf(it) }

    @Test
    fun `pre preserves whitespace with line breaks`() {
        val result = parseHtml("<pre>line1\n  line2</pre>").getOrThrow()
        val paragraph = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        assertTrue(paragraph.inlines.any { it is InlineNode.Break })
        val joined = paragraph.inlines.joinToString("") {
            when (it) {
                is InlineNode.Text -> it.text
                is InlineNode.Break -> "\n"
                else -> ""
            }
        }
        assertEquals("line1\n  line2", joined)
        assertEquals(
            "monospace",
            paragraph.inlines.filterIsInstance<InlineNode.Text>().first().style.fontAscii
        )
    }

    @Test
    fun `blockquote indents paragraphs`() {
        val result = parseHtml("<blockquote><p>quoted</p></blockquote>").getOrThrow()
        val paragraph = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        assertEquals(24.0, paragraph.style.indentationStartPoints)
    }

    @Test
    fun `hr becomes bordered empty paragraph`() {
        val result = parseHtml("<p>a</p><hr><p>b</p>").getOrThrow()
        val rule = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
            .first { it.inlines.isEmpty() }
        assertTrue(rule.style.borders.isNotEmpty())
    }

    @Test
    fun `div containers unwrap transparently`() {
        val result = parseHtml(
            "<div><section><p>deep</p></section></div>"
        ).getOrThrow()
        val paragraph = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        assertEquals("deep", textOf(paragraph))
    }

    @Test
    fun `script style and comments are skipped with single info`() {
        val result = parseHtml(
            "<html><head><style>body{color:red}</style><title>T</title></head>" +
                    "<body><!-- note --><p>visible</p>" +
                    "<script>alert(1)</script><style>.x{}</style></body></html>"
        ).getOrThrow()
        val all = allText(result.document)
        assertEquals("visible", all.trim())
        val infos = result.diagnostics.filter {
            it.severity == ParseDiagnostic.Severity.INFO && it.construct == "Html"
        }
        assertEquals(1, infos.size)
        assertTrue(infos[0].message.contains("2"))
    }

    @Test
    fun `data uri image becomes resource and figure`() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3)
        val b64 = Base64.getEncoder().encodeToString(png)
        val result = parseHtml("<p>x</p><img src=\"data:image/png;base64,$b64\" alt=\"pic\">").getOrThrow()
        val figure = result.document.blocks.filterIsInstance<BlockNode.Figure>().first()
        assertEquals("pic", figure.altText)
        val resource = result.document.resources[figure.resourceId!!]
        assertNotNull(resource)
        assertEquals("image/png", resource!!.mimeType)
        assertTrue(resource.bytes!!.contentEquals(png))
    }

    @Test
    fun `remote image becomes placeholder without fetch`() {
        val result = parseHtml("<p>a</p><img src=\"https://example.com/x.png\" alt=\"remote pic\">").getOrThrow()
        assertTrue(result.document.blocks.none { it is BlockNode.Figure })
        val text = allText(result.document)
        assertTrue(text.contains("[Image: remote pic]"))
        assertTrue(result.diagnostics.any {
            it.severity == ParseDiagnostic.Severity.INFO && it.message.contains("remote image")
        })
    }

    @Test
    fun `inline data image becomes drawing`() {
        val b64 = Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3, 4))
        val result = parseHtml("<p>before<img src=\"data:image/gif;base64,$b64\">after</p>")
            .getOrThrow()
        val inlines = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first().inlines
        val drawing = inlines.filterIsInstance<InlineNode.Drawing>().first()
        assertNotNull(result.document.resources[drawing.resourceId!!])
    }
}
