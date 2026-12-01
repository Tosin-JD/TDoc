package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.docx.mapper.DocxTableMapper
import com.tosin.docprocessor.domain.document.model.style.TableLookFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.xml.parsers.DocumentBuilderFactory

class DocxTableLookTest {

    private fun parseElement(xml: String) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
    }.newDocumentBuilder().parse(xml.byteInputStream()).documentElement

    @Test
    fun `parses explicit tblLook attributes`() {
        val xml = """
            <w:tblLook xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                       w:firstRow="1" w:lastRow="0" w:firstColumn="1" w:lastColumn="0"
                       w:noHBand="0" w:noVBand="1"/>
        """.trimIndent()
        val flags = DocxTableMapper.parseTableLook(parseElement(xml))

        assertTrue(flags.firstRow)
        assertFalse(flags.lastRow)
        assertTrue(flags.firstColumn)
        assertFalse(flags.lastColumn)
        assertFalse(flags.noHorizontalBanding)
        assertTrue(flags.noVerticalBanding)
    }

    @Test
    fun `parses legacy hex bitmask val=04A0`() {
        // 0x04A0 = 0x0400 (noVBand) | 0x0080 (firstColumn) | 0x0020 (firstRow)
        val xml = """
            <w:tblLook xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                       w:val="04A0"/>
        """.trimIndent()
        val flags = DocxTableMapper.parseTableLook(parseElement(xml))

        assertTrue(flags.firstRow)
        assertFalse(flags.lastRow)
        assertTrue(flags.firstColumn)
        assertFalse(flags.lastColumn)
        assertFalse(flags.noHorizontalBanding)
        assertTrue(flags.noVerticalBanding)
    }

    @Test
    fun `returns Default when tblLook is null`() {
        assertEquals(TableLookFlags.Default, DocxTableMapper.parseTableLook(null))
    }
}
