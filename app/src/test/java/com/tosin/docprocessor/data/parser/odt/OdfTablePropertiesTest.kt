package com.tosin.docprocessor.data.parser.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Table-cell property coverage: padding, borders, spans and continuation. */
class OdfTablePropertiesTest {

    private val ns = OdfTestNamespaces

    @Test
    fun `cell padding width and row-span continuation are parsed`() {
        val content = """
            <office:document-content $ns>
              <office:automatic-styles>
                <style:style style:name="ce1" style:family="table-cell">
                  <style:table-cell-properties fo:border="0.5pt solid #000000" fo:padding="0.2in" style:width="2in" fo:text-direction="rl"/>
                </style:style>
              </office:automatic-styles>
              <office:body>
                <office:text>
                  <table:table table:name="Span">
                    <table:table-column/>
                    <table:table-column/>
                    <table:table-row>
                      <table:table-cell><text:p>top left</text:p></table:table-cell>
                      <table:table-cell table:style-name="ce1" table:number-rows-spanned="2">
                        <text:p>tall</text:p>
                      </table:table-cell>
                    </table:table-row>
                    <table:table-row>
                      <table:table-cell><text:p>bottom left</text:p></table:table-cell>
                    </table:table-row>
                  </table:table>
                </office:text>
              </office:body>
            </office:document-content>
        """.trimIndent()

        val result = parseOdtContent(content)

        val table = result.document.blocks.single() as BlockNode.Table
        val cell = table.rows[0].cells[1]
        assertEquals(14.4, cell.style.margins?.top?.widthPoints!!, 0.01) // padding, not border
        assertEquals(0.5, cell.style.borders.top?.widthPoints!!, 0.01)
        assertEquals(144.0, cell.style.widthPoints!!, 0.01)
        assertEquals("rl", cell.style.textDirection)
        assertEquals(VerticalMerge.RESTART, cell.style.verticalMerge)
        // Producer omitted the covered cell; propagation appends a CONTINUE cell.
        assertEquals(VerticalMerge.CONTINUE, table.rows[1].cells[1].style.verticalMerge)
        // The content cell stays untouched.
        assertTrue(table.rows[1].cells[0].blocks.isNotEmpty())
        assertEquals("Span", table.style.caption)
    }
}
