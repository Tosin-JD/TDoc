package com.tosin.docprocessor.core.text

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.text.Layout
import android.text.Spanned
import android.text.style.ReplacementSpan
import com.tosin.docprocessor.domain.document.model.style.StrikeKind
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind

/**
 * Draws authored underline styles that [android.text.style.UnderlineSpan]
 * cannot express (WF-D4): double/dotted/dashed/wavy and underline colour.
 *
 * It is a [ReplacementSpan] so [android.text.StaticLayout] measures the run
 * with the same [android.text.TextPaint] used for drawing.
 */
class StyledUnderlineSpan(
    private val kind: UnderlineKind,
    private val colorArgb: Int
) : ReplacementSpan() {

    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        metrics: Paint.FontMetricsInt?
    ): Int = paint.measureText(text, start, end).toInt()

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        canvas.drawText(text, start, end, x, y.toFloat(), paint)
        val width = paint.measureText(text, start, end)
        if (width <= 0f) return

        val underlinePaint = Paint(paint).apply {
            style = Paint.Style.STROKE
            color = colorArgb
            strokeWidth = when (kind) {
                UnderlineKind.DOUBLE -> paint.textSize * 0.045f
                UnderlineKind.DOTTED, UnderlineKind.DASHED, UnderlineKind.WAVE,
                UnderlineKind.WAVY_DOUBLE -> paint.textSize * 0.03f

                else -> paint.textSize * 0.04f
            }
            pathEffect = when (kind) {
                UnderlineKind.DOTTED -> DashPathEffect(floatArrayOf(paint.textSize * 0.08f, paint.textSize * 0.05f), 0f)
                UnderlineKind.DASHED -> DashPathEffect(floatArrayOf(paint.textSize * 0.18f, paint.textSize * 0.08f), 0f)
                else -> null
            }
        }
        val metrics = paint.fontMetrics
        val base = y + metrics.descent + paint.textSize * 0.08f
        when (kind) {
            UnderlineKind.DOUBLE -> {
                canvas.drawLine(x, base, x + width, base, underlinePaint)
                canvas.drawLine(
                    x,
                    base + paint.textSize * 0.07f,
                    x + width,
                    base + paint.textSize * 0.07f,
                    underlinePaint
                )
            }

            UnderlineKind.WAVE -> drawWave(canvas, x, base, width, paint.textSize * 0.05f, underlinePaint)
            UnderlineKind.WAVY_DOUBLE -> {
                drawWave(canvas, x, base, width, paint.textSize * 0.05f, underlinePaint)
                drawWave(
                    canvas, x, base + paint.textSize * 0.07f, width,
                    paint.textSize * 0.05f, underlinePaint
                )
            }

            else -> canvas.drawLine(x, base, x + width, base, underlinePaint)
        }
    }

    private fun drawWave(
        canvas: Canvas,
        startX: Float,
        y: Float,
        width: Float,
        amplitude: Float,
        paint: Paint
    ) {
        val waveLength = (width / 6f).coerceAtLeast(paint.strokeWidth * 4f)
        val path = Path()
        var x = startX
        var direction = 1f
        path.moveTo(x, y)
        while (x < startX + width) {
            val nextX = (x + waveLength / 2f).coerceAtMost(startX + width)
            path.quadTo(
                x + waveLength / 4f,
                y + direction * amplitude,
                nextX,
                y
            )
            direction *= -1f
            x = nextX
        }
        canvas.drawPath(path, paint)
    }
}

/** Draws authored double/wavy strikethrough where the platform span is plain. */
class StyledStrikeSpan(
    private val kind: StrikeKind,
    private val colorArgb: Int
) : ReplacementSpan() {

    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        metrics: Paint.FontMetricsInt?
    ): Int = paint.measureText(text, start, end).toInt()

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        canvas.drawText(text, start, end, x, y.toFloat(), paint)
        val width = paint.measureText(text, start, end)
        if (width <= 0f) return
        val strikePaint = Paint(paint).apply {
            style = Paint.Style.STROKE
            color = colorArgb
            strokeWidth = paint.textSize * if (kind == StrikeKind.DOUBLE) 0.03f else 0.04f
        }
        val metrics = paint.fontMetrics
        val center = y + (metrics.ascent + metrics.descent) / 2f
        canvas.drawLine(x, center, x + width, center, strikePaint)
        if (kind == StrikeKind.DOUBLE) {
            canvas.drawLine(x, center + paint.textSize * 0.08f, x + width, center + paint.textSize * 0.08f, strikePaint)
        } else if (kind == StrikeKind.WAVE) {
            val path = Path().apply {
                moveTo(x, center)
                var cx = x
                var direction = 1f
                while (cx < x + width) {
                    val next = (cx + paint.textSize * 0.12f).coerceAtMost(x + width)
                    quadTo(cx + paint.textSize * 0.06f, center + direction * paint.textSize * 0.025f, next, center)
                    direction *= -1f
                    cx = next
                }
            }
            canvas.drawPath(path, strikePaint)
        }
    }
}
