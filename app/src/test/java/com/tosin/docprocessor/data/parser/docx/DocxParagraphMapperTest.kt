package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Paragraph/inline coverage: theme resolution, merges and revision nodes. */
class DocxParagraphMapperTest {

    private val w = DOCX_W_NS

    @Test
    fun `theme font and tint resolve to concrete run style`() {
        val xml = """
            <w:document $w>
              <w:body><w:p><w:r><w:rPr>
                <w:rFonts w:asciiTheme="minorHAnsi" w:hAnsiTheme="minorHAnsi"/>
                <w:color w:themeColor="accent1" w:themeTint="80"/>
              </w:rPr><w:t>themed</w:t></w:r></w:p></w:body>
            </w:document>
        """.trimIndent()
        val packageEntries = docxPackageEntries(xml).toMutableMap()
        packageEntries["word/theme/theme1.xml"] = """
            <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <a:themeElements>
                <a:fontScheme name="Office">
                  <a:majorFont><a:latin typeface="Major"/></a:majorFont>
                  <a:minorFont><a:latin typeface="Minor"/></a:minorFont>
                </a:fontScheme>
                <a:clrScheme name="Office">
                  <a:accent1><a:srgbClr val="336699"/></a:accent1>
                </a:clrScheme>
              </a:themeElements>
            </a:theme>
        """.trimIndent().toByteArray()

        val parsed = DocxDocumentParser(packageEntries).parseEntries(packageEntries)
        val paragraph = parsed.document.blocks.single() as BlockNode.Paragraph
        val style = paragraph.inlines.filterIsInstance<InlineNode.Text>().single().style
        assertEquals("Minor", style.fontAscii)
        assertEquals("Minor", style.fontHAnsi)
        assertEquals("99B2CC", style.color)
    }

    @Test
    fun `cell margins and horizontal merges are parsed`() {
        val xml = """
            <w:document $w>
              <w:body>
                <w:tbl>
                  <w:tblPr>
                    <w:tblCellMar>
                      <w:top w:w="60" w:type="dxa"/>
                      <w:left w:w="108" w:type="dxa"/>
                      <w:bottom w:w="60" w:type="dxa"/>
                      <w:right w:w="108" w:type="dxa"/>
                    </w:tblCellMar>
                  </w:tblPr>
                  <w:tr>
                    <w:tc>
                      <w:tcPr><w:hMerge w:val="restart"/></w:tcPr>
                      <w:p><w:r><w:t>anchor</w:t></w:r></w:p>
                    </w:tc>
                    <w:tc>
                      <w:tcPr><w:hMerge w:val="continue"/></w:tcPr>
                      <w:p><w:r><w:t>covered1</w:t></w:r></w:p>
                    </w:tc>
                    <w:tc>
                      <w:tcPr><w:hMerge w:val="continue"/></w:tcPr>
                      <w:p><w:r><w:t>covered2</w:t></w:r></w:p>
                    </w:tc>
                  </w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))

        val table = result.document.blocks.single() as BlockNode.Table
        // All three cells are one horizontal merge → one anchor cell with span 3.
        assertEquals(1, table.rows.single().cells.size)
        assertEquals(3, table.rows.single().cells[0].style.gridSpan)
        assertEquals(5.4, table.style.cellMargins?.left?.widthPoints!!, 0.01)
        assertEquals(3.0, table.style.cellMargins?.top?.widthPoints!!, 0.01)
    }

    @Test
    fun `w sym hex character codes decode to symbol glyphs`() {
        val xml = """
            <w:document $w>
              <w:body><w:p>
                <w:r><w:sym w:font="Wingdings" w:char="F0FC"/></w:r>
                <w:r><w:sym w:font="Wingdings" w:char="F0B7"/></w:r>
                <w:r><w:sym w:char="0041"/></w:r>
              </w:p></w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))
        val symbols = (result.document.blocks.single() as BlockNode.Paragraph).inlines
            .filterIsInstance<InlineNode.Symbol>()

        assertEquals(3, symbols.size)
        // Wingdings F0FC maps to a check glyph, not the literal hex text.
        assertEquals("✓", symbols[0].characterCode)
        assertEquals("Wingdings", symbols[0].font)
        // F0B7 resolves through the symbol PUA map.
        assertEquals("•", symbols[1].characterCode)
        // Plain hex without a symbol font decodes to the code point ('A').
        assertEquals("A", symbols[2].characterCode)
    }

    @Test
    fun `block-level moves and run format changes become revision nodes`() {
        val xml = """
            <w:document $w>
              <w:body>
                <w:moveFrom w:author="Ann" w:date="2024-01-01T00:00:00Z">
                  <w:p><w:r><w:t>moved away</w:t></w:r></w:p>
                </w:moveFrom>
                <w:p>
                  <w:r>
                    <w:rPr><w:rPrChange w:author="Bob" w:date="2024-02-01T00:00:00Z"><w:rPr/></w:rPrChange></w:rPr>
                    <w:t>reformatted</w:t>
                  </w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))

        val move = result.document.blocks[0] as BlockNode.RevisionBlock
        assertEquals(RevisionKind.MOVE_FROM, move.kind)
        assertEquals("Ann", move.author)
        assertTrue(move.blocks.first() is BlockNode.Paragraph)

        val paragraph = result.document.blocks[1] as BlockNode.Paragraph
        val revision = paragraph.inlines.single() as InlineNode.Revision
        assertEquals(RevisionKind.FORMAT_CHANGE, revision.kind)
        assertEquals("Bob", revision.author)
        assertTrue(revision.children.first() is InlineNode.Text)
    }
}
