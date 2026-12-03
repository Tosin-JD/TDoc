package com.tosin.docprocessor.domain.pagination

import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.tosin.docprocessor.core.text.NativeTextMeasurer
import com.tosin.docprocessor.core.text.SpannableTextBuilder
import com.tosin.docprocessor.core.text.toTextPaintKey
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.formatting.HiddenTextPolicy
import com.tosin.docprocessor.domain.model.layout.ElementIndentation
import com.tosin.docprocessor.domain.typography.FontFamilyResolver
import com.tosin.docprocessor.domain.typography.FontSizePolicy
import com.tosin.docprocessor.domain.typography.TextFlowResolver

/**
 * Builds the native layouts consumed by pagination and measurement.
 *
 * All requests are funnelled through [NativeTextMeasurer.buildStaticLayout],
 * which uses the stable `StaticLayout.Builder` path and its bounded layout
 * cache. This class only assembles the styled text and layout parameters.
 */
internal class TextLayoutBuilder(
    private val unitConverter: UnitConverter,
    private val fontResolver: FontFamilyResolver,
    private val flowResolver: TextFlowResolver,
    private val paintSupport: TextPaintSupport,
    private val nativeTextMeasurer: NativeTextMeasurer
) {
    /** Builds a layout for a styled paragraph, or null when nothing is visible. */
    fun buildParagraphLayout(
        spans: List<TextSpan>,
        style: ParagraphStyle,
        widthPt: Float,
        indentation: ElementIndentation = ElementIndentation(),
        isDarkMode: Boolean = false,
        backgroundArgb: Int? = null,
        showHiddenText: Boolean = false,
        letterSpacingPt: Float = 0f
    ): StaticLayout? {
        if (spans.isEmpty()) return null

        val effectiveWidth = widthPt.coerceAtLeast(1f)
        val baseSizePt = DEFAULT_FONT_SIZE_PT
        val visibleSpans = spans.filter {
            HiddenTextPolicy.occupiesLayout(it.isHidden, showHiddenText)
        }
        val paint = paintSupport.createBasePaint(baseSizePt, isDarkMode)
        paintSupport.applyLetterSpacing(paint, letterSpacingPt)
        val maxFontSizePt = visibleSpans
            .mapNotNull { it.fontSize?.toFloat()?.let(FontSizePolicy::sanitizePoints) }
            .maxOrNull()
            ?.coerceAtLeast(baseSizePt)
            ?: baseSizePt
        val lineHeightPt = flowResolver.effectiveLineHeightPt(
            spacing = style.spacing,
            baseFontSizePt = baseSizePt,
            maxFontSizePt = maxFontSizePt
        )
        // Print drop cap: pull the first grapheme cluster out of the flow and
        // lay the first N lines at the reduced width beside the cap.
        val dropCap = style.dropCap?.takeIf { it.lines > 0 }?.let { spec ->
            DropCapTextPolicy.extract(visibleSpans)?.let { extracted -> spec to extracted }
        }
        val contentSpans = dropCap?.second?.spans ?: visibleSpans
        val text = SpannableTextBuilder.build(
            spans = contentSpans,
            baseSizePt = baseSizePt,
            fontResolver = fontResolver,
            tokens = paintSupport.tokens(isDarkMode),
            isDarkMode = isDarkMode,
            sizeToPx = { pt -> unitConverter.ptToPx(pt).toInt().coerceAtLeast(1) },
            backgroundArgb = backgroundArgb
        )
        if (text.isEmpty()) return null

        // P-03: authored `w:tabs` become Android tab stops (positions are
        // twips from the paragraph start edge). Leaders are not expressible
        // in StaticLayout and fall back to the default tab increment.
        if (style.tabs.isNotEmpty()) {
            (text as? android.text.Spannable)?.let { spannable ->
                style.tabs.sortedBy { it.position }.forEach { stop ->
                    val px = unitConverter.ptToPx((stop.position / 20.0).toFloat()).toInt()
                    spannable.setSpan(
                        android.text.style.TabStopSpan.Standard(px),
                        0,
                        spannable.length,
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
        }

        dropCap?.let { (spec, extracted) ->
            (text as? android.text.Spannable)?.let { spannable ->
                val source = extracted.source
                val capFontPt = (lineHeightPt * spec.lines / CAP_HEIGHT_RATIO)
                    .coerceIn(baseSizePt, MAX_DROP_CAP_FONT_SIZE_PT)
                val capPaint = paintSupport.createPlainTextPaint(
                    fontSize = capFontPt,
                    isBold = source.isBold,
                    isItalic = source.isItalic,
                    fontFamily = source.fontFamily ?: source.fontHAnsi,
                    isDarkMode = isDarkMode
                )
                val distancePx = unitConverter.ptToPx((spec.distancePoints ?: 0.0).toFloat())
                val authoredWidthPx = spec.lengthPoints
                    ?.let { unitConverter.ptToPx(it.toFloat()) }
                    ?: 0f
                val glyphWidthPx = capPaint.measureText(extracted.glyph)
                val marginPx = (maxOf(glyphWidthPx, authoredWidthPx) + distancePx)
                    .toInt().coerceAtLeast(1)
                spannable.setSpan(
                    DropCapLayoutSpan(
                        glyph = extracted.glyph,
                        paint = capPaint,
                        marginPx = marginPx,
                        lineCount = spec.lines,
                        rtl = style.direction == com.tosin.docprocessor.domain.formatting.BidiPolicy.TextDirection.RTL
                    ),
                    0,
                    spannable.length,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }

        val lineSpacing = paintSupport.lineSpacingFor(lineHeightPt, maxFontSizePt)

        // P-06: paragraph direction (`w:bidi`/ODF/HTML dir) mirrors START/END
        // alignment in RTL paragraphs; run-level `w:rtl` stays on the spans.
        val direction = com.tosin.docprocessor.domain.formatting.BidiPolicy.resolve(
            style.direction,
            visibleSpans.joinToString("") { it.text }
        )
        val visualAlignment = com.tosin.docprocessor.domain.formatting.BidiPolicy
            .visualAlignment(style.alignment, direction)

        // A drop cap starts at the paragraph's left edge; the cap column owns
        // the first-line indent region (Word behaves the same way).
        val firstLineIndentPx = if (dropCap != null) 0 else
            unitConverter.ptToPx(indentation.firstLinePt - indentation.hangingPt).toInt()
        val restLineIndentPx = unitConverter.ptToPx(indentation.hangingPt).toInt()

        return buildLayout(
            text = text,
            paint = paint,
            widthPt = effectiveWidth,
            alignment = alignmentToLayout(visualAlignment),
            lineSpacingPx = lineSpacing.first,
            lineSpacingMultiplier = lineSpacing.second,
            justificationMode = justificationModeFor(style.alignment),
            firstLineIndentPx = firstLineIndentPx,
            restLineIndentPx = restLineIndentPx
        )
    }

    /** Builds a layout for plain text, or null for an empty string. */
    fun buildPlainTextLayout(
        text: String,
        fontSize: Float = 12f,
        isBold: Boolean = false,
        isItalic: Boolean = false,
        fontFamily: String? = null,
        widthPt: Float,
        isDarkMode: Boolean = false,
        letterSpacingPt: Float = 0f
    ): StaticLayout? {
        if (text.isEmpty()) return null

        val paint = paintSupport.createPlainTextPaint(
            fontSize = fontSize,
            isBold = isBold,
            isItalic = isItalic,
            fontFamily = fontFamily,
            isDarkMode = isDarkMode
        )
        paintSupport.applyLetterSpacing(paint, letterSpacingPt)

        return buildLayout(
            text = text,
            paint = paint,
            widthPt = widthPt,
            alignment = Layout.Alignment.ALIGN_NORMAL,
            typefaceName = fontFamily
        )
    }

    private fun buildLayout(
        text: CharSequence,
        paint: TextPaint,
        widthPt: Float,
        alignment: Layout.Alignment,
        lineSpacingPx: Float = 0f,
        lineSpacingMultiplier: Float = 1f,
        justificationMode: Int = Layout.JUSTIFICATION_MODE_NONE,
        firstLineIndentPx: Int = 0,
        restLineIndentPx: Int = 0,
        typefaceName: String? = null
    ): StaticLayout = nativeTextMeasurer.buildStaticLayout(
        text = text,
        paintKey = paint.toTextPaintKey(typefaceName = typefaceName),
        widthPt = widthPt,
        alignment = alignment,
        lineSpacingPx = lineSpacingPx,
        lineSpacingMultiplier = lineSpacingMultiplier,
        justificationMode = justificationMode,
        firstLineIndentPx = firstLineIndentPx,
        restLineIndentPx = restLineIndentPx
    )

    private fun alignmentToLayout(alignment: ParagraphAlignment): Layout.Alignment =
        when (alignment) {
            ParagraphAlignment.START -> Layout.Alignment.ALIGN_NORMAL
            ParagraphAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE
            ParagraphAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            ParagraphAlignment.JUSTIFIED, ParagraphAlignment.DISTRIBUTED ->
                Layout.Alignment.ALIGN_NORMAL
        }

    companion object {
        const val DEFAULT_FONT_SIZE_PT = 11f

        /** Typical cap height as a fraction of the em size (sans/serif average). */
        private const val CAP_HEIGHT_RATIO = 0.70f
        private const val MAX_DROP_CAP_FONT_SIZE_PT = 240f
    }
}

/**
 * Maps a paragraph alignment to a `StaticLayout` justification mode. Kept as a
 * pure function so the mapping can be unit-tested without an Android device.
 *
 * The inter-word mode is the stable Builder-level justification path; no
 * deprecated constructor or character-justification mode is involved.
 */
internal fun justificationModeFor(alignment: ParagraphAlignment): Int = when (alignment) {
    ParagraphAlignment.JUSTIFIED, ParagraphAlignment.DISTRIBUTED ->
        Layout.JUSTIFICATION_MODE_INTER_WORD

    else -> Layout.JUSTIFICATION_MODE_NONE
}
