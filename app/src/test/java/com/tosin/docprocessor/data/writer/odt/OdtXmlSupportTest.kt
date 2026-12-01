package com.tosin.docprocessor.data.writer.odt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure XML string helpers used by every ODT serializer. */
class OdtXmlSupportTest {

    private val support = OdtXmlSupport

    @Test
    fun `text escapes markup characters`() {
        assertEquals("a&amp;b&lt;c&gt;d", support.text("a&b<c>d"))
    }

    @Test
    fun `attr escapes quotes as well as markup characters`() {
        assertEquals("a&amp;b&quot;c", support.attr("a&b\"c"))
    }

    @Test
    fun `decimal drops only a trailing dot-zero`() {
        assertEquals("12", support.decimal(12.0))
        assertEquals("12.5", support.decimal(12.5))
        assertEquals("0.25", support.decimal(0.25))
    }

    @Test
    fun `odfColor uppercases plain hex and leaves other values intact`() {
        assertEquals("#00FF00", support.odfColor("#00ff00"))
        assertEquals("currentColor", support.odfColor(" currentColor "))
        assertNull(support.odfColor(null))
    }

    @Test
    fun `shadingColor ignores auto`() {
        assertNull(support.shadingColor("auto"))
        assertNull(support.shadingColor("AUTO"))
        assertEquals("#123456", support.shadingColor("#123456"))
    }
}
