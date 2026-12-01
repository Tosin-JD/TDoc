package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.data.parser.internal.models.LineSpacingRule
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.FontFamilyResolver
import com.tosin.docprocessor.domain.typography.FontSizePolicy
import com.tosin.docprocessor.domain.typography.MobileIndentationPolicy
import com.tosin.docprocessor.domain.typography.MobileTypographyPolicy
import com.tosin.docprocessor.domain.typography.TextFlowResolver
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.editor.renderer.model.ParagraphTextModel
import com.tosin.docprocessor.ui.theme.toComposeFontFamily

/**
 * Maps a `DocumentElement.Paragraph` plus a base [TextStyle] into an immutable
 * [ParagraphTextModel].
 *
 * Owns three concerns that were previously inline and duplicated:
 * - mobile/print metric selection via [TypographyMode];
 * - anti-clipping line height derived from the tallest run ([TextFlowResolver]);
 * - font fallback mapping per run ([FontFamilyResolver]);
 * - per-run styling (weight, style, colour, size, baseline shift, spacing).
 *
 * It is pure presentation logic: no composable state, no I/O.
 */
class DocumentTextStyleMapper(
    private val flowResolver: TextFlowResolver = TextFlowResolver(),
    private val fontResolver: FontFamilyResolver = FontFamilyResolver()
) {

    fun map(
        paragraph: DocumentElement.Paragraph,
        baseStyle: TextStyle,
        isDarkMode: Boolean,
        scale: Float = 1f,
        includeListLabel: Boolean = true,
        showHiddenText: Boolean = false,
        catalogue: com.tosin.docprocessor.domain.document.model.StyleCatalogue? = null,
        mode: TypographyMode = TypographyMode.PRINT
    ): ParagraphTextModel {
        val effectivePara = if (catalogue != null) {
            com.tosin.docprocessor.domain.formatting.StyleCascadeResolver.resolveEffectiveParagraphStyle(
                paragraph.style,
                catalogue
            )
        } else null

        val activeSpans = if (catalogue != null && effectivePara != null) {
            paragraph.spans.map {
                com.tosin.docprocessor.domain.formatting.StyleCascadeResolver.applyCascadeToSpan(
                    it,
                    effectivePara,
                    catalogue
                )
            }
        } else {
            paragraph.spans
        }

        val tokens = if (isDarkMode) DocumentColorTokens.Dark else DocumentColorTokens.Light
        val isMobileReflow = mode == TypographyMode.MOBILE_REFLOW
        // Document metrics (line height, indents, spacing) are points; the
        // Compose base font size is sp. Convert once here so every downstream
        // calculation works in points and is converted back at the boundary.
        val baseFontSizeSp = baseStyle.fontSize.value
            .let { if (it.isFinite()) it else DEFAULT_FONT_SIZE_SP }
        val baseSizeSp = baseFontSizeSp * scale
        val baseFontSizePt = if (isMobileReflow) {
            MobileTypographyPolicy.toPoints(baseSizeSp, scale) ?: MobileTypographyPolicy.DEFAULT_POINTS
        } else {
            FontSizePolicy.toPoints(baseFontSizeSp) ?: FontSizePolicy.DEFAULT_POINTS
        }
        val maxFontSizePt = activeSpans
            .mapNotNull { it.fontSize?.toFloat()?.let(FontSizePolicy::sanitizePoints) }
            .maxOrNull()
            ?.coerceAtLeast(baseFontSizePt)
            ?: baseFontSizePt

        // Line spacing cascades as a unit: the domain style stores the value
        // (240ths-of-line for auto, points for exact/atLeast) and the rule
        // token separately, so convert back to the internal twips/enum pair
        // only when the direct paragraph does not already author it.
        val inheritedLine = effectivePara?.lineSpacing?.let { value ->
            when (effectivePara.lineSpacingRule?.lowercase()) {
                null, "auto" -> Math.round(value * 240.0).toInt()
                else -> Math.round(value * 20.0).toInt()
            }
        }
        val inheritedRule = effectivePara?.lineSpacingRule?.lowercase()?.let { rule ->
            when (rule) {
                "auto" -> LineSpacingRule.AUTO
                "atleast" -> LineSpacingRule.AT_LEAST
                else -> LineSpacingRule.EXACT
            }
        }
        val effectiveSpacing = if (effectivePara != null) {
            paragraph.style.spacing.copy(
                before = paragraph.style.spacing.before ?: effectivePara.spaceBeforePoints?.times(20)?.toInt(),
                after = paragraph.style.spacing.after ?: effectivePara.spaceAfterPoints?.times(20)?.toInt(),
                line = paragraph.style.spacing.line ?: inheritedLine,
                lineRule = paragraph.style.spacing.lineRule ?: inheritedRule
            )
        } else paragraph.style.spacing

        val effectiveIndentation = if (effectivePara != null) {
            paragraph.style.indentation.copy(
                left = paragraph.style.indentation.left ?: effectivePara.indentationStartPoints?.times(20)?.toInt(),
                right = paragraph.style.indentation.right ?: effectivePara.indentationEndPoints?.times(20)?.toInt(),
                firstLine = paragraph.style.indentation.firstLine ?: effectivePara.firstLineIndentPoints?.times(20)
                    ?.toInt(),
                hanging = paragraph.style.indentation.hanging ?: effectivePara.hangingIndentPoints?.times(20)?.toInt()
            )
        } else paragraph.style.indentation

        val rawLineHeight = flowResolver.effectiveLineHeightPt(
            spacing = effectiveSpacing,
            baseFontSizePt = baseFontSizePt,
            maxFontSizePt = maxFontSizePt
        )
        val lineHeightPt = if (isMobileReflow) {
            MobileTypographyPolicy.clampLineHeightPt(
                rawPoints = rawLineHeight,
                referenceFontSizePt = maxOf(baseFontSizePt, maxFontSizePt)
            )
        } else rawLineHeight
        val lineHeightSp = if (isMobileReflow) {
            MobileTypographyPolicy.toComposeSpValue(lineHeightPt, scale)
        } else {
            lineHeightPt * FontSizePolicy.POINTS_TO_SP * scale
        }

        val mobileIndent = if (isMobileReflow) {
            MobileIndentationPolicy.resolve(
                leftTwips = effectiveIndentation.left,
                firstLineTwips = effectiveIndentation.firstLine,
                hangingTwips = effectiveIndentation.hanging,
                rightTwips = effectiveIndentation.right,
                scale = scale
            )
        } else null
        val rawIndentFirst = (effectiveIndentation.firstLine
            ?: effectiveIndentation.hanging?.let { -it })?.twipsToSp() ?: 0.sp
        val textStyle = baseStyle.copy(
            fontSize = baseSizeSp.sp,
            lineHeight = lineHeightSp.sp,
            textIndent = if (mobileIndent != null) {
                TextIndent(
                    firstLine = mobileIndent.firstLineSp.sp,
                    restLine = mobileIndent.restLineSp.sp
                )
            } else {
                TextIndent(
                    firstLine = rawIndentFirst * scale,
                    restLine = 0.sp
                )
            },
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Proportional,
                trim = LineHeightStyle.Trim.None
            )
        )

        val annotated = buildAnnotatedString {
            if (includeListLabel) {
                paragraph.listLabel?.let { label ->
                    val listInfo = paragraph.listInfo
                    val markerSize = listInfo?.bulletSizePoints
                        ?.takeIf { it.isFinite() && it > 0f }
                        ?.let { points ->
                            if (isMobileReflow) {
                                MobileTypographyPolicy.toComposeSpValue(points, scale).sp
                            } else {
                                FontSizePolicy.toComposeSpValue(points, scale).sp
                            }
                        }
                        ?: baseSizeSp.sp
                    val markerFont = listInfo?.bulletFont
                        ?.let { fontResolver.resolve(it).toComposeFontFamily() }
                    withStyle(
                        SpanStyle(
                            color = Color(tokens.contentText),
                            fontSize = markerSize,
                            fontFamily = markerFont
                        )
                    ) {
                        append(label)
                        append(" ")
                    }
                }
            }
            val visibleSpans = activeSpans.filter {
                com.tosin.docprocessor.domain.formatting.HiddenTextPolicy
                    .occupiesLayout(it.isHidden, showHiddenText)
            }
            visibleSpans.forEach { span ->
                withStyle(span.toSpanStyle(tokens, isDarkMode, scale, mode)) { append(span.text) }
            }
        }

        val effectiveAlignment =
            if (effectivePara?.alignment != null && paragraph.style.alignment == ParagraphAlignment.START) {
                when (effectivePara.alignment) {
                    TextAlignment.CENTER -> ParagraphAlignment.CENTER
                    TextAlignment.END -> ParagraphAlignment.END
                    TextAlignment.JUSTIFIED -> ParagraphAlignment.JUSTIFIED
                    TextAlignment.DISTRIBUTED -> ParagraphAlignment.DISTRIBUTED
                    else -> ParagraphAlignment.START
                }
            } else paragraph.style.alignment

        val direction = com.tosin.docprocessor.domain.formatting.BidiPolicy.resolve(
            paragraph.style.direction,
            com.tosin.docprocessor.domain.editor.TextSpanPolicy.text(activeSpans)
        )
        val visualAlign = com.tosin.docprocessor.domain.formatting.BidiPolicy.visualAlignment(
            effectiveAlignment, direction
        )
        val spacingToDp: (Int?) -> androidx.compose.ui.unit.Dp = { twips ->
            if (isMobileReflow) {
                MobileTypographyPolicy.pointsToDpValue(twips.twipsToPoints(), scale)
                    .coerceAtMost(MobileIndentationPolicy.MAX_INDENT_DP).dp
            } else {
                twips.twipsToDp() * scale
            }
        }
        return ParagraphTextModel(
            text = annotated,
            textStyle = textStyle,
            textAlign = visualAlign.toTextAlign(),
            indentStart = mobileIndent?.startDp?.dp
                ?: effectiveIndentation.left.twipsToDp() * scale,
            indentEnd = mobileIndent?.endDp?.dp
                ?: effectiveIndentation.right.twipsToDp() * scale,
            spaceBefore = spacingToDp(effectiveSpacing.before),
            spaceAfter = spacingToDp(effectiveSpacing.after)
        )
    }

    private fun TextSpan.toSpanStyle(
        tokens: DocumentColorTokens,
        isDarkMode: Boolean,
        scale: Float,
        mode: TypographyMode
    ): SpanStyle {
        // Effective background behind this run: own highlight wins, then the
        // run's shading, then the page. Text colour is contrast-checked
        // against it so authored colours stay readable on both themes.
        val highlightArgb = highlightColor
            ?.let { DocumentTextColorResolver.resolveHighlightColor(it, tokens, isDarkMode, tokens.pageBackground) }
        val shadingArgb = shading?.fill
            ?.let { DocumentTextColorResolver.resolveBackgroundColor(it, tokens, isDarkMode, tokens.pageBackground) }
        val backgroundArgb = highlightArgb ?: shadingArgb ?: tokens.pageBackground
        // Unstyled links take the themed link colour (same convention as the
        // print renderer); authored colours still win.
        val effectiveColor = if (hyperlink != null && color == null) null else color
        val resolvedColor = if (hyperlink != null && color == null) {
            Color(tokens.linkColor)
        } else {
            Color(
                DocumentTextColorResolver.resolveTextColor(effectiveColor, tokens, isDarkMode, backgroundArgb)
            )
        }
        val background = (highlightArgb ?: shadingArgb)?.let { Color(it) } ?: Color.Unspecified
        val hasUnderline = hasAuthoredUnderline() || hyperlink != null
        val decoration = when {
            hasUnderline && isStrikethrough -> TextDecoration.combine(
                listOf(TextDecoration.Underline, TextDecoration.LineThrough)
            )

            hasUnderline -> TextDecoration.Underline
            isStrikethrough -> TextDecoration.LineThrough
            else -> null
        }

        return SpanStyle(
            color = resolvedColor,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal,
            fontFamily = fontResolver.resolve(
                fontFamily ?: fontHAnsi ?: fontEastAsia ?: fontComplexScript
            ).toComposeFontFamily(),
            fontSize = fontSize?.let { points ->
                val sp = if (mode == TypographyMode.MOBILE_REFLOW) {
                    MobileTypographyPolicy.toComposeSpValue(points, scale)
                } else {
                    FontSizePolicy.toComposeSpValue(points, scale)
                }
                sp.sp
            } ?: androidx.compose.ui.unit.TextUnit.Unspecified,
            textDecoration = decoration,
            background = background,
            letterSpacing = com.tosin.docprocessor.domain.typography.LetterSpacingPolicy
                .emFromTwips(characterSpacing, fontSize ?: 0f)
                ?.let { it.em }
                ?: androidx.compose.ui.unit.TextUnit.Unspecified,
            baselineShift = when {
                isSuperscript -> BaselineShift.Superscript
                isSubscript -> BaselineShift.Subscript
                positionPoints != null -> BaselineShift(
                    -(positionPoints!! / (fontSize ?: FontSizePolicy.DEFAULT_POINTS)).toFloat()
                )

                else -> null
            }
        )
    }

    private fun ParagraphAlignment?.toTextAlign(): TextAlign = when (this) {
        ParagraphAlignment.END -> TextAlign.End
        ParagraphAlignment.CENTER -> TextAlign.Center
        ParagraphAlignment.JUSTIFIED, ParagraphAlignment.DISTRIBUTED -> TextAlign.Justify
        else -> TextAlign.Start
    }

    // twips → points → dp/sp: 1 pt = 160/72 dp (and the same numeric factor for
    // sp at fontScale = 1), matching FontSizePolicy.POINTS_TO_SP.
    private fun Int?.twipsToPoints(): Float = (this ?: 0) / TWIPS_PER_POINT
    private fun Int?.twipsToDp() = (twipsToPoints() * POINTS_TO_DP).dp
    private fun Int?.twipsToSp() = (twipsToPoints() * POINTS_TO_DP).sp

    private companion object {
        const val DEFAULT_FONT_SIZE_SP = 16f
        const val TWIPS_PER_POINT = 20f
        const val POINTS_TO_DP = 160f / 72f
    }
}
