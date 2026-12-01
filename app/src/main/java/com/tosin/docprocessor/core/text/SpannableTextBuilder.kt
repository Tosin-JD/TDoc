package com.tosin.docprocessor.core.text

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import android.text.style.StrikethroughSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.UnderlineSpan
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.StrikeKind
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.typography.FontFamilyResolver
import com.tosin.docprocessor.domain.typography.FontSizePolicy

/**
 * Builds a styled [CharSequence] from a paragraph's [TextSpan] list so that
 * `StaticLayout` paints every run with its own weight, slant, colour, size,
 * spacing and baseline shift.
 *
 * This replaces the previous behaviour where the whole paragraph inherited the
 * first run's `TextPaint`, which silently dropped bold lead-ins and mixed-size
 * runs. All geometry that the layout consumes (typeface, size, letter spacing)
 * is applied through metric-affecting spans.
 */
object SpannableTextBuilder {

    private const val TWIPS_PER_POINT = 20f

    fun build(
        spans: List<TextSpan>,
        baseSizePt: Float,
        fontResolver: FontFamilyResolver,
        tokens: DocumentColorTokens,
        isDarkMode: Boolean,
        sizeToPx: (Float) -> Int,
        backgroundArgb: Int? = null
    ): CharSequence {
        val builder = SpannableStringBuilder()
        spans.forEach { span ->
            val start = builder.length
            // WF-D12/D13: caps are a display transform confined to this
            // print-only CharSequence — TextSpan.text stays authored case.
            val displayText = com.tosin.docprocessor.domain.formatting.CharacterCapsPolicy
                .displayText(span.text, span.isAllCaps, span.isSmallCaps)
            builder.append(displayText)
            val end = builder.length
            if (start == end) return@forEach

            val normalized = span.normalized()
            val fontPt = FontSizePolicy.sanitizePoints(normalized.fontSize) ?: baseSizePt
            val typeface = AndroidTypefaceMapper.map(
                fontResolver.resolve(
                    normalized.fontFamily ?: normalized.fontHAnsi ?: normalized.fontEastAsia
                    ?: normalized.fontComplexScript
                ),
                normalized.isBold,
                normalized.isItalic
            )
            // Text sits on its own highlight when present, then run shading,
            // then the effective local background (cell fill → table fill → page).
            val highlight = DocumentTextColorResolver.resolveHighlightColor(
                normalized.highlightColor, tokens, isDarkMode,
                backgroundArgb ?: tokens.pageBackground
            )
            val runShading = DocumentTextColorResolver.resolveBackgroundColor(
                normalized.shading?.fill, tokens, isDarkMode,
                backgroundArgb ?: tokens.pageBackground
            )
            val textBackground = highlight ?: runShading ?: (backgroundArgb ?: tokens.pageBackground)
            val color = when {
                // Links without an authored colour take the themed link colour.
                span.hyperlink != null && span.color == null -> tokens.linkColor
                else -> DocumentTextColorResolver.resolveTextColor(
                    span.color, tokens, isDarkMode, textBackground
                )
            }
            val flag = SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE

            builder.setSpan(TypefaceSpanCompat(typeface), start, end, flag)
            builder.setSpan(ForegroundColorSpan(color), start, end, flag)
            builder.setSpan(AbsoluteSizeSpan(sizeToPx(fontPt), false), start, end, flag)

            // OpenType features: smcp for small caps (WF-D12), kern when an
            // authored kerning threshold exists (WF-D15). API 26+ (minSdk).
            val features = buildList {
                com.tosin.docprocessor.domain.formatting.CharacterCapsPolicy
                    .fontFeatureSettings(normalized.isSmallCaps)?.let(::add)
                com.tosin.docprocessor.domain.formatting.KerningPolicy
                    .fontFeatureSettings(normalized.kerningPoints != null)?.let(::add)
            }.joinToString(",").takeIf { it.isNotEmpty() }
            features?.let { builder.setSpan(FontFeatureSpan(it), start, end, flag) }

            // WF-D17: run language tag → LocaleSpan for complex-script shaping.
            com.tosin.docprocessor.domain.formatting.LanguageTagPolicy
                .toLocale(normalized.language)?.let { locale ->
                    builder.setSpan(android.text.style.LocaleSpan(locale), start, end, flag)
                }

            span.characterSpacing
                ?.takeIf { it != 0 }
                ?.let { twips ->
                    val em = (twips / TWIPS_PER_POINT) / fontPt
                    builder.setSpan(LetterSpacingSpan(em), start, end, flag)
                }

            val underlineKind = normalized.effectiveUnderlineKind()
            if (normalized.hyperlink != null || underlineKind != UnderlineKind.NONE) {
                val underlineColor = DocumentTextColorResolver.parseColorString(normalized.underlineColor)
                    ?: color
                when {
                    normalized.hyperlink != null && underlineKind == UnderlineKind.NONE ->
                        builder.setSpan(UnderlineSpan(), start, end, flag)

                    underlineKind == UnderlineKind.SINGLE && underlineColor == color ->
                        builder.setSpan(UnderlineSpan(), start, end, flag)

                    else -> builder.setSpan(
                        StyledUnderlineSpan(underlineKind, underlineColor),
                        start, end, flag
                    )
                }
            }
            if (normalized.isStrikethrough) {
                val strikeColor = DocumentTextColorResolver.parseColorString(normalized.strikeColor)
                    ?: color
                val strikeKind = normalized.strikeKind ?: StrikeKind.SINGLE
                if (strikeKind == StrikeKind.SINGLE && strikeColor == color) {
                    builder.setSpan(StrikethroughSpan(), start, end, flag)
                } else {
                    builder.setSpan(StyledStrikeSpan(strikeKind, strikeColor), start, end, flag)
                }
            }
            if (normalized.isSuperscript) builder.setSpan(SuperscriptSpan(), start, end, flag)
            if (normalized.isSubscript) builder.setSpan(SubscriptSpan(), start, end, flag)

            // WF-D19: shadow is the only text effect Android draws natively.
            if (normalized.hasShadow) {
                builder.setSpan(ShadowSpan(), start, end, flag)
            }

            val runBackground = highlight ?: runShading
            runBackground?.let {
                builder.setSpan(BackgroundColorSpan(it), start, end, flag)
            }
        }
        return builder
    }
}

