package com.tosin.docprocessor.domain.pagination

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.text.StaticLayout
import com.tosin.docprocessor.core.text.AndroidTypefaceMapper
import com.tosin.docprocessor.core.text.NativeTextMeasurer
import com.tosin.docprocessor.core.text.TextPaintCache
import com.tosin.docprocessor.core.text.TextPaintKey
import com.tosin.docprocessor.core.text.TypefaceResolver
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.DiagnosticCode
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.model.layout.ElementIndentation
import com.tosin.docprocessor.domain.typography.FontFamilyResolver
import com.tosin.docprocessor.domain.typography.TextFlowResolver

/**
 * Measures text dimensions using Android's low-level StaticLayout.
 * This is significantly faster and more accurate than using Views.
 * Now uses native Paint-based measurement with caching for better performance.
 */
class TextMeasurer(
    private val context: Context,
    private val unitConverter: UnitConverter,
    private val fontResolver: FontFamilyResolver = FontFamilyResolver(),
    private val flowResolver: TextFlowResolver = TextFlowResolver()
) {
    private val typefaceResolver = TypefaceResolver(context)
    private val paintCache = TextPaintCache(typefaceResolver)
    private val nativeTextMeasurer = NativeTextMeasurer(context, unitConverter, typefaceResolver)
    private val layoutBuilder = TextLayoutBuilder(
        unitConverter = unitConverter,
        fontResolver = fontResolver,
        flowResolver = flowResolver,
        paintSupport = TextPaintSupport(unitConverter, fontResolver),
        nativeTextMeasurer = nativeTextMeasurer
    )

    /** Measured height, in points, of a styled paragraph. */
    fun measureParagraph(
        spans: List<TextSpan>,
        style: ParagraphStyle,
        widthPt: Float,
        indentation: ElementIndentation = ElementIndentation(),
        isDarkMode: Boolean = false,
        backgroundArgb: Int? = null,
        letterSpacingPt: Float = 0f
    ): Float {
        val layout = layoutBuilder.buildParagraphLayout(
            spans, style, widthPt, indentation, isDarkMode, backgroundArgb,
            letterSpacingPt = letterSpacingPt
        ) ?: return 0f
        return unitConverter.pxToPt(layout.height.toFloat())
    }

    /** Measured height, in points, of plain text. */
    fun measurePlainText(
        text: String,
        fontSize: Float = 12f,
        isBold: Boolean = false,
        isItalic: Boolean = false,
        fontFamily: String? = null,
        widthPt: Float,
        isDarkMode: Boolean = false,
        letterSpacingPt: Float = 0f
    ): Float {
        val layout = layoutBuilder.buildPlainTextLayout(
            text = text,
            fontSize = fontSize,
            isBold = isBold,
            isItalic = isItalic,
            fontFamily = fontFamily,
            widthPt = widthPt,
            isDarkMode = isDarkMode,
            letterSpacingPt = letterSpacingPt
        ) ?: return 0f

        return unitConverter.pxToPt(layout.height.toFloat())
    }

    /** Last layout line index that fits within [maxHeightPt]. */
    fun getLastFittingLine(
        spans: List<TextSpan>,
        style: ParagraphStyle,
        widthPt: Float,
        maxHeightPt: Float,
        indentation: ElementIndentation = ElementIndentation(),
        isDarkMode: Boolean = false,
        backgroundArgb: Int? = null,
        letterSpacingPt: Float = 0f
    ): Int {
        val layout = layoutBuilder.buildParagraphLayout(
            spans, style, widthPt, indentation, isDarkMode, backgroundArgb,
            letterSpacingPt = letterSpacingPt
        ) ?: return -1
        val maxHeightPx = unitConverter.ptToPx(maxHeightPt).toInt().coerceAtLeast(0)
        var line = layout.getLineForVertical(maxHeightPx)

        while (line >= 0 && layout.getLineBottom(line) > maxHeightPx) {
            line--
        }

        return line
    }

    /** Builds the native layout for a styled paragraph. */
    fun buildParagraphLayout(
        spans: List<TextSpan>,
        style: ParagraphStyle,
        widthPt: Float,
        indentation: ElementIndentation = ElementIndentation(),
        isDarkMode: Boolean = false,
        backgroundArgb: Int? = null,
        showHiddenText: Boolean = false,
        letterSpacingPt: Float = 0f
    ): StaticLayout? = layoutBuilder.buildParagraphLayout(
        spans, style, widthPt, indentation, isDarkMode, backgroundArgb,
        showHiddenText, letterSpacingPt
    )

    /** Builds the native layout for plain text. */
    fun buildPlainTextLayout(
        text: String,
        fontSize: Float = 12f,
        isBold: Boolean = false,
        isItalic: Boolean = false,
        fontFamily: String? = null,
        widthPt: Float,
        isDarkMode: Boolean = false,
        letterSpacingPt: Float = 0f
    ): StaticLayout? = layoutBuilder.buildPlainTextLayout(
        text = text,
        fontSize = fontSize,
        isBold = isBold,
        isItalic = isItalic,
        fontFamily = fontFamily,
        widthPt = widthPt,
        isDarkMode = isDarkMode,
        letterSpacingPt = letterSpacingPt
    )

    /** Character offset where [lineNumber] starts, or the text length if out of range. */
    fun getLineStart(layout: StaticLayout, lineNumber: Int): Int {
        return if (lineNumber < layout.lineCount) layout.getLineStart(lineNumber) else layout.text.length
    }

    /** Character offset where [lineNumber] ends, or the text length if out of range. */
    fun getLineEnd(layout: StaticLayout, lineNumber: Int): Int {
        return if (lineNumber < layout.lineCount) layout.getLineEnd(lineNumber) else layout.text.length
    }

    /** Measure text width using native Paint (P0-1) */
    fun measureWidth(
        text: String,
        fontSizePt: Float = 12f,
        isBold: Boolean = false,
        isItalic: Boolean = false,
        fontFamily: String? = null
    ): Float {
        val sizePx = unitConverter.ptToPx(fontSizePt)
        val style = when {
            isBold && isItalic -> Typeface.BOLD_ITALIC
            isBold -> Typeface.BOLD
            isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val key = TextPaintKey(
            typefaceName = fontFamily,
            sizePx = sizePx,
            style = style,
            letterSpacing = 0f,
            skewX = 0f,
            flags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG
        )
        return nativeTextMeasurer.measureWidth(text, key)
    }

    /** Clears paint, typeface and native layout caches. */
    fun clearCache() {
        AndroidTypefaceMapper.clearCache()
        paintCache.clear()
        nativeTextMeasurer.clearCache()
    }

    /** Font substitutions observed by native measurement, as stable diagnostics. */
    fun fontFallbackDiagnostics(): List<ParseDiagnostic> =
        nativeTextMeasurer.fontFallbackEvents().map { (key, reason) ->
            ParseDiagnostic(
                severity = ParseDiagnostic.Severity.WARNING,
                message = "Font '${key.familyName ?: "default"}' was substituted (${reason.name}).",
                construct = "font",
                code = DiagnosticCode.FONT_SUBSTITUTED
            )
        }
}
