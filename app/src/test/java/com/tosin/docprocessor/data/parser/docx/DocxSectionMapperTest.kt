package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.domain.document.model.BlockNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Section and package-level coverage: sectPr, settings, encryption, opaque parts. */
class DocxSectionMapperTest {

    private val w = DOCX_W_NS

    @Test
    fun `encrypted docx is rejected clearly and glossary parts are preserved`() {
        val error = try {
            DocxDocumentParser(mapOf("EncryptionInfo" to byteArrayOf(1))).parseEntries(
                mapOf("EncryptionInfo" to byteArrayOf(1))
            )
            null
        } catch (exception: ParseException) {
            exception
        }
        assertNotNull(error)
        assertEquals("Encrypted DOCX documents are not supported", error?.message)

        val entries = docxPackageEntries("<w:document $w><w:body/></w:document>").toMutableMap()
        entries["word/glossary/document.xml"] = "<w:glossaryDocument/>".toByteArray()
        val parsed = DocxDocumentParser(entries).parseEntries(entries)
        assertEquals("glossary", parsed.document.opaqueParts.single().role)
    }

    @Test
    fun `section extras and page backgrounds are parsed for in-flow sections`() {
        val xml = """
            <w:document $w xmlns:v="urn:schemas-microsoft-com:vml"
                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <w:background w:fill="ABCDEF"><v:background><v:fill r:id="bg"/></v:background></w:background>
              <w:body>
                <w:p><w:r><w:t>Section content</w:t></w:r></w:p>
                <w:sectPr>
                  <w:pgSz w:w="12240" w:h="15840"/>
                  <w:pgBorders><w:top w:val="single" w:sz="8" w:color="000000"/></w:pgBorders>
                  <w:lnNumType w:countBy="2"/>
                  <w:cols w:num="2" w:equalWidth="0">
                    <w:col w:w="3000"/><w:col w:w="5000"/>
                  </w:cols>
                  <w:footnotePr w:pos="pageBottom"/>
                  <w:vAlign w:val="center"/>
                  <w:pgNumType w:start="4"/>
                </w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent()
        val packageEntries = docxPackageEntries(xml).toMutableMap()
        packageEntries["word/_rels/document.xml.rels"] = """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="bg" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/bg.png"/>
            </Relationships>
        """.trimIndent().toByteArray()
        packageEntries["word/media/bg.png"] = byteArrayOf(8, 9, 10)

        val result = DocxDocumentParser(packageEntries).parseEntries(packageEntries)
        val section = result.document.blocks.filterIsInstance<BlockNode.SectionBreak>().single()
        assertEquals(2, section.style.page.columns)
        assertEquals(listOf(150.0, 250.0), section.style.page.columnWidths)
        assertEquals(2, section.style.page.lineNumberingStep)
        assertEquals("pageBottom", section.style.page.notePlacement)
        assertEquals("center", section.style.page.verticalAlign)
        assertEquals(4, section.style.pageNumberStart)
        assertEquals("ABCDEF", section.style.page.background)
        assertEquals("word/media/bg.png", section.style.page.backgroundImageResourceId)
        assertEquals(1.0, section.style.page.pageBorders?.top?.widthPoints!!, 0.01)
    }

    @Test
    fun `nextColumn section break type is preserved`() {
        val xml = """
            <w:document $w><w:body>
              <w:p><w:r><w:t>before</w:t></w:r></w:p>
              <w:p><w:pPr><w:sectPr><w:type w:val="nextColumn"/></w:sectPr></w:pPr></w:p>
              <w:p><w:r><w:t>after</w:t></w:r></w:p>
              <w:sectPr/>
            </w:body></w:document>
        """.trimIndent()
        val entries = docxPackageEntries(xml)
        val result = DocxDocumentParser(entries).parseEntries(entries)
        val types = result.document.blocks.filterIsInstance<BlockNode.SectionBreak>()
            .map { it.style.type }
        assertTrue(types.contains("nextColumn"))
    }

    @Test
    fun `sectPr nested in table cells stays aligned with section enumeration`() {
        val xml = """
            <w:document $w><w:body>
              <w:tbl><w:tr><w:tc>
                <w:p><w:pPr><w:sectPr><w:type w:val="nextColumn"/></w:sectPr></w:pPr>
                     <w:r><w:t>cell</w:t></w:r></w:p>
              </w:tc></w:tr></w:tbl>
              <w:p><w:r><w:t>after</w:t></w:r></w:p>
              <w:sectPr/>
            </w:body></w:document>
        """.trimIndent()
        val entries = docxPackageEntries(xml)
        val result = DocxDocumentParser(entries).parseEntries(entries)

        // Both sectPr elements are enumerated as sections …
        assertEquals(2, result.document.sections.size)
        // … and the in-table break is emitted in flow order inside the cell.
        fun breaks(blocks: List<BlockNode>): List<BlockNode.SectionBreak> = blocks.flatMap { block ->
            when (block) {
                is BlockNode.SectionBreak -> listOf(block)
                is BlockNode.Table -> block.rows.flatMap { row ->
                    row.cells.flatMap { cell -> breaks(cell.blocks) }
                }

                else -> emptyList()
            }
        }

        val emitted = breaks(result.document.blocks)
        assertEquals(2, emitted.size)
        assertEquals(listOf(1, 2), emitted.map { it.style.index })
        assertEquals("nextColumn", emitted.first().style.type)
    }

    @Test
    fun `track changes and do-not-track settings are parsed`() {
        val xml = """
            <w:document $w><w:body><w:p><w:r><w:t>text</w:t></w:r></w:p></w:body></w:document>
        """.trimIndent()
        val entries = docxPackageEntries(xml).toMutableMap()
        entries["word/_rels/document.xml.rels"] = """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="s1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/>
            </Relationships>
        """.trimIndent().toByteArray()
        entries["word/settings.xml"] = """
            <w:settings $w>
              <w:trackChanges/>
              <w:doNotTrackMoves/>
              <w:doNotTrackFormatting/>
            </w:settings>
        """.trimIndent().toByteArray()

        val result = DocxDocumentParser(entries).parseEntries(entries)

        assertTrue(result.document.settings.trackChanges)
        assertTrue(result.document.settings.doNotTrackMoves)
        assertTrue(result.document.settings.doNotTrackFormatting)
    }
}
