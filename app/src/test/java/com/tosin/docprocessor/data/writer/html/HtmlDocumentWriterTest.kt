package com.tosin.docprocessor.data.writer.html

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.Resource
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64

/** Writer-level contract tests: document skeleton, inline emission, safety. */
class HtmlDocumentWriterTest {

    private val writer = HtmlDocumentWriter()

    private fun write(document: ParsedDocument): String {
        val out = ByteArrayOutputStream()
        runBlocking { writer.write(document, out) }
        return out.toString(Charsets.UTF_8)
    }

    @Test
    fun `document skeleton and paragraph`() {
        val doc = ParsedDocument(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Hello")))),
            sourceFormat = SourceFormat.HTML
        )
        val html = write(doc)
        assertTrue(html.startsWith("<!DOCTYPE html>"))
        assertTrue(html.contains("<meta charset=\"utf-8\">"))
        assertTrue(html.contains("<p>Hello</p>"))
    }

    @Test
    fun `metadata title is emitted`() {
        val doc = ParsedDocument(
            blocks = emptyList(),
            metadata = com.tosin.docprocessor.domain.document.model.DocumentMetadata(title = "T & <x>"),
            sourceFormat = SourceFormat.HTML
        )
        val html = write(doc)
        assertTrue(html.contains("<title>T &amp; &lt;x&gt;</title>"))
    }

    @Test
    fun `inline formatting emits tags and styles`() {
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(
                        InlineNode.Text("plain "),
                        InlineNode.Text("bold", style = TextStyle(bold = true)),
                        InlineNode.Text("red", style = TextStyle(color = "#FF0000")),
                        InlineNode.Hyperlink(
                            children = listOf(InlineNode.Text("link")),
                            target = "https://example.com"
                        ),
                        InlineNode.Break(BreakKind.LINE),
                        InlineNode.Text("next")
                    )
                )
            ),
            sourceFormat = SourceFormat.HTML
        )
        val html = write(doc)
        assertTrue(html.contains("<strong>bold</strong>"))
        assertTrue(html.contains("color:#FF0000"))
        assertTrue(html.contains("<a href=\"https://example.com\">link</a>"))
        assertTrue(html.contains("<br>"))
    }

    @Test
    fun `javascript link is not emitted as href`() {
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(
                        InlineNode.Hyperlink(
                            children = listOf(InlineNode.Text("click")),
                            target = "javascript:alert(1)"
                        )
                    )
                )
            ),
            sourceFormat = SourceFormat.HTML
        )
        val html = write(doc)
        assertFalse(html.contains("javascript:"))
        assertTrue(html.contains("click"))
        assertTrue(writer.warnings.any { it.contains("unsafe scheme") })
    }

    @Test
    fun `text is escaped against markup injection`() {
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(listOf(InlineNode.Text("<script>alert(1)</script> & \"q\"")))
            ),
            sourceFormat = SourceFormat.HTML
        )
        val html = write(doc)
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt; &amp;"))
        assertFalse(html.contains("<script>"))
    }

    @Test
    fun `figure with resource bytes emits data uri image`() {
        val png = byteArrayOf(1, 2, 3, 4)
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Figure(resourceId = "html-img-1", altText = "pic")
            ),
            resources = mapOf(
                "html-img-1" to Resource(
                    id = "html-img-1",
                    logicalUri = "data:image/png;base64,…",
                    mimeType = "image/png",
                    contentHash = MessageDigest.getInstance("SHA-256")
                        .digest(png).joinToString("") { "%02x".format(it) },
                    bytes = png
                )
            ),
            sourceFormat = SourceFormat.HTML
        )
        val html = write(doc)
        val expected = Base64.getEncoder().encodeToString(png)
        assertTrue(html.contains("<img src=\"data:image/png;base64,$expected\" alt=\"pic\">"))
    }

    @Test
    fun `figure without bytes falls back to alt text`() {
        val doc = ParsedDocument(
            blocks = listOf(BlockNode.Figure(resourceId = "missing", altText = "gone")),
            sourceFormat = SourceFormat.HTML
        )
        val html = write(doc)
        assertTrue(html.contains("<p>gone</p>"))
    }

    @Test
    fun `unsupported opaque block emits escaped text and warning`() {
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Opaque(
                    com.tosin.docprocessor.domain.document.model.OpaqueNode(
                        namespaceUri = null,
                        localName = "applet",
                        serializedXml = "<applet/>",
                        reason = "Embedded object skipped"
                    )
                )
            ),
            sourceFormat = SourceFormat.HTML
        )
        val html = write(doc)
        assertTrue(html.contains("Embedded object skipped"))
        assertTrue(writer.warnings.isNotEmpty())
    }
}
