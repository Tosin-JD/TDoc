package com.tosin.docprocessor.core.rendering.print

import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the pure DocumentTextColorResolver seam used for border colours. */
class PrintPaintSupportTest {

    private val tokens = DocumentColorTokens.Light

    @Test
    fun `parseColorString understands hex rgb and named colours`() {
        assertEquals(0xFF2E7D32.toInt(), DocumentTextColorResolver.parseColorString("#2E7D32"))
        assertEquals(0xFF0000FF.toInt(), DocumentTextColorResolver.parseColorString("rgb(0,0,255)"))
        assertEquals(0xFFFFFF00.toInt(), DocumentTextColorResolver.parseColorString("yellow"))
        assertNull(DocumentTextColorResolver.parseColorString("auto"))
        assertNull(DocumentTextColorResolver.parseColorString("transparent"))
    }

    @Test
    fun `unset and transparent borders fall back to the themed border colour`() {
        assertEquals(
            tokens.tableBorder,
            PrintPaintSupport.resolveBorderArgb(null, tokens, false, tokens.pageBackground)
        )
        assertEquals(
            tokens.tableBorder,
            PrintPaintSupport.resolveBorderArgb("transparent", tokens, false, tokens.pageBackground)
        )
    }

    @Test
    fun `readable authored border colour is returned untouched`() {
        assertEquals(
            0xFF000000.toInt(),
            PrintPaintSupport.resolveBorderArgb("#000000", tokens, false, tokens.pageBackground)
        )
    }

    @Test
    fun `low contrast authored border colour is nudged into readable range`() {
        val resolved = PrintPaintSupport.resolveBorderArgb("#FFFFFF", tokens, false, tokens.pageBackground)
        assertNotEquals(0xFFFFFFFF.toInt(), resolved)
        assertTrue(
            DocumentTextColorResolver.contrastRatio(resolved, tokens.pageBackground) >=
                    DocumentTextColorResolver.BORDER_MIN_CONTRAST
        )
    }

    @Test
    fun `functional rgb border colour is parsed through the pure seam`() {
        assertEquals(
            0xFF0000FF.toInt(),
            PrintPaintSupport.resolveBorderArgb("rgb(0,0,255)", tokens, false, tokens.pageBackground)
        )
    }
}
