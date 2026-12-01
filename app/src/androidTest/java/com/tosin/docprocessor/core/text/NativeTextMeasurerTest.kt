package com.tosin.docprocessor.core.text

import android.graphics.Paint
import android.text.Layout
import android.text.SpannableString
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.domain.pagination.UnitConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeTextMeasurerTest {

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun paintAndKey(): Pair<TextPaint, TextPaintKey> {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = 22f
            color = 0xFF000000.toInt()
        }
        return paint to paint.toTextPaintKey(typefaceName = null)
    }

    @Test
    fun cachedAndUncachedLayoutProduceIdenticalLineBreaks() {
        val unitConverter = UnitConverter(context)
        val measurer = NativeTextMeasurer(context, unitConverter)
        val (paint, key) = paintAndKey()
        val text = "Native measurement keeps every line break identical across cache paths."
        val widthPt = 120f

        val cached = measurer.buildStaticLayout(text, key, widthPt)
        val uncached = StaticLayout.Builder.obtain(text, 0, text.length, paint, unitConverter.ptToPx(widthPt).toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1f)
            .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NORMAL)
            .setIncludePad(false)
            .build()

        assertEquals(uncached.lineCount, cached.lineCount)
        repeat(cached.lineCount) { line ->
            assertEquals(uncached.getLineStart(line), cached.getLineStart(line))
            assertEquals(uncached.getLineEnd(line), cached.getLineEnd(line))
            assertEquals(uncached.getLineWidth(line), cached.getLineWidth(line), 1f)
        }
    }

    @Test
    fun measureWidthMatchesPaint() {
        val unitConverter = UnitConverter(context)
        val measurer = NativeTextMeasurer(context, unitConverter)
        val (paint, key) = paintAndKey()
        val text = "Measurement parity"

        assertEquals(paint.measureText(text), measurer.measureWidth(text, key), 0.5f)
    }

    @Test
    fun getTextBoundsMatchesPaint() {
        val unitConverter = UnitConverter(context)
        val measurer = NativeTextMeasurer(context, unitConverter)
        val (paint, key) = paintAndKey()
        val text = "Bounds"
        val expected = android.graphics.Rect()
        paint.getTextBounds(text, 0, text.length, expected)

        assertEquals(expected, measurer.getTextBounds(text, key))
    }

    @Test
    fun styledLayoutsBypassTheValueKeyCache() {
        val unitConverter = UnitConverter(context)
        val measurer = NativeTextMeasurer(context, unitConverter)
        val (_, key) = paintAndKey()
        val styled = SpannableString("Styled text").apply {
            setSpan(
                ForegroundColorSpan(0xFFFF0000.toInt()),
                0, length, SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        measurer.buildStaticLayout(styled, key, 100f)

        assertEquals(0, measurer.layoutCacheSize())
    }

    @Test
    fun cacheIsBoundedAndCanBeInvalidated() {
        val unitConverter = UnitConverter(context)
        val measurer = NativeTextMeasurer(context, unitConverter, maxLayoutEntries = 2)
        val (_, key) = paintAndKey()

        val first = measurer.buildStaticLayout("one", key, 100f)
        measurer.buildStaticLayout("two", key, 100f)
        measurer.buildStaticLayout("three", key, 100f)

        assertEquals(2, measurer.layoutCacheSize())
        measurer.clearCache()
        assertEquals(0, measurer.layoutCacheSize())
        assertNotSame(first, measurer.buildStaticLayout("one", key, 100f))
    }
}
