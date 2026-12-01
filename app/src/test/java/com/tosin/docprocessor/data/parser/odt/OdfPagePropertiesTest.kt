package com.tosin.docprocessor.data.parser.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Page-level ODF coverage: master pages, settings, captions and objects. */
class OdfPagePropertiesTest {

    private val ns = OdfTestNamespaces

    @Test
    fun `odf master page changes emit section breaks and bind page geometry`() {
        val styles = """
            <office:document-styles $ns>
              <office:automatic-styles>
                <style:page-layout style:name="layout1">
                  <style:page-layout-properties fo:page-width="8.5in" fo:page-height="11in"
                    fo:background-color="#eeeeee"/>
                </style:page-layout>
                <style:page-layout style:name="layout2">
                  <style:page-layout-properties fo:page-width="6in" fo:page-height="9in"/>
                </style:page-layout>
              </office:automatic-styles>
              <office:master-styles>
                <style:master-page style:name="First" style:page-layout-name="layout1">
                  <style:background-image xlink:href="Pictures/page.png"/>
                </style:master-page>
                <style:master-page style:name="Second" style:page-layout-name="layout2"/>
              </office:master-styles>
            </office:document-styles>
        """.trimIndent()
        val content = """
            <office:document-content $ns>
              <office:automatic-styles>
                <style:style style:name="p1" style:family="paragraph" style:master-page-name="First"/>
                <style:style style:name="p2" style:family="paragraph" style:master-page-name="Second"/>
              </office:automatic-styles>
              <office:body><office:text>
                <text:p text:style-name="p1">First section</text:p>
                <text:p text:style-name="p2">Second section</text:p>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent()

        val result = parseOdtPackage(content, styles, mapOf("Pictures/page.png" to byteArrayOf(3, 2, 1)))
        val section = result.document.blocks.first() as BlockNode.SectionBreak
        assertEquals("First", section.style.masterPageName)
        assertEquals(612.0, section.style.page.widthPoints!!, 0.01)
        assertEquals("#eeeeee", section.style.page.background)
        assertEquals("Pictures/page.png", section.style.page.backgroundImageResourceId)
        assertEquals(2, result.document.blocks.filterIsInstance<BlockNode.Paragraph>().size)
        val breaks = result.document.blocks.filterIsInstance<BlockNode.SectionBreak>()
        assertEquals(2, breaks.size)
        assertEquals("Second", breaks[1].style.masterPageName)
        assertEquals(432.0, breaks[1].style.page.widthPoints!!, 0.01)
    }

    @Test
    fun `odf settings and figure captions are retained`() {
        val content = """
            <office:document-content $ns>
              <office:body><office:text>
                <draw:frame>
                  <draw:image xlink:href="Pictures/image.png"/>
                  <draw:caption><text:p>Figure caption</text:p></draw:caption>
                </draw:frame>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent()
        val packageEntries = odfEntries(content).toMutableMap()
        packageEntries["Pictures/image.png"] = byteArrayOf(1, 2, 3)
        packageEntries["settings.xml"] = """
            <office:document-settings $ns
                xmlns:config="urn:oasis:names:tc:opendocument:xmlns:config:1.0">
              <office:settings><config:config-item-set config:name="ooo:configuration-settings">
                <config:config-item config:name="DefaultTabStop" config:type="double">0.5"</config:config-item>
              </config:config-item-set></office:settings>
            </office:document-settings>
        """.trimIndent().toByteArray()

        val result = OdtDocumentParser(packageEntries).parseEntries(packageEntries)
        val figure = result.document.blocks.single() as BlockNode.Figure
        assertEquals(
            "Figure caption",
            figure.caption.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        )
        assertEquals(36.0, result.document.settings.defaultTabStopPoints!!, 0.01)
    }

    @Test
    fun `odf charts and embedded objects keep descriptive opaque metadata`() {
        val content = """
            <office:document-content $ns>
              <office:body><office:text>
                <draw:frame><draw:chart><svg:title>Quarterly sales</svg:title></draw:chart></draw:frame>
                <draw:frame><draw:object draw:class-id="com.example.Sheet"/></draw:frame>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent()

        val blocks = parseOdtContent(content).document.blocks
        val opaque = blocks.filterIsInstance<BlockNode.Opaque>()
        assertEquals(1, opaque.size)
        assertTrue(opaque[0].node.reason.orEmpty().contains("Quarterly sales"))
        // draw:object now maps to an editable OleObject node (WF-I22) instead
        // of an opaque placeholder; class-id is preserved as programId.
        val ole = blocks.filterIsInstance<BlockNode.OleObject>().single()
        assertEquals("com.example.Sheet", ole.info.programId)
    }
}