/** Applies a fully-resolved [Typeface] to a run (family + weight + slant). */
private class TypefaceSpanCompat(private val typeface: Typeface) : MetricAffectingSpan() {
    override fun updateDrawState(tp: TextPaint) {
        tp.typeface = typeface
    }

    override fun updateMeasureState(p: TextPaint) {
        p.typeface = typeface
    }
}

/** Applies OpenType feature settings (`smcp`, `kern`, …) to a run. */
private class FontFeatureSpan(private val settings: String) : MetricAffectingSpan() {
    override fun updateDrawState(tp: TextPaint) {
        runCatching { tp.setFontFeatureSettings(settings) }
    }

    override fun updateMeasureState(p: TextPaint) {
        runCatching { p.setFontFeatureSettings(settings) }
    }
}

/** Approximate text shadow via [android.graphics.Paint.setShadowLayer]. */
private class ShadowSpan : MetricAffectingSpan() {
    override fun updateDrawState(tp: TextPaint) {
        runCatching {
            tp.setShadowLayer(
                tp.textSize * 0.08f,
                tp.textSize * 0.03f,
                tp.textSize * 0.03f,
                0x66000000
            )
        }
    }

    override fun updateMeasureState(p: TextPaint) = Unit
}

/** Applies tracking in em units so it scales with the run's font size. */
private class LetterSpacingSpan(private val em: Float) : MetricAffectingSpan() {
    override fun updateDrawState(tp: TextPaint) {
        tp.letterSpacing = em
    }

    override fun updateMeasureState(p: TextPaint) {
        p.letterSpacing = em
    }
}
