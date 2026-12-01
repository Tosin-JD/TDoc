package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class RtfDocumentParserTest {

    private val parser = RtfDocumentParser()

    private fun parseRtf(body: String) = runBlocking {
        parser.parseWithReport(ByteArrayInputStream(body.toByteArray(Charsets.ISO_8859_1)))
    }

    private fun textOf(block: BlockNode): String = when (block) {
        is BlockNode.Paragraph -> block.inlines.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }
        else -> ""
    }

    @Test
    fun `plain paragraphs`() {
        val result = parseRtf("""{\rtf1\ansi hello\par world\par}""")
        val doc = result.getOrThrow().document
        assertEquals(SourceFormat.RTF, doc.sourceFormat)
        val paragraphs = doc.blocks.filterIsInstance<BlockNode.Paragraph>()
        assertEquals(2, paragraphs.size)
        assertEquals("hello", textOf(paragraphs[0]))
        assertEquals("world", textOf(paragraphs[1]))
    }

    @Test
    fun `character formatting maps to TextStyle`() {
        val result = parseRtf(
            """{\rtf1\ansi plain {\b bold\i italic} tail}"""
        )
        val doc = result.getOrThrow().document
        val paragraph = doc.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        val texts = paragraph.inlines.filterIsInstance<InlineNode.Text>()
        val plain = texts.first { it.text == "plain " }
        val bold = texts.first { it.text == "bold" }
        val italic = texts.first { it.text == "italic" }
        val tail = texts.first { it.text == " tail" }
        assertEquals(false, plain.style.bold)
        assertEquals(true, bold.style.bold)
        assertEquals(true, italic.style.bold == true && italic.style.italic == true)
        assertEquals(false, tail.style.bold)
        assertEquals(false, tail.style.italic)
    }

    @Test
    fun `formatting does not leak out of group`() {
        val result = parseRtf("""{\rtf1\ansi {\b\i hidden} shown}""")
        val doc = result.getOrThrow().document
        val texts = doc.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
        assertEquals(false, texts.first { it.text == " shown" }.style.bold)
    }

    @Test
    fun `font size half points become points`() {
        val result = parseRtf("""{\rtf1\ansi {\fs48 big}\fs24 small}""")
        val doc = result.getOrThrow().document
        val texts = doc.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
        assertEquals(24.0, texts.first { it.text == "big" }.style.fontSizePoints!!, 0.001)
        assertEquals(12.0, texts.first { it.text == "small" }.style.fontSizePoints!!, 0.001)
    }

    @Test
    fun `paragraph properties map`() {
        val result = parseRtf(
            """{\rtf1\ansi\pard\ql\li720\ri360\fi360\sa720\sb240\sl360\slmult1 text\par}"""
        )
        val doc = result.getOrThrow().document
        val para = doc.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        val s = para.style
        assertEquals(TextAlignment.START, s.alignment)
        assertEquals(36.0, s.indentationStartPoints!!, 0.001)   // 720 twips
        assertEquals(18.0, s.indentationEndPoints!!, 0.001)     // 360 twips
        assertEquals(18.0, s.firstLineIndentPoints!!, 0.001)
        assertEquals(36.0, s.spaceAfterPoints!!, 0.001)    // 720 twips
        assertEquals(12.0, s.spaceBeforePoints!!, 0.001)   // 240 twips
        assertEquals(1.5, s.lineSpacing!!, 0.001)      // 360 twips line = 18pt / 12pt
    }

    @Test
    fun `qc and qr alignments`() {
        val qc = parseRtf("""{\rtf1\ansi\pard\qc center\par\pard\qr right\par}""").getOrThrow()
        val styles = qc.document.blocks.filterIsInstance<BlockNode.Paragraph>().map { it.style.alignment }
        assertEquals(TextAlignment.CENTER, styles[0])
        assertEquals(TextAlignment.END, styles[1])
    }

    @Test
    fun `font table resolves font index`() {
        val result = parseRtf(
            """{\rtf1\ansi{\fonttbl{\f0 Arial;}{\f1 Courier New;}}default {\f1 mono} end}"""
        )
        val doc = result.getOrThrow().document
        val texts = doc.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
        assertEquals("Courier New", texts.first { it.text == "mono" }.style.fontAscii)
    }

    @Test
    fun `color table resolves cf index`() {
        val result = parseRtf(
            """{\rtf1\ansi{\colortbl;\red255\green0\blue0;\red0\green255\blue0;}{\cf1 red} {\cf2 green} end}"""
        )
        val doc = result.getOrThrow().document
        val texts = doc.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
        assertEquals("#FF0000", texts.first { it.text == "red" }.style.color)
        assertEquals("#00FF00", texts.first { it.text == "green" }.style.color)
    }

    @Test
    fun `missing font index degrades with diagnostic`() {
        val result = parseRtf("""{\rtf1\ansi{\f9 nowhere} text}""")
        val report = result.getOrThrow()
        assertNotNull(report.diagnostics.firstOrNull {
            it.message.contains("f9") || it.message.contains("font")
        })
    }

    @Test
    fun `unicode escape and uc fallback`() {
        val result = parseRtf("""{\rtf1\ansi\uc1 A\u8212?B\uc0 C\u8212D}""")
        val text = result.getOrThrow().document.blocks
            .filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }
        // \uc1 skips 1 fallback char after \u8212?; \uc0 skips none.
        assertEquals("A\u2014BC\u2014D", text)
    }

    @Test
    fun `hex escape decodes as codepage byte`() {
        // cp1252 0x93/0x94 are smart quotes.
        val result = parseRtf("""{\rtf1\ansi\ansicpg1252 \'93quote\'94}""")
        val text = result.getOrThrow().document.blocks
            .filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }
        assertEquals("\u201Cquote\u201D", text)
    }

    @Test
    fun `control symbols map to inline nodes`() {
        val result = parseRtf("""{\rtf1\ansi a\line b\tab c\emdash d\bullet e}""")
        val inlines = result.getOrThrow().document.blocks
            .filterIsInstance<BlockNode.Paragraph>().first().inlines
        val joined = inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        assertTrue(inlines.any { it is InlineNode.Break })
        assertTrue(inlines.any { it is InlineNode.Tab })
        assertTrue(joined.contains("\u2014"))
        assertTrue(joined.contains("\u2022"))
    }

    @Test
    fun `table parses into Table block`() {
        val result = parseRtf(
            """{\rtf1\ansi\trowd\trgaph108\cellx2000\cellx4000 cell1\cell cell2\row more}"""
        )
        val doc = result.getOrThrow().document
        val table = doc.blocks.filterIsInstance<BlockNode.Table>().firstOrNull()
        assertNotNull(table)
        assertEquals(1, table!!.rows.size)
        assertEquals(2, table.rows[0].cells.size)
        val cellText = table.rows[0].cells.map { cell ->
            cell.blocks.filterIsInstance<BlockNode.Paragraph>()
                .joinToString(" ") { p ->
                    p.inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
                }
        }
        assertEquals("cell1", cellText[0])
        assertEquals("cell2", cellText[1])
        // Trailing paragraph after the table.
        assertTrue(doc.blocks.any { it is BlockNode.Paragraph && textOf(it) == "more" })
    }

    @Test
    fun `merged cells degrade with warning`() {
        val result = parseRtf(
            """{\rtf1\ansi\trowd\cellx2000\cellx4000 a\cell\clmgf\cell b\row}"""
        )
        val report = result.getOrThrow()
        assertTrue(report.diagnostics.any { it.message.contains("merg", ignoreCase = true) })
    }

    @Test
    fun `list produces ListBlock with markers`() {
        val result = parseRtf(
            """{\rtf1\ansi\pard\ilvl0\pnf1 one\par\pard\ilvl0\pnf1 two\par}"""
        )
        val doc = result.getOrThrow().document
        val paras = doc.blocks.filterIsInstance<BlockNode.Paragraph>()
        assertTrue(paras.all { it.listMarker != null })
        assertTrue(paras.all { it.listMarker!!.ordered })
        assertEquals("one", paras[0].inlines.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text })
    }

    @Test
    fun `header and footnote captured as diagnostics`() {
        val result = parseRtf(
            """{\rtf1\ansi body{\header head text}{\footnote note text}}"""
        )
        val report = result.getOrThrow()
        val doc = report.document
        // Header/footnote must not leak into the body flow.
        val body = doc.blocks.filterIsInstance<BlockNode.Paragraph>()
            .joinToString("") { p -> p.inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text } }
        assertTrue(body.contains("body"))
        assertTrue(!body.contains("head text"))
        assertTrue(report.diagnostics.any { it.message.contains("header", ignoreCase = true) })
        assertTrue(report.diagnostics.any { it.message.contains("footnote", ignoreCase = true) })
    }

    @Test
    fun `ignorable destination content skipped`() {
        val result = parseRtf(
            """{\rtf1\ansi{\*\comment this is a comment}visible}"""
        )
        val text = result.getOrThrow().document.blocks
            .filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }
        assertEquals("visible", text)
    }

    @Test
    fun `plain resets character formatting`() {
        val result = parseRtf("""{\rtf1\ansi{\b\i\fs48 hidden}\pard\plain shown}""")
        val texts = result.getOrThrow().document.blocks
            .filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
        val shown = texts.first { it.text == "shown" }
        assertEquals(false, shown.style.bold)
        assertEquals(false, shown.style.italic)
    }

    @Test
    fun `malformed rtf degrades with diagnostics not crash`() {
        val result = parseRtf("""{\rtf1\ansi {\b unclosed""")
        val report = result.getOrThrow()
        assertTrue(report.diagnostics.isNotEmpty())
    }

    @Test
    fun `truncated rtf yields partial content`() {
        val result = parseRtf("""{\rtf1\ansi first\par sec""")
        val doc = result.getOrThrow().document
        val text = doc.blocks.filterIsInstance<BlockNode.Paragraph>()
            .joinToString("|") { p -> p.inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text } }
        assertTrue(text.contains("first"))
    }

    @Test
    fun `non rtf input rejected`() {
        val result = runBlocking {
            parser.parseWithReport(ByteArrayInputStream("not rtf at all".toByteArray()))
        }
        assertTrue(result.isFailure)
    }

    @Test
    fun `deff font applied as default`() {
        val result = parseRtf(
            """{\rtf1\ansi{\fonttbl{\f0 Times New Roman;}{\f1 Arial;}}\deff1 text}"""
        )
        val doc = result.getOrThrow().document
        val text = doc.blocks.filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>().first { it.text == "text" }
        assertEquals("Arial", text.style.fontAscii)
    }

    @Test
    fun `codepage honored for raw bytes`() {
        // MacRoman 0x8E is 'é' — declared via \mac; raw byte in stream.
        val bytes = "{\\rtf1\\mac test\u008E end}".toByteArray(Charsets.ISO_8859_1)
        val result = runBlocking { parser.parseWithReport(ByteArrayInputStream(bytes)) }
        val text = result.getOrThrow().document.blocks
            .filterIsInstance<BlockNode.Paragraph>().first()
            .inlines.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }
        assertTrue(text.contains("\u00E9"))
    }
}
