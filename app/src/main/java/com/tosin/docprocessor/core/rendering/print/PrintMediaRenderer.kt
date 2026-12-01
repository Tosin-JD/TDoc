package com.tosin.docprocessor.core.rendering.print

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import kotlin.math.roundToInt

/** Icon and media placeholder painting. */
internal class PrintMediaRenderer(
    private val context: PrintRenderContext,
    private val drawings: PrintDrawingRenderer
) {

    fun renderIconObject(
        scope: DrawScope,
        element: DocumentElement.Icon,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens
    ) {
        with(scope) {
            val box = drawings.objectBox(layoutResult, x, y, width, height)
            val bitmap = context.decodeImageBitmap(
                element.sourceUri,
                box.width.roundToInt().coerceAtLeast(1),
                box.height.roundToInt().coerceAtLeast(1)
            )
            if (bitmap != null) {
                val scale = minOf(box.width / bitmap.width, box.height / bitmap.height)
                val destWidth = bitmap.width * scale
                val destHeight = bitmap.height * scale
                val destX = box.left + (box.width - destWidth) / 2f
                val destY = box.top + (box.height - destHeight) / 2f
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawBitmap(
                        bitmap, null,
                        android.graphics.RectF(destX, destY, destX + destWidth, destY + destHeight),
                        null
                    )
                }
            } else {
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
                drawings.drawObjectLabel(scope, layoutResult, box)
            }
        }
    }

    fun renderMediaObject(
        scope: DrawScope,
        element: DocumentElement.Media,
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
            // Play affordance: filled triangle on the left edge.
            val cx = box.left + box.height * 0.5f
            val cy = box.top + box.height / 2f
            val r = box.height * 0.28f
            val path = Path().apply {
                moveTo(cx - r * 0.5f, cy - r)
                lineTo(cx - r * 0.5f, cy + r)
                lineTo(cx + r, cy)
                close()
            }
            drawPath(path, Color(tokens.contentText))
            val labelBox =
                box.copy(left = box.left + box.height + 8f, width = (box.width - box.height - 8f).coerceAtLeast(0f))
            drawings.drawObjectLabel(scope, layoutResult, labelBox)
        }
    }
}
