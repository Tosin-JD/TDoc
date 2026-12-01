package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Style and table coverage: table styles, banding and vertical merges. */
class DocxStylesTest {

    private val w = DOCX_W_NS

    @Test
    fun `table style contributes borders and banding flags`() {
        val styles = """
            <w:styles $w>
              <w:style w:type="table" w:styleId="Grid">
                <w:name w:val="Table Grid"/>
                <w:tblPr>
                  <w:tblBorders>
                    <w:top w:val="single" w:sz="8" w:color="FF0000"/>
                    <w:left w:val="single" w:sz="8" w:color="FF0000"/>
                    <w:bottom w:val="single" w:sz="8" w:color="FF0000"/>
                    <w:right w:val="single" w:sz="8" w:color="FF0000"/>
                    <w:insideH w:val="single" w:sz="4" w:color="000000"/>
                    <w:insideV w:val="single" w:sz="4" w:color="000000"/>
                  </w:tblBorders>
                </w:tblPr>
                <w:tblStylePr w:type="firstRow"/>
                <w:tblStylePr w:type="band1Horz"/>
              </w:style>
            </w:styles>
        """.trimIndent()
        val xml = """
            <w:document $w>
              <w:body>
                <w:tbl>
                  <w:tblPr><w:tblStyle w:val="Grid"/></w:tblPr>
                  <w:tr><w:tc><w:p><w:r><w:t>c</w:t></w:r></w:p></w:tc></w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml, stylesXml = styles))
            .parseEntries(docxPackageEntries(xml, stylesXml = styles))

        val table = result.document.blocks.single() as BlockNode.Table
        assertEquals("single", table.style.borders.top?.style)
        assertEquals(1.0, table.style.borders.top?.widthPoints!!, 0.01)
        assertEquals("FF0000", table.style.borders.top?.color)
        assertTrue(table.style.banding.firstRow)
        assertTrue(table.style.banding.band1)
        // The style catalogue exposes the same resolved banding.
        assertTrue(result.document.styles.tableStyles.getValue("Grid").banding.firstRow)
    }

    @Test
    fun `vertical merge continue cells keep their semantics`() {
        val xml = """
            <w:document $w>
              <w:body>
                <w:tbl>
                  <w:tr>
                    <w:tc><w:tcPr><w:vMerge w:val="restart"/></w:tcPr><w:p><w:r><w:t>a</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:tcPr><w:vMerge/></w:tcPr><w:p/></w:tc>
                  </w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent()

        val result = DocxDocumentParser(docxPackageEntries(xml)).parseEntries(docxPackageEntries(xml))

        val table = result.document.blocks.single() as BlockNode.Table
        assertEquals(VerticalMerge.RESTART, table.rows[0].cells[0].style.verticalMerge)
        assertEquals(VerticalMerge.CONTINUE, table.rows[1].cells[0].style.verticalMerge)
        assertNotNull(table.rows[1].cells[0])
    }
}
