package com.tosin.docprocessor.core.rendering.print

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.rendering.AndroidMathMeasurer
import com.tosin.docprocessor.core.rendering.EquationCanvasPainter
import com.tosin.docprocessor.domain.equation.layout.EquationLayoutEngine
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult

/** Typeset equation layout and painting. */
internal class PrintEquationRenderer(
    private val context: PrintRenderContext,
    private val drawings: PrintDrawingRenderer
) {
    private val equationMeasurer = AndroidMathMeasurer()
    private val equationPainter = EquationCanvasPainter()

    fun renderEquation(
        scope: DrawScope,
        element: DocumentElement.Equation,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens
    ) {
        with(scope) {
            val box = drawings.objectBox(layoutResult, x, y, width, height)
            drawRect(
                color = Color(tokens.placeholderBackground),
                topLeft = Offset(box.left, box.top),
                size = Size(box.width, box.height)
            )
            drawRect(
                color = Color(tokens.placeholderBorder),
                topLeft = Offset(box.left, box.top),
                size = Size(box.width, box.height),
                style = Stroke(width = 1f)
            )

            val source = element.linear?.trim()?.takeIf { it.isNotEmpty() }
                ?: element.latex?.trim()?.takeIf { it.isNotEmpty() }
                ?: element.omml?.let {
                    it.replace(Regex("<[^>]+>"), "").replace(Regex("\\s+"), " ").trim()
                }?.takeIf { it.isNotEmpty() }
            if (source == null) {
                drawings.drawObjectLabel(scope, layoutResult, box)
                return
            }

            val eqBox = EquationLayoutEngine.layoutLinear(
                linear = source,
                measurer = equationMeasurer
            )
            val scale = context.unitConverter.ptToPx(1f)
            val eqWidth = eqBox.width * scale
            val eqHeight = eqBox.height * scale
            if (eqWidth <= 0f || eqHeight <= 0f) {
                drawings.drawObjectLabel(scope, layoutResult, box)
                return
            }
            val fit = minOf(1f, box.width / eqWidth, box.height / eqHeight).coerceAtLeast(0.05f)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.save()
                canvas.nativeCanvas.clipRect(box.left, box.top, box.left + box.width, box.top + box.height)
                val drawX = box.left + (box.width - eqWidth * fit) / 2f
                val drawY = box.top + (box.height - eqHeight * fit) / 2f
                canvas.nativeCanvas.translate(drawX, drawY)
                canvas.nativeCanvas.scale(fit, fit)
                equationPainter.paint(
                    canvas.nativeCanvas,
                    eqBox,
                    0f,
                    0f,
                    scale,
                    tokens.contentText
                )
                canvas.nativeCanvas.restore()
            }
        }
    }
}
