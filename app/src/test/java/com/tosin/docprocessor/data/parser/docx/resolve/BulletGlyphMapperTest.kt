package com.tosin.docprocessor.data.parser.docx.resolve

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BulletGlyphMapperTest {

    @Test
    fun `maps Symbol PUA bullet codepoints to standard Unicode`() {
        assertEquals("•", BulletGlyphMapper.normalize("\uF0B7", "Symbol"))
        assertEquals("▪", BulletGlyphMapper.normalize("\uF0A7", "Symbol"))
        assertEquals("❖", BulletGlyphMapper.normalize("\uF076", "Symbol"))
        assertEquals("✓", BulletGlyphMapper.normalize("\uF0FC", "Symbol"))
    }

    @Test
    fun `maps Wingdings checkboxes and arrows`() {
        assertEquals("☑", BulletGlyphMapper.normalize("§", "Wingdings"))
        assertEquals("☐", BulletGlyphMapper.normalize("¨", "Wingdings"))
        assertEquals("➢", BulletGlyphMapper.normalize("\uF0D8", "Wingdings"))
    }

    @Test
    fun `falls back to bullet for unmapped PUA codepoints`() {
        assertEquals("•", BulletGlyphMapper.normalize("\uF099", "Symbol"))
    }

    @Test
    fun `preserves normal text and null`() {
        assertNull(BulletGlyphMapper.normalize(null, "Symbol"))
        assertEquals("-", BulletGlyphMapper.normalize("-", "Calibri"))
        assertEquals("◦", BulletGlyphMapper.normalize("o", "Courier New"))
    }
}
