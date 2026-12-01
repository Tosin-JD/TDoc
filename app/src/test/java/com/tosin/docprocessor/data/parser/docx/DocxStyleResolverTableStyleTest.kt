package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.docx.resolve.DocxStyleResolver
import com.tosin.docprocessor.domain.document.model.style.TableRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import javax.xml.parsers.DocumentBuilderFactory

class DocxStyleResolverTableStyleTest {

    @Test
    fun `built-in TableGrid identity does not invent missing borders`() {
        val stylesXml = """
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:style w:type="table" w:styleId="TableGrid">
                <w:name w:val="Table Grid"/>
              </w:style>
            </w:styles>
        """.trimIndent()
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(stylesXml.byteInputStream())

        val style = DocxStyleResolver.parse(doc).tableStyle("TableGrid")

        assertEquals(false, style.borders.hasAny())
        assertEquals(null, style.insideBorders)
    }

    @Test
    fun `parses tblStylePr tcPr shading and borders for firstRow and banded rows`() {
        val stylesXml = """
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:style w:type="table" w:styleId="GridTable4-Accent1">
                <w:name w:val="Grid Table 4 - Accent 1"/>
                <w:tblStylePr w:type="firstRow">
                  <w:tcPr>
                    <w:shd w:val="clear" w:color="auto" w:fill="4472C4"/>
                    <w:tcBorders>
                      <w:bottom w:val="single" w:sz="12" w:space="0" w:color="2F5597"/>
                    </w:tcBorders>
                  </w:tcPr>
                </w:tblStylePr>
                <w:tblStylePr w:type="band1Horz">
                  <w:tcPr>
                    <w:shd w:val="clear" w:color="auto" w:fill="D9E2F3"/>
                  </w:tcPr>
                </w:tblStylePr>
                <w:tblStylePr w:type="band2Horz">
                  <w:tcPr>
                    <w:shd w:val="clear" w:color="auto" w:fill="FFFFFF"/>
                  </w:tcPr>
                </w:tblStylePr>
              </w:style>
            </w:styles>
        """.trimIndent()

        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(stylesXml.byteInputStream())
        val resolver = DocxStyleResolver.parse(doc)
        val tableStyle = resolver.tableStyle("GridTable4-Accent1")

        val firstRow = tableStyle.regions[TableRegion.FIRST_ROW]
        assertNotNull(firstRow)
        assertEquals("4472C4", firstRow?.shading?.fill)
        assertEquals("2F5597", firstRow?.borders?.bottom?.color)

        val band1 = tableStyle.regions[TableRegion.BAND1_HORIZONTAL]
        assertNotNull(band1)
        assertEquals("D9E2F3", band1?.shading?.fill)

        val band2 = tableStyle.regions[TableRegion.BAND2_HORIZONTAL]
        assertNotNull(band2)
        assertEquals("FFFFFF", band2?.shading?.fill)
    }
}
