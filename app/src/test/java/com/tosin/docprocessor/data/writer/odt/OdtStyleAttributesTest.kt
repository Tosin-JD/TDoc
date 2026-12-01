package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure border/padding/alignment attribute builders. */
class OdtStyleAttributesTest {

    private val support = OdtXmlSupport
    private val attributes = OdtStyleAttributes

    private fun border(width: Double = 1.0, color: String = "#000000", style: String = "solid") =
        Border(style = style, widthPoints = width, color = color)

    @Test
    fun `uniform borders collapse to fo border`() {
        val sides = border()
        val xml = attributes.borderAttributes(
            CellBorders(top = sides, right = sides, bottom = sides, left = sides),
            support
        )
        assertEquals(""" fo:border="1pt solid #000000"""", xml)
    }

    @Test
    fun `mixed borders emit per side attributes`() {
        val xml = attributes.borderAttributes(
            CellBorders(top = border(width = 2.0), bottom = border(width = 3.0)),
            support
        )
        assertEquals(
            """ fo:border-top="2pt solid #000000" fo:border-bottom="3pt solid #000000"""",
            xml
        )
    }

    @Test
    fun `none border is emitted without width or color`() {
        assertEquals("none", attributes.borderValue(border(style = "nil"), support))
    }

    @Test
    fun `uniform margins collapse to fo padding`() {
        val margin = border(width = 4.0)
        val xml = attributes.paddingAttributes(
            CellBorders(top = margin, right = margin, bottom = margin, left = margin),
            support
        )
        assertEquals(""" fo:padding="4pt"""", xml)
    }

    @Test
    fun `distributed alignment maps to justify`() {
        assertEquals("justify", attributes.textAlign(TextAlignment.DISTRIBUTED))
        assertEquals("end", attributes.textAlign(TextAlignment.END))
    }
}
