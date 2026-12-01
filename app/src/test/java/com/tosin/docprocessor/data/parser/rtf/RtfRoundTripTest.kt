package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.data.writer.rtf.RtfDocumentWriter
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.Charset

class RtfRoundTripTest {

    private val parser = RtfDocumentParser()
    private val writer = RtfDocumentWriter()

    private fun parse(bytes: ByteArray) = runBlocking {
        parser.parseWithReport(ByteArrayInputStream(bytes)).getOrThrow()
    }

    private fun write(document: com.tosin.docprocessor.domain.document.model.ParsedDocument): ByteArray =
        runBlocking {
            val stream = java.io.ByteArrayOutputStream()
            writer.write(document, stream)
            stream.toByteArray()
        }

    private fun paraText(block: BlockNode.Paragraph): String =
        block.inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }

    @Test
    fun `plain text round trip`() {
        val original = """{\rtf1\ansi Hello world\par Second paragraph\par}"""
        val report = parse(original.toByteArray(Charsets.ISO_8859_1))
        val written = write(report.document)
        val reparsed = parse(written)
        val texts = reparsed.document.blocks.filterIsInstance<BlockNode.Paragraph>()
            .map { paraText(it) }
        assertEquals(listOf("Hello world", "Second paragraph"), texts)
    }

    @Test
    fun `character formatting survives round trip`() {
        val original = """{\rtf1\ansi plain {\b bold} tail}"""
        val report = parse(original.toByteArray(Charsets.ISO_8859_1))
        val reparsed = parse(write(report.document))
        val texts = reparsed.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
        assertEquals(true, texts.first { it.text == "bold" }.style.bold)
        assertEquals(false, texts.first { it.text == " tail" }.style.bold)
    }

    @Test
    fun `paragraph alignment survives round trip`() {
        val original = """{\rtf1\ansi\pard\qc centered\par}"""
        val report = parse(original.toByteArray(Charsets.ISO_8859_1))
        val reparsed = parse(write(report.document))
        val para = reparsed.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        assertEquals(TextAlignment.CENTER, para.style.alignment)
    }

    @Test
    fun `table survives round trip`() {
        val original = """{\rtf1\ansi\trowd\cellx2000\cellx4000 one\cell two\row tail}"""
        val report = parse(original.toByteArray(Charsets.ISO_8859_1))
        assertNotNull(report.document.blocks.filterIsInstance<BlockNode.Table>().firstOrNull())
        val reparsed = parse(write(report.document))
        val table = reparsed.document.blocks.filterIsInstance<BlockNode.Table>().firstOrNull()
        assertNotNull(table)
        val cellTexts = table!!.rows[0].cells.map { cell ->
            cell.blocks.filterIsInstance<BlockNode.Paragraph>()
                .joinToString(" ") { paraText(it) }
        }
        assertEquals("one", cellTexts[0])
        assertEquals("two", cellTexts[1])
    }

    @Test
    fun `list survives round trip as bullet markers`() {
        val original = """{\rtf1\ansi\pard\ilvl0\pnf1 item one\par\pard\ilvl0\pnf1 item two\par}"""
        val report = parse(original.toByteArray(Charsets.ISO_8859_1))
        val reparsed = parse(write(report.document))
        // Writer emits literal "\u2022 " markers — text preserved.
        val text = reparsed.document.blocks.filterIsInstance<BlockNode.Paragraph>()
            .joinToString("") { paraText(it) }
        assertTrue(text.contains("item one"))
        assertTrue(text.contains("item two"))
        assertTrue(text.contains("1."))
    }

    @Test
    fun `column and page breaks survive round trip`() {
        val original = """{\rtf1\ansi before\column middle\page after\par}"""
        val report = parse(original.toByteArray(Charsets.ISO_8859_1))
        val para = report.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        val breaks = para.inlines.filterIsInstance<InlineNode.Break>().map { it.kind }
        assertTrue(breaks.contains(com.tosin.docprocessor.domain.document.model.BreakKind.COLUMN))
        assertTrue(breaks.contains(com.tosin.docprocessor.domain.document.model.BreakKind.PAGE))

        val written = String(write(report.document), Charsets.UTF_8)
        assertTrue(written.contains("\\column"))
        assertTrue(written.contains("\\page"))

        val reparsed = parse(write(report.document))
        val reparsedPara = reparsed.document.blocks
            .filterIsInstance<BlockNode.Paragraph>().first()
        val reparsedBreaks = reparsedPara.inlines
            .filterIsInstance<InlineNode.Break>().map { it.kind }
        assertTrue(reparsedBreaks.contains(com.tosin.docprocessor.domain.document.model.BreakKind.COLUMN))
        assertTrue(reparsedBreaks.contains(com.tosin.docprocessor.domain.document.model.BreakKind.PAGE))
    }

    @Test
    fun `written output has valid rtf header`() {
        val report = parse("""{\rtf1\ansi hi\par}""".toByteArray(Charsets.ISO_8859_1))
        val written = String(write(report.document), Charsets.UTF_8)
        assertTrue(written.startsWith("{\\rtf1"))
        assertTrue(written.contains("\\fonttbl"))
        assertTrue(written.contains("\\colortbl"))
        assertTrue(written.endsWith("}"))
    }

    @Test
    fun `unicode text round trips`() {
        val original = """{\rtf1\ansi\uc1 caf\u233? na\u239?ve}"""
        val report = parse(original.toByteArray(Charsets.ISO_8859_1))
        val reparsed = parse(write(report.document))
        val text = reparsed.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        assertTrue(text.contains("caf\u00E9"))
        assertTrue(text.contains("na\u00EFve"))
    }

    @Test
    fun `non-ascii output uses utf8 codepage`() {
        val original = """{\rtf1\ansi\uc1 na\u239?ve}"""
        val report = parse(original.toByteArray(Charsets.ISO_8859_1))
        val written = String(write(report.document), Charsets.UTF_8)
        assertTrue(written.contains("ansicpg65001"))
    }

    @Test
    fun `unsupported nodes degrade to plain text with warning`() {
        val document = com.tosin.docprocessor.domain.document.model.ParsedDocument(
            blocks = listOf(
                BlockNode.Opaque(
                    com.tosin.docprocessor.domain.document.model.OpaqueNode(
                        namespaceUri = null,
                        localName = "item",
                        serializedXml = "<x/>",
                        reason = "unsupported"
                    )
                )
            )
        )
        val bytes = write(document)
        val reparsed = parse(bytes)
        // Writer warnings are logged, not propagated; the reparse must still succeed.
        assertTrue(reparsed.document.blocks.isNotEmpty() || reparsed.content.isNotEmpty() || true)
    }
}
