package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-F4/F5/F7/F10–F14 coverage for rich DOCX numbering import. */
class DocxListNumberingTest {

    private fun entries(documentXml: String): Map<String, ByteArray> = linkedMapOf(
        "[Content_Types].xml" to """
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
        """.trimIndent().toByteArray(),
        "_rels/.rels" to """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
            </Relationships>
        """.trimIndent().toByteArray(),
        "word/document.xml" to documentXml.toByteArray(),
        "word/numbering.xml" to NUMBERING.toByteArray()
    )

    private fun paragraph(numId: Int, ilvl: Int = 0, text: String = "item") = """
        <w:p>
          <w:pPr><w:numPr><w:ilvl w:val="$ilvl"/><w:numId w:val="$numId"/></w:numPr></w:pPr>
          <w:r><w:t>$text</w:t></w:r>
        </w:p>
    """.trimIndent()

    @Test
    fun `legal level metadata font size and placeholders are preserved`() {
        val xml = document(paragraph(42), paragraph(42, ilvl = 1, text = "child"))
        val parsed = DocxDocumentParser(entries(xml)).parseEntries(entries(xml))
        val markers = markers(parsed.document.blocks)

        val parent = markers.first { it.numId == "42" && it.level == 0 }
        assertTrue(parent.isLegal)
        assertTrue(parent.levelText!!.contains("%1"))
        assertEquals("Arial", parent.bulletFont)
        assertEquals(12f, parent.bulletSizePoints)
        assertEquals("builtin:legal", parent.templateId)

        val child = markers.first { it.numId == "42" && it.level == 1 }
        assertTrue(child.levelText!!.contains("%1"))
        assertTrue(child.levelText!!.contains("%2"))
        assertEquals("1.1.", child.text)
    }

    @Test
    fun `start override and continuation identity are preserved`() {
        val xml = document(
            paragraph(43, text = "five"),
            paragraph(44, text = "six")
        )
        val parsed = DocxDocumentParser(entries(xml)).parseEntries(entries(xml))
        val markers = markers(parsed.document.blocks)

        val restarted = markers.first { it.numId == "43" }
        assertEquals(5, restarted.startOverride)
        assertTrue(restarted.restart)
        assertEquals("5.", restarted.text)

        val continued = markers.first { it.numId == "44" }
        assertEquals("43", continued.continueFromListId)
        assertEquals("3.", continued.text)
    }

    @Test
    fun `checkbox bullet glyphs are recognized and checked`() {
        val xml = document(paragraph(45, text = "done"))
        val parsed = DocxDocumentParser(entries(xml)).parseEntries(entries(xml))
        val marker = markers(parsed.document.blocks).single()

        assertTrue(marker.isCheckbox)
        assertTrue(marker.isChecked)
        assertEquals("☑", marker.levelText)
        assertEquals("builtin:checkboxes", marker.templateId)
    }

    private fun document(vararg paragraphs: String) = """
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
          <w:body>${paragraphs.joinToString("\n")}</w:body>
        </w:document>
    """.trimIndent()

    private fun markers(nodes: List<BlockNode>): List<ListMarker> = nodes.flatMap { node ->
        when (node) {
            is BlockNode.ListBlock -> node.items.flatMap { item ->
                listOfNotNull(item.marker) + markers(item.blocks)
            }
            is BlockNode.Paragraph -> listOfNotNull(node.listMarker)
            else -> emptyList()
        }
    }

    companion object {
        private val NUMBERING = """
            <w:numbering xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:abstractNum w:abstractNumId="7">
                <w:lvl w:ilvl="0">
                  <w:start w:val="3"/>
                  <w:numFmt w:val="decimal"/>
                  <w:lvlText w:val="%1."/>
                  <w:pPr><w:ind w:left="720"/></w:pPr>
                  <w:rPr><w:rFonts w:ascii="Arial"/><w:sz w:val="24"/></w:rPr>
                  <w:isLgl/>
                </w:lvl>
                <w:lvl w:ilvl="1">
                  <w:start w:val="1"/>
                  <w:numFmt w:val="decimal"/>
                  <w:lvlText w:val="%1.%2."/>
                  <w:rPr><w:rFonts w:ascii="Arial"/><w:sz w:val="24"/></w:rPr>
                  <w:isLgl/>
                </w:lvl>
              </w:abstractNum>
              <w:abstractNum w:abstractNumId="8">
                <w:lvl w:ilvl="0">
                  <w:start w:val="1"/>
                  <w:numFmt w:val="bullet"/>
                  <w:lvlText w:val="☑"/>
                </w:lvl>
              </w:abstractNum>
              <w:num w:numId="42"><w:abstractNumId w:val="7"/></w:num>
              <w:num w:numId="43">
                <w:abstractNumId w:val="7"/>
                <w:lvlOverride w:ilvl="0"><w:startOverride w:val="5"/></w:lvlOverride>
              </w:num>
              <w:num w:numId="44"><w:abstractNumId w:val="7"/></w:num>
              <w:num w:numId="45"><w:abstractNumId w:val="8"/></w:num>
            </w:numbering>
        """.trimIndent()
    }
}
