package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * OOXML `w:spacing` semantics: `w:line` is a 240ths multiplier under the
 * default `auto` rule and absolute twips under `exact`/`atLeast`. A missing
 * `w:lineRule` must resolve to `auto`, never inherit a base style's rule.
 */
class DocxLineSpacingParsingTest {

    private val w = DOCX_W_NS

    private fun paragraphStyle(
        spacingXml: String,
        stylesXml: String? = null
    ): com.tosin.docprocessor.domain.document.model.style.ParagraphStyle {
        val xml = """
            <w:document $w>
              <w:body>
                <w:p><w:pPr>$spacingXml</w:pPr><w:r><w:t>x</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val entries = docxPackageEntries(xml, stylesXml = stylesXml)
        val result = DocxDocumentParser(entries).parseEntries(entries)
        return (result.document.blocks.single() as BlockNode.Paragraph).style
    }

    @Test
    fun `line without rule defaults to auto multiplier`() {
        val style = paragraphStyle("""<w:spacing w:line="240"/>""")
        assertEquals(1.0, style.lineSpacing!!, 0.001)
        assertEquals("auto", style.lineSpacingRule)
    }

    @Test
    fun `explicit auto rule keeps multiplier semantics`() {
        val style = paragraphStyle("""<w:spacing w:line="360" w:lineRule="auto"/>""")
        assertEquals(1.5, style.lineSpacing!!, 0.001)
        assertEquals("auto", style.lineSpacingRule)
    }

    @Test
    fun `exact rule converts line to points`() {
        val style = paragraphStyle("""<w:spacing w:line="240" w:lineRule="exact"/>""")
        assertEquals(12.0, style.lineSpacing!!, 0.001)
        assertEquals("exact", style.lineSpacingRule)
    }

    @Test
    fun `atLeast rule converts line to points`() {
        val style = paragraphStyle("""<w:spacing w:line="240" w:lineRule="atLeast"/>""")
        assertEquals(12.0, style.lineSpacing!!, 0.001)
        assertEquals("atLeast", style.lineSpacingRule)
    }

    @Test
    fun `child auto value does not inherit base exact rule`() {
        val styles = """
            <w:styles $w>
              <w:style w:type="paragraph" w:styleId="Base">
                <w:pPr><w:spacing w:line="240" w:lineRule="exact"/></w:pPr>
              </w:style>
            </w:styles>
        """.trimIndent()
        // Child supplies w:line with no w:lineRule → auto value must pair with
        // auto rule, not the base style's exact rule.
        val style = paragraphStyle(
            """<w:pStyle w:val="Base"/><w:spacing w:line="240"/>""",
            stylesXml = styles
        )
        assertEquals(1.0, style.lineSpacing!!, 0.001)
        assertEquals("auto", style.lineSpacingRule)
    }

    @Test
    fun `child without line spacing inherits base line and rule`() {
        val styles = """
            <w:styles $w>
              <w:style w:type="paragraph" w:styleId="Base">
                <w:pPr><w:spacing w:line="360" w:lineRule="auto"/></w:pPr>
              </w:style>
            </w:styles>
        """.trimIndent()
        val style = paragraphStyle("""<w:pStyle w:val="Base"/>""", stylesXml = styles)
        assertEquals(1.5, style.lineSpacing!!, 0.001)
        assertEquals("auto", style.lineSpacingRule)
    }
}
