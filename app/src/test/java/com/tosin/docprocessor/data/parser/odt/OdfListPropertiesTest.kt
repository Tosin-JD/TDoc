package com.tosin.docprocessor.data.parser.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** List coverage: numbering restart/start and definition lists. */
class OdfListPropertiesTest {

    private val ns = OdfTestNamespaces

    private fun parse(contentXml: String) = parseOdtContent(contentXml)

    @Test
    fun `odf list restart resets numbering and honors explicit start`() {
        val content = """
            <office:document-content $ns>
              <office:automatic-styles>
                <text:list-style style:name="numbered">
                  <text:list-level-style-number text:level="1" text:num-format="1" style:num-suffix="."/>
                </text:list-style>
              </office:automatic-styles>
              <office:body><office:text>
                <text:list text:style-name="numbered"><text:list-item><text:p>one</text:p></text:list-item></text:list>
                <text:list text:style-name="numbered"><text:list-item><text:p>two</text:p></text:list-item></text:list>
                <text:list text:style-name="numbered" text:restart="true" text:start="5">
                  <text:list-item><text:p>five</text:p></text:list-item>
                </text:list>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent()

        val lists = parse(content).document.blocks.filterIsInstance<BlockNode.ListBlock>()
        assertEquals(listOf("1.", "2.", "5."), lists.map { it.items.single().marker?.text })
    }

    @Test
    fun `odf section styles bind master pages and definition lists stay structured`() {
        val styles = """
            <office:document-styles $ns>
              <office:automatic-styles>
                <style:page-layout style:name="layout1">
                  <style:page-layout-properties fo:page-width="8.5in"/>
                </style:page-layout>
              </office:automatic-styles>
              <office:styles>
                <style:style style:name="sectionStyle" style:family="section" style:master-page-name="First"/>
              </office:styles>
              <office:master-styles>
                <style:master-page style:name="First" style:page-layout-name="layout1"/>
              </office:master-styles>
            </office:document-styles>
        """.trimIndent()
        val content = """
            <office:document-content $ns>
              <office:body><office:text>
                <text:section text:style-name="sectionStyle">
                  <text:p>Section paragraph</text:p>
                </text:section>
                <text:definition-list>
                  <text:definition>
                    <text:term><text:p>Term</text:p></text:term>
                    <text:definition><text:p>Definition</text:p></text:definition>
                  </text:definition>
                </text:definition-list>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent()

        val result = parseOdtPackage(content, styles)
        val sectionBreak = result.document.blocks.first() as BlockNode.SectionBreak
        assertEquals("First", sectionBreak.style.masterPageName)
        assertEquals(612.0, sectionBreak.style.page.widthPoints!!, 0.01)
        val list = result.document.blocks.filterIsInstance<BlockNode.ListBlock>().single()
        val itemText = list.items.single().blocks.filterIsInstance<BlockNode.Paragraph>()
            .flatMap { it.inlines }.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        assertTrue(itemText.contains("Term"))
        assertTrue(itemText.contains("Definition"))
    }
}
