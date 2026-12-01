package com.tosin.docprocessor.domain.pagination

import android.text.TextPaint
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.core.text.AndroidTypefaceMapper
import com.tosin.docprocessor.domain.typography.FontFamilyResolver
import com.tosin.docprocessor.domain.typography.ResolvedLineHeight
import com.tosin.docprocessor.domain.typography.TextFlowResolver

/**
 * Creates and tunes the `TextPaint` instances used by native text layout.
 *
 * Paint construction is kept apart from [TextLayoutBuilder] so that colour,
 * typeface and spacing resolution can be inspected without following the
 * layout-building code path.
 */
internal class TextPaintSupport(
    private val unitConverter: UnitConverter,
    private val fontResolver: FontFamilyResolver,
    private val flowResolver: TextFlowResolver = TextFlowResolver()
) {
    /** Theme token set used for the current [isDarkMode] value. */
    fun tokens(isDarkMode: Boolean): DocumentColorTokens =
        if (isDarkMode) DocumentColorTokens.Dark else DocumentColorTokens.Light

    /** Paint for the default run of a paragraph. */
    fun createBasePaint(sizePt: Float, isDarkMode: Boolean): TextPaint = TextPaint().apply {
        textSize = unitConverter.ptToPx(sizePt)
        typeface = AndroidTypefaceMapper.map(fontResolver.resolve(null), false, false)
        color = DocumentTextColorResolver.resolvePlainTextColor(tokens(isDarkMode), isDarkMode)
        isAntiAlias = true
        isSubpixelText = true
    }

    /** Paint for plain text with an explicit font selection. */
    fun createPlainTextPaint(
        fontSize: Float,
        isBold: Boolean,
        isItalic: Boolean,
        fontFamily: String?,
        isDarkMode: Boolean
    ): TextPaint = TextPaint().apply {
        textSize = unitConverter.ptToPx(fontSize)
        typeface = AndroidTypefaceMapper.map(fontResolver.resolve(fontFamily), isBold, isItalic)
        color = DocumentTextColorResolver.resolvePlainTextColor(tokens(isDarkMode), isDarkMode)
        isAntiAlias = true
        isSubpixelText = true
    }

    /**
     * WF-J14: document-grid character spacing. [TextPaint.letterSpacing] is in
     * em units, so the point spacing is normalised by the paint's text size.
     */
    fun applyLetterSpacing(paint: TextPaint, spacingPt: Float) {
        if (spacingPt <= 0f || paint.textSize <= 0f) return
        paint.letterSpacing = unitConverter.ptToPx(spacingPt) / paint.textSize
    }

    /**
     * Translates an already-floored target line height (points, from
     * [com.tosin.docprocessor.domain.typography.TextFlowResolver.effectiveLineHeightPt])
     * into the additive-gap pair consumed by `StaticLayout.Builder.setLineSpacing`.
     * The gap is `target - natural` clamped at zero, so the real line box can
     * never render shorter than the safe floor.
     */
    fun lineSpacingFor(targetLineHeightPt: Float, maxFontSizePt: Float): Pair<Float, Float> {
        val metricsPaint = TextPaint().apply {
            textSize = unitConverter.ptToPx(maxFontSizePt.coerceAtLeast(1f))
        }
        val metrics = metricsPaint.fontMetrics
        val naturalPx = metrics.descent - metrics.ascent + metrics.leading
        val targetPx = unitConverter.ptToPx(targetLineHeightPt.coerceAtLeast(1f))
        return (targetPx - naturalPx).coerceAtLeast(0f) to 1f
    }

    /**
     * Legacy entry point for callers that hold a raw [ResolvedLineHeight].
     *
     * It now applies the same render-time floor as the spacing-based overload so
     * no paint path can draw a line shorter than the tallest run. Prefer passing
     * [com.tosin.docprocessor.domain.typography.TextFlowResolver.effectiveLineHeightPt]
     * directly to [lineSpacingFor] when paragraph spacing is available.
     */
    fun lineSpacingFor(resolved: ResolvedLineHeight, maxFontSizePt: Float): Pair<Float, Float> =
        lineSpacingFor(
            targetLineHeightPt = flowResolver.effectiveLineHeightPt(
                resolved = resolved,
                baseFontSizePt = maxFontSizePt,
                maxFontSizePt = maxFontSizePt
            ),
            maxFontSizePt = maxFontSizePt
        )
}
