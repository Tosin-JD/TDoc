package com.tosin.docprocessor.data.parser.doc

import com.tosin.docprocessor.data.parser.exception.EncryptedDocumentException
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocDocumentParserTest {

    private fun parse(spec: TestDocFactory.Spec) =
        DocDocumentParser().parseDoc(TestDocFactory.build(spec))

    private fun paragraphTexts(blocks: List<BlockNode>): List<String> =
        blocks.filterIsInstance<BlockNode.Paragraph>().map { para ->
            para.inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        }

    @Test
    fun `plain text doc extracts paragraphs`() {
        val result = parse(TestDocFactory.Spec("Hello\rWorld\r"))
        val doc = result.document
        assertEquals(SourceFormat.DOC, doc.sourceFormat)
        assertEquals(listOf("Hello", "World"), paragraphTexts(doc.blocks))
        assertTrue(result.content.isNotEmpty())
    }

    @Test
    fun `chpx bold run produces bold text style`() {
        // sprmCFBold (0x0835) toggle = 1, operand u8.
        val grpprl = byteArrayOf(0x35, 0x08, 0x01)
        val result = parse(TestDocFactory.Spec("Bold\r", chpxGrpprl = grpprl))
        val para = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        val text = para.inlines.filterIsInstance<InlineNode.Text>().first()
        assertEquals(true, text.style.bold)
    }

    @Test
    fun `papx center alignment reaches paragraph style`() {
        // PAPX: u16 istd=0, sprmPjc (0x0403) = center (1).
        val grpprl = byteArrayOf(0x00, 0x00, 0x03, 0x04, 0x01)
        val result = parse(TestDocFactory.Spec("Centered\r", papxGrpprl = grpprl))
        val para = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        assertEquals(TextAlignment.CENTER, para.style.alignment)
    }

    @Test
    fun `encrypted doc reports encrypted diagnostic`() {
        val bytes = TestDocFactory.build(TestDocFactory.Spec("Secret\r", encrypted = true))
        val failure = runCatching { DocDocumentParser().parseDoc(bytes) }.exceptionOrNull()
        assertTrue(failure is EncryptedDocumentException)
    }

    @Test
    fun `cfb without WordDocument stream is rejected`() {
        val bytes = TestDocFactory.buildForeignCfb()
        val failure = runCatching { DocDocumentParser().parseDoc(bytes) }.exceptionOrNull()
        assertTrue(failure is ParseException)
        assertTrue(failure!!.message!!.contains("WordDocument"))
    }

    @Test
    fun `truncated cfb fails cleanly`() {
        val bytes = TestDocFactory.build(TestDocFactory.Spec("Truncated\r"))
            .copyOfRange(0, 600)
        val failure = runCatching { DocDocumentParser().parseDoc(bytes) }.exceptionOrNull()
        assertTrue(failure != null)
    }

    @Test
    fun `non cfb input is rejected`() {
        val failure = runCatching {
            DocDocumentParser().parseDoc("not a doc".toByteArray())
        }.exceptionOrNull()
        assertTrue(failure is ParseException)
    }
}
