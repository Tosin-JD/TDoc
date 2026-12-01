package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.domain.document.BlankParagraphPolicy
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import com.tosin.docprocessor.domain.document.model.style.Shading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Blank-paragraph collapse policy and DOCX import integration. */
class DocxBlankParagraphPolicyTest {

    private val w = DOCX_W_NS

    private fun blank(style: ParagraphStyle = ParagraphStyle()) =
        BlockNode.Paragraph(inlines = emptyList(), style = style)

    private fun text(value: String) =
        BlockNode.Paragraph(inlines = listOf(InlineNode.Text(value)))

    @Test
    fun `three consecutive blanks collapse to one`() {
        val out = BlankParagraphPolicy.normalize(listOf(blank(), blank(), blank()))
        assertEquals(1, out.size)
        assertTrue(BlankParagraphPolicy.isRedundantBlank(out.single()))
    }

    @Test
    fun `leading blank is preserved as a single spacer`() {
        val out = BlankParagraphPolicy.normalize(listOf(blank(), text("a"), text("b")))
        assertEquals(3, out.size)
        assertTrue(BlankParagraphPolicy.isRedundantBlank(out[0]))
    }

    @Test
    fun `single blank between content is kept`() {
        val out = BlankParagraphPolicy.normalize(listOf(text("a"), blank(), text("b")))
        assertEquals(3, out.size)
    }

    @Test
    fun `trailing blanks are removed`() {
        val out = BlankParagraphPolicy.normalize(listOf(text("a"), blank(), blank(), blank()))
        assertEquals(listOf(text("a")), out)
    }

    @Test
    fun `blanks before trailing section break are removed but break remains`() {
        val section = BlockNode.SectionBreak(SectionStyle())
        val out = BlankParagraphPolicy.normalize(
            listOf(text("a"), blank(), blank(), section)
        )
        assertEquals(listOf(text("a"), section), out)
    }

    @Test
    fun `interior section break keeps its preceding blank`() {
        val section = BlockNode.SectionBreak(SectionStyle())
        val out = BlankParagraphPolicy.normalize(
            listOf(text("a"), blank(), section, text("b"))
        )
        assertEquals(4, out.size)
        assertTrue(out[1] is BlockNode.Paragraph)
        assertEquals(section, out[2])
    }

    @Test
    fun `blank with list marker is significant`() {
        val marked = BlockNode.Paragraph(
            inlines = emptyList(),
            listMarker = ListMarker(text = "•", level = 0, ordered = false)
        )
        assertTrue(!BlankParagraphPolicy.isRedundantBlank(marked))
        val out = BlankParagraphPolicy.normalize(listOf(text("a"), marked, text("b")))
        assertEquals(3, out.size)
        assertEquals(marked, out[1])
    }

    @Test
    fun `blank with bookmark or field anchor is significant`() {
        val anchored = BlockNode.Paragraph(
            inlines = listOf(InlineNode.BookmarkBoundary(bookmarkId = "bm1", name = "bm1"))
        )
        assertTrue(!BlankParagraphPolicy.isRedundantBlank(anchored))
    }

    @Test
    fun `blank with border shading or spacing is significant`() {
        val bordered = blank(ParagraphStyle(shading = Shading(fill = "FFFF00")))
        val spaced = blank(ParagraphStyle(spaceAfterPoints = 12.0))
        val kept = blank(ParagraphStyle(pageBreakBefore = true))
        assertTrue(!BlankParagraphPolicy.isRedundantBlank(bordered))
        assertTrue(!BlankParagraphPolicy.isRedundantBlank(spaced))
        assertTrue(!BlankParagraphPolicy.isRedundantBlank(kept))
    }

    @Test
    fun `authored paragraph switches keep a blank significant`() {
        assertTrue(!BlankParagraphPolicy.isRedundantBlank(blank(ParagraphStyle(contextualSpacing = true))))
        assertTrue(!BlankParagraphPolicy.isRedundantBlank(blank(ParagraphStyle(widowControl = false))))
        assertTrue(!BlankParagraphPolicy.isRedundantBlank(blank(ParagraphStyle(outlineLevel = 1))))
        assertTrue(!BlankParagraphPolicy.isRedundantBlank(blank(ParagraphStyle(autoHyphenate = true))))
    }

    @Test
    fun `named style id makes a blank significant`() {
        val styled = blank(ParagraphStyle(styleId = "Quote"))
        assertTrue(!BlankParagraphPolicy.isRedundantBlank(styled))
        val normal = blank(ParagraphStyle(styleId = "Normal"))
        assertTrue(BlankParagraphPolicy.isRedundantBlank(normal))
    }

    @Test
    fun `non paragraph blocks are preserved in order`() {
        val heading = BlockNode.Heading(inlines = listOf(InlineNode.Text("H")), level = 1)
        val table = BlockNode.Table(rows = emptyList())
        val out = BlankParagraphPolicy.normalize(
            listOf(blank(), heading, blank(), table, blank())
        )
        assertEquals(listOf(blank(), heading, blank(), table), out)
    }

    @Test
    fun `all blank document yields one paragraph`() {
        val out = BlankParagraphPolicy.normalize(listOf(blank(), blank()))
        assertEquals(1, out.size)
        assertTrue(out.single() is BlockNode.Paragraph)
    }

    @Test
    fun `only blanks plus section break keeps one paragraph`() {
        val section = BlockNode.SectionBreak(SectionStyle())
        val out = BlankParagraphPolicy.normalize(listOf(blank(), blank(), section))
        assertEquals(listOf(BlockNode.Paragraph(inlines = emptyList()), section), out)
    }

    @Test
    fun `normalization is idempotent`() {
        val input = listOf(blank(), text("a"), blank(), blank(), blank(), text("b"), blank())
        val once = BlankParagraphPolicy.normalize(input)
        assertEquals(once, BlankParagraphPolicy.normalize(once))
    }

    @Test
    fun `docx import collapses blank runs and trims trailing blanks`() {
        val xml = """
            <w:document $w>
              <w:body>
                <w:p><w:r><w:t>First</w:t></w:r></w:p>
                <w:p/><w:p/><w:p/>
                <w:p><w:r><w:t>Second</w:t></w:r></w:p>
                <w:p/><w:p/><w:p/><w:p/>
                <w:sectPr/>
              </w:body>
            </w:document>
        """.trimIndent()
        val entries = docxPackageEntries(xml)
        val result = DocxDocumentParser(entries).parseEntries(entries)

        val paragraphs = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
        assertEquals(3, paragraphs.size)
        assertTrue(BlankParagraphPolicy.isRedundantBlank(paragraphs[1]))
        assertTrue(result.document.blocks.last() is BlockNode.SectionBreak)
        // Flat editor projection agrees with the block model.
        val contentParagraphs =
            result.content.filterIsInstance<com.tosin.docprocessor.domain.model.DocumentElement.Paragraph>()
        assertEquals(3, contentParagraphs.size)
    }

    @Test
    fun `docx blank with bookmark survives import`() {
        val xml = """
            <w:document $w>
              <w:body>
                <w:p><w:r><w:t>First</w:t></w:r></w:p>
                <w:p><w:bookmarkStart w:id="1" w:name="mark"/><w:bookmarkEnd w:id="1"/></w:p>
                <w:p><w:r><w:t>Second</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val entries = docxPackageEntries(xml)
        val result = DocxDocumentParser(entries).parseEntries(entries)
        val paragraphs = result.document.blocks.filterIsInstance<BlockNode.Paragraph>()
        assertEquals(3, paragraphs.size)
    }
}
