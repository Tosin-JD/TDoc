package com.tosin.docprocessor.domain.pagination

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import java.text.BreakIterator

/**
 * Print-only drop cap: indents the first [lineCount] lines by [marginPx] and
 * paints the enlarged cap glyph in the freed left column.
 *
 * `StaticLayout` honours [LeadingMarginSpan2] by laying out the first N lines
 * of the paragraph at the reduced width, so the body text wraps beside the cap
 * without a second layout pass. The cap itself is removed from the paragraph
 * text before layout; this span is the only thing that draws it.
 */
internal class DropCapLayoutSpan(
    private val glyph: String,
    private val paint: TextPaint,
    private val marginPx: Int,
    private val lineCount: Int,
    private val rtl: Boolean
) : LeadingMarginSpan.LeadingMarginSpan2 {

    /** The indentation only applies to the lines the cap spans. */
    override fun getLeadingMargin(first: Boolean): Int = if (first) marginPx else 0

    override fun getLeadingMarginLineCount(): Int = lineCount

    override fun drawLeadingMargin(
        c: Canvas,
        p: Paint,
        x: Int,
        dir: Int,
        top: Int,
        baseline: Int,
        bottom: Int,
        text: CharSequence,
        start: Int,
        end: Int,
        first: Boolean,
        layout: Layout
    ) {
        if (!first) return
        val metrics = paint.fontMetrics
        // Top-align the enlarged glyph with the first line box; the font size
        // is chosen so its cap height fills the spanned lines.
        val glyphBaseline = top - metrics.ascent
        val drawX = if (rtl || dir < 0) x - paint.measureText(glyph) else x.toFloat()
        c.drawText(glyph, drawX, glyphBaseline, paint)
    }
}

/** Splits a paragraph's first grapheme cluster off as a drop-cap glyph. */
internal object DropCapTextPolicy {

    data class Extracted(
        /** Paragraph spans with the leading whitespace + cap glyph removed. */
        val spans: List<TextSpan>,
        val glyph: String,
        /** The run the glyph came from, for font/weight/slant inheritance. */
        val source: TextSpan
    )

    /**
     * Removes leading whitespace and the first grapheme cluster from the first
     * non-blank run. Returns null when the paragraph has no visible text.
     */
    fun extract(spans: List<TextSpan>): Extracted? {
        spans.forEachIndexed { index, span ->
            val text = span.text
            if (text.isEmpty()) return@forEachIndexed
            var start = 0
            while (start < text.length && text[start].isWhitespace()) start++
            if (start >= text.length) return@forEachIndexed

            val end = graphemeEnd(text, start)
            val glyph = text.substring(start, end)
            val remaining = text.substring(end)
            val next = spans.toMutableList()
            if (remaining.isEmpty()) {
                next.removeAt(index)
            } else {
                next[index] = span.copy(text = remaining)
            }
            return Extracted(spans = next, glyph = glyph, source = span)
        }
        return null
    }

    private fun graphemeEnd(text: String, start: Int): Int {
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(text)
        val next = iterator.following(start)
        return if (next == BreakIterator.DONE) text.length else next.coerceIn(start + 1, text.length)
    }
}
