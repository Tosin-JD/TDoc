package com.tosin.docprocessor.data.parser.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-F4/F5/F7/F10/F13/F14 coverage for rich ODF list import. */
class OdfListNumberingTest {

    private val ns = """
        xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
        xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
        xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
        xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
    """.trimIndent()

    private fun entries(contentXml: String): Map<String, ByteArray> = mapOf(
        "mimetype" to "application/vnd.oasis.opendocument.text".toByteArray(),
        "content.xml" to contentXml.toByteArray(),
        "styles.xml" to "<office:document-styles $ns><office:styles/></office:document-styles>".toByteArray()
    )

    private fun parse(contentXml: String) =
        OdtDocumentParser(entries(contentXml)).parseEntries(entries(contentXml))

    @Test
    fun `legal prefix suffix font and size are preserved`() {
        val content = """
            <office:document-content $ns>
              <office:automatic-styles>
                <text:list-style style:name="legal">
                  <text:list-level-style-number text:level="1" text:num-format="1" style:num-suffix=".">
                    <style:text-properties fo:font-family="Arial" fo:font-size="12pt"/>
                  </text:list-level-style-number>
                  <text:list-level-style-number text:level="2" text:num-format="1" style:num-prefix="%1.%2." style:num-suffix="">
                    <style:text-properties fo:font-family="Arial" fo:font-size="12pt"/>
                  </text:list-level-style-number>
                </text:list-style>
              </office:automatic-styles>
              <office:body><office:text>
                <text:list text:style-name="legal" text:restart="true" text:start="3">
                  <text:list-item><text:p>chapter</text:p></text:list-item>
                  <text:list-item><text:list text:style-name="legal">
                    <text:list-item><text:p>section</text:p></text:list-item>
                  </text:list></text:list-item>
                </text:list>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent()

        val result = parse(content)
        val markers = markers(result.document.blocks)
        val parent = markers.first { it.level == 0 }
        val child = markers.first { it.level == 1 }

        assertTrue(parent.restart)
        assertEquals(3, parent.startOverride)
        assertEquals("Arial", parent.bulletFont)
        assertEquals(12f, parent.bulletSizePoints)
        assertTrue(child.isLegal)
        assertTrue(child.levelText!!.contains("%1"))
        assertTrue(child.levelText!!.contains("%2"))
    }

    @Test
    fun `wingdings checkbox glyphs become Unicode checkbox markers`() {
        val content = """
            <office:document-content $ns>
              <office:automatic-styles>
                <text:list-style style:name="checks">
                  <text:list-level-style-bullet text:level="1" text:bullet-char="§">
                    <style:text-properties style:font-name="Wingdings" fo:font-size="14pt"/>
                  </text:list-level-style-bullet>
                </text:list-style>
              </office:automatic-styles>
              <office:body><office:text>
                <text:list text:style-name="checks">
                  <text:list-item><text:p>done</text:p></text:list-item>
                </text:list>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent()

        val marker = markers(parse(content).document.blocks).single()
        assertTrue(marker.isCheckbox)
        assertTrue(marker.isChecked)
        assertEquals("☑", marker.levelText)
        assertEquals(14f, marker.bulletSizePoints)
    }

    private fun markers(nodes: List<BlockNode>): List<ListMarker> = nodes.flatMap { node ->
        when (node) {
            is BlockNode.ListBlock -> node.items.flatMap { item ->
                listOfNotNull(item.marker) + markers(item.blocks)
            }
            is BlockNode.Paragraph -> listOfNotNull(node.listMarker)
            else -> emptyList()
        }
    }
}
