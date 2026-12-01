package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.data.writer.docx.DocxXmlSerializer
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Blank normalization must be stable across a save/reopen cycle: parsing a DOCX
 * with redundant blanks, exporting the flat editor model, and reparsing must not
 * grow the blank count.
 */
class DocxBlankParagraphRoundTripTest {

    private val w = DOCX_W_NS

    private fun parse(xml: String) = docxPackageEntries(xml).let { entries ->
        DocxDocumentParser(entries).parseEntries(entries)
    }

    private fun paragraphsOf(xml: String): List<String> =
        parse(xml).document.blocks.filterIsInstance<BlockNode.Paragraph>().map { paragraph ->
            paragraph.inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        }

    @Test
    fun `blank runs stay collapsed and trailing blanks do not grow after save and reopen`() {
        val sourceXml = """
            <w:document $w>
              <w:body>
                <w:p><w:r><w:t>First</w:t></w:r></w:p>
                <w:p/><w:p/><w:p/>
                <w:p><w:r><w:t>Second</w:t></w:r></w:p>
                <w:p/><w:p/><w:p/><w:p/><w:p/>
                <w:sectPr/>
              </w:body>
            </w:document>
        """.trimIndent()

        val first = parse(sourceXml)
        val firstParagraphs = first.document.blocks.filterIsInstance<BlockNode.Paragraph>()
        assertEquals(3, firstParagraphs.size)
        assertTrue(first.document.blocks.last() is BlockNode.SectionBreak)

        fun roundTrip(round: ParsedDocument): String {
            val exported = LegacyDocumentExportAdapter().adapt(
                LegacyElementAdapter().adapt(round),
                round
            )
            return DocxXmlSerializer().document(exported, emptyMap())
        }

        val savedXml = roundTrip(first.document)
        val second = parse(savedXml)
        val secondParagraphs = second.document.blocks.filterIsInstance<BlockNode.Paragraph>()
        assertEquals(listOf("First", "", "Second"), paragraphsOf(savedXml))
        assertEquals(firstParagraphs.size, secondParagraphs.size)

        val savedAgainXml = roundTrip(second.document)
        assertEquals(paragraphsOf(savedXml), paragraphsOf(savedAgainXml))
    }
}
