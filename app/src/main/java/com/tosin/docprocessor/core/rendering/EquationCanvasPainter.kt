package com.tosin.docprocessor.core.rendering

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.tosin.docprocessor.domain.equation.layout.EquationBox
import com.tosin.docprocessor.domain.equation.layout.MathMeasurer

/**
 * Draws a laid-out [EquationBox] tree onto an [android.graphics.Canvas].
 *
 * Shared by the print-layout renderer ([PrintElementRenderer]) and the mobile
 * Compose renderer ([com.tosin.docprocessor.ui.components.EquationView]) so
 * both views typeset equations identically (WF-P2). All coordinates arrive in
 * pixels; callers convert the point-based layout via [scale].
 */
class EquationCanvasPainter {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.LEFT
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    /**
     * Paints [box] with its top-left corner at ([left], [top]).
     * [scale] converts layout points to canvas pixels.
     */
    fun paint(
        canvas: Canvas,
        box: EquationBox,
        left: Float,
        top: Float,
        scale: Float,
        color: Int
    ) {
        paint.color = color
        linePaint.color = color
        drawBox(canvas, box, left, top, scale)
    }

    private fun drawBox(canvas: Canvas, box: EquationBox, x: Float, y: Float, scale: Float) {
        when (box) {
            is EquationBox.Leaf -> drawText(canvas, box.text, box.fontSize, x, y + box.baseline * scale, scale)

            is EquationBox.Row -> {
                box.children.forEachIndexed { i, child ->
                    val cx = x + box.offsets[i] * scale
                    // children share the row baseline
                    val cy = y + (box.baseline - child.baseline) * scale
                    drawBox(canvas, child, cx, cy, scale)
                }
            }

            is EquationBox.Fraction -> {
                drawBox(canvas, box.numerator, x + box.numeratorX * scale, y + box.numeratorTop * scale, scale)
                drawBox(canvas, box.denominator, x + box.denominatorX * scale, y + box.denominatorTop * scale, scale)
                val barW = maxOf(box.numerator.width, box.denominator.width)
                val barX = x + (box.width - barW) / 2f * scale
                val barTop = y + box.barTop * scale
                canvas.drawRect(
                    RectF(barX, barTop, barX + barW * scale, barTop + box.barThickness * scale),
                    linePaint
                )
            }

            is EquationBox.Radical -> {
                box.degree?.let {
                    drawBox(canvas, it, x + box.degreeX * scale, y + box.degreeTop * scale, scale)
                }
                drawText(
                    canvas,
                    box.sign.text,
                    box.sign.fontSize,
                    x + box.signX * scale,
                    y + box.signTop * scale + box.sign.baseline * scale,
                    scale
                )
                drawBox(canvas, box.radicand, x + box.radicandX * scale, y + box.radicandTop * scale, scale)
                // vinculum over the radicand
                canvas.drawRect(
                    RectF(
                        x + box.vinculumX * scale,
                        y + box.vinculumTop * scale,
                        x + (box.vinculumX + box.vinculumWidth) * scale,
                        y + (box.vinculumTop + box.vinculumThickness) * scale
                    ),
                    linePaint
                )
            }

            is EquationBox.Script -> {
                drawBox(canvas, box.base, x, y + (box.baseline - box.base.baseline) * scale, scale)
                box.sup?.let { drawBox(canvas, it, x + box.scriptX * scale, y + box.supTop * scale, scale) }
                box.sub?.let { drawBox(canvas, it, x + box.scriptX * scale, y + box.subTop * scale, scale) }
            }

            is EquationBox.Nary -> {
                box.upper?.let { drawBox(canvas, it, x + box.upperX * scale, y + box.upperTop * scale, scale) }
                box.lower?.let { drawBox(canvas, it, x + box.lowerX * scale, y + box.lowerTop * scale, scale) }
                drawText(
                    canvas,
                    box.op.text,
                    box.op.fontSize,
                    x + box.opX * scale,
                    y + box.opTop * scale + box.op.baseline * scale,
                    scale
                )
                box.body?.let { drawBox(canvas, it, x + box.bodyX * scale, y + box.bodyTop * scale, scale) }
            }

            is EquationBox.Matrix -> {
                drawText(
                    canvas,
                    box.openBracket.text,
                    box.openBracket.fontSize,
                    x + box.openX * scale,
                    y + box.bracketTop * scale + box.openBracket.baseline * scale,
                    scale
                )
                drawText(
                    canvas,
                    box.closeBracket.text,
                    box.closeBracket.fontSize,
                    x + box.closeX * scale,
                    y + box.bracketTop * scale + box.closeBracket.baseline * scale,
                    scale
                )
                box.cells.forEachIndexed { r, row ->
                    row.forEachIndexed { c, cell ->
                        val (cx, cy) = box.cellOffsets[r][c]
                        // center each cell inside its grid slot
                        val slotW = box.cellOffsets[r].getOrNull(c + 1)?.first?.minus(cx) ?: (box.width - cx)
                        val slotH =
                            if (r + 1 < box.cells.size) box.cellOffsets[r + 1][c].second - cy else box.height - cy
                        val drawX = x + (cx + (slotW - cell.width) / 2f) * scale
                        val drawY = y + (cy + (slotH - cell.height) / 2f) * scale
                        drawBox(canvas, cell, drawX, drawY, scale)
                    }
                }
            }
        }
    }

    private fun drawText(canvas: Canvas, text: String, fontSizePt: Float, x: Float, baselineY: Float, scale: Float) {
        paint.textSize = fontSizePt * scale
        canvas.drawText(text, x, baselineY, paint)
    }
}

/**
 * Android-backed [MathMeasurer] using [Paint.measureText]; text height is
 * approximated as 1em with 0.8em ascent — matching [HeuristicMathMeasurer]'s
 * vertical metrics so layout stays deterministic across measurers.
 */
class AndroidMathMeasurer : MathMeasurer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    }

    override fun measureWidthPt(text: String, fontSizePt: Float): Float {
        paint.textSize = fontSizePt * PX_PER_PT
        return paint.measureText(text) / PX_PER_PT
    }

    private companion object {
        /** Canvas px per layout pt at density=1; callers scale by density. */
        const val PX_PER_PT = 1.333f
    }
}
