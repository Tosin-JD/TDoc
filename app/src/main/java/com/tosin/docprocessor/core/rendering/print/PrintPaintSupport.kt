package com.tosin.docprocessor.core.rendering.print

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.BorderLineStyle
import com.tosin.docprocessor.domain.document.model.style.BorderStyle
import com.tosin.docprocessor.domain.document.model.style.Correction

/** Colour parsing, correction filters and picture borders. */
internal object PrintPaintSupport {

    /** Pure border-colour resolution pinned by PrintPaintSupportTest. */
    fun resolveBorderArgb(
        sourceColor: String?,
        tokens: DocumentColorTokens,
        isDarkMode: Boolean,
        backgroundArgb: Int
    ): Int {
        val parsed = DocumentTextColorResolver.parseColorString(sourceColor)
        return if (parsed == null || ((parsed ushr 24) and 0xFF) == 0) {
            DocumentTextColorResolver.resolveBorderColor(sourceColor, tokens, isDarkMode, backgroundArgb)
        } else {
            DocumentTextColorResolver.resolveBorderColorArgb(parsed, tokens, isDarkMode, backgroundArgb)
        }
    }

    /** Android-only colour parse used by image/object renderers and HR. */
    fun parseAndroidColor(value: String?): Int? {
        val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalized = if (raw.startsWith("#") || raw.startsWith("rgb", ignoreCase = true)) {
            raw
        } else {
            "#$raw"
        }
        return runCatching { android.graphics.Color.parseColor(normalized) }.getOrNull()
    }

    fun correctionColorFilter(correction: Correction?): ColorMatrixColorFilter? {
        if (correction == null || correction.isNeutral) return null
        val contrast = (100 + correction.contrast) / 100f
        val brightness = correction.brightness / 100f * 255f
        val matrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, brightness,
                0f, contrast, 0f, 0f, brightness,
                0f, 0f, contrast, 0f, brightness,
                0f, 0f, 0f, 1f, 0f
            )
        )
        if (correction.saturation != 0) {
            matrix.setSaturation((100 + correction.saturation) / 100f)
        }
        if (correction.hue != 0) {
            val hueMatrix = ColorMatrix().apply {
                setRotate(0, correction.hue.toFloat())
                setRotate(1, correction.hue.toFloat())
                setRotate(2, correction.hue.toFloat())
            }
            matrix.postConcat(hueMatrix)
        }
        return ColorMatrixColorFilter(matrix)
    }

    fun drawPictureBorder(
        scope: DrawScope,
        border: BorderStyle?,
        rect: RectF,
        ptToPx: (Float) -> Float
    ) {
        with(scope) {
            if (border == null || border.style == BorderLineStyle.NONE) return
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = ptToPx(border.widthPoints.toFloat()).coerceAtLeast(1f)
                color = parseAndroidColor(border.color) ?: android.graphics.Color.DKGRAY
                pathEffect = when (border.style) {
                    BorderLineStyle.DASHED -> android.graphics.DashPathEffect(floatArrayOf(12f, 8f), 0f)
                    BorderLineStyle.DOTTED -> android.graphics.DashPathEffect(floatArrayOf(2f, 6f), 0f)
                    else -> null
                }
            }
            drawIntoCanvas { canvas -> canvas.nativeCanvas.drawRect(rect, paint) }
        }
    }
}
