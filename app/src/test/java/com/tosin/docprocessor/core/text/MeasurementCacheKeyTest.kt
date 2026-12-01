package com.tosin.docprocessor.core.text

import com.tosin.docprocessor.core.text.BoundedLruCache
import com.tosin.docprocessor.core.text.NativeTextMeasurer
import com.tosin.docprocessor.core.text.TextPaintKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MeasurementCacheKeyTest {

    private val basePaintKey = TextPaintKey(
        typefaceName = "sans-serif",
        sizePx = 22f,
        style = 0,
        letterSpacing = 0f,
        skewX = 0f,
        flags = 1,
        colorArgb = 0xFF000000.toInt(),
        localeTag = "en-US"
    )

    private val baseLayoutKey = NativeTextMeasurer.LayoutKey(
        text = "The quick brown fox",
        paintKey = basePaintKey,
        widthPx = 320,
        alignment = NativeTextMeasurer.ALIGNMENT_NORMAL,
        lineSpacingPx = 0f,
        lineSpacingMultiplier = 1f,
        justificationMode = 0,
        firstLineIndentPx = 0,
        restLineIndentPx = 0
    )

    @Test
    fun `identical paint keys are equal`() {
        assertEquals(basePaintKey, basePaintKey.copy())
    }

    @Test
    fun `paint keys differ on every layout relevant field`() {
        assertNotEquals(basePaintKey, basePaintKey.copy(typefaceName = "serif"))
        assertNotEquals(basePaintKey, basePaintKey.copy(sizePx = 23f))
        assertNotEquals(basePaintKey, basePaintKey.copy(style = 1))
        assertNotEquals(basePaintKey, basePaintKey.copy(letterSpacing = 0.1f))
        assertNotEquals(basePaintKey, basePaintKey.copy(skewX = 0.1f))
        assertNotEquals(basePaintKey, basePaintKey.copy(flags = 2))
        assertNotEquals(basePaintKey, basePaintKey.copy(colorArgb = 0xFFFFFFFF.toInt()))
        assertNotEquals(basePaintKey, basePaintKey.copy(localeTag = "ja-JP"))
    }

    @Test
    fun `identical layout keys are equal`() {
        assertEquals(baseLayoutKey, baseLayoutKey.copy())
    }

    @Test
    fun `layout keys differ on text style width and layout options`() {
        assertNotEquals(baseLayoutKey, baseLayoutKey.copy(text = "different"))
        assertNotEquals(baseLayoutKey, baseLayoutKey.copy(paintKey = basePaintKey.copy(sizePx = 23f)))
        assertNotEquals(baseLayoutKey, baseLayoutKey.copy(widthPx = 321))
        assertNotEquals(baseLayoutKey, baseLayoutKey.copy(alignment = NativeTextMeasurer.ALIGNMENT_CENTER))
        assertNotEquals(baseLayoutKey, baseLayoutKey.copy(lineSpacingPx = 1f))
        assertNotEquals(baseLayoutKey, baseLayoutKey.copy(lineSpacingMultiplier = 1.2f))
        assertNotEquals(baseLayoutKey, baseLayoutKey.copy(justificationMode = 1))
        assertNotEquals(baseLayoutKey, baseLayoutKey.copy(firstLineIndentPx = 8))
        assertNotEquals(baseLayoutKey, baseLayoutKey.copy(restLineIndentPx = 8))
    }

    @Test
    fun `bounded cache evicts least recently used entry`() {
        val cache = BoundedLruCache<String, Int>(2)
        cache.put("a", 1)
        cache.put("b", 2)
        assertEquals(1, cache.get("a"))
        cache.put("c", 3)

        assertNull(cache.get("b"))
        assertEquals(1, cache.get("a"))
        assertEquals(3, cache.get("c"))
    }

    @Test
    fun `bounded cache getOrPut computes once and clear removes everything`() {
        val cache = BoundedLruCache<String, Int>(2)
        var creations = 0
        fun create() = ++creations

        assertEquals(1, cache.getOrPut("key", ::create))
        assertEquals(1, cache.getOrPut("key", ::create))
        assertEquals(1, creations)

        cache.clear()
        assertEquals(0, cache.size())
        assertEquals(2, cache.getOrPut("key", ::create))
        assertEquals(2, creations)
    }
}
