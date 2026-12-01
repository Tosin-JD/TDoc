package com.tosin.docprocessor.core.rendering.print

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import kotlin.math.roundToInt

/** Bounded image decode, crop, corrections and image frame. */
internal class PrintImageRenderer(private val context: PrintRenderContext) {

    fun renderImage(
        scope: DrawScope,
        element: DocumentElement.Image,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens
    ) {
        with(scope) {
            val layout = layoutResult as? LayoutResult.ImageLayout
            val targetWidth = layout?.displayWidthPt
                ?.takeIf { it > 0f }
                ?.let { context.unitConverter.ptToPx(it).roundToInt() }
                ?: width.roundToInt()
            val targetHeight = layout?.displayHeightPt
                ?.takeIf { it > 0f }
                ?.let { context.unitConverter.ptToPx(it).roundToInt() }
                ?: height.roundToInt()
            val bitmap = context.decodeImageBitmap(element.sourceUri, targetWidth, targetHeight)

            if (bitmap != null) {
                val destWidth = context.unitConverter.ptToPx(layout?.displayWidthPt ?: width)
                val destHeight = context.unitConverter.ptToPx(layout?.displayHeightPt ?: height)
                val frame = element.frameStyle
                val xOffsetPx = if (frame.anchor == FrameAnchor.ANCHORED) {
                    frame.positionXPoints?.let { context.unitConverter.ptToPx(it.toFloat()) }
                } else null
                val yOffsetPx = if (frame.anchor == FrameAnchor.ANCHORED) {
                    frame.positionYPoints?.let { context.unitConverter.ptToPx(it.toFloat()) }
                } else null
                val destX = xOffsetPx?.let { x + it } ?: (x + (width - destWidth) / 2f)
                val destY = yOffsetPx?.let { y + it } ?: y
                val destination = android.graphics.RectF(destX, destY, destX + destWidth, destY + destHeight)
                val sourceRect = croppedSourceRect(bitmap, frame)
                val picturePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    colorFilter = PrintPaintSupport.correctionColorFilter(frame.corrections)
                }

                rotate(frame.rotationDegrees?.toFloat() ?: 0f, Offset(destination.centerX(), destination.centerY())) {
                    val shadow = frame.effects?.shadow
                    if (shadow?.enabled == true) {
                        drawRect(
                            color = Color(0x33000000),
                            topLeft = Offset(destination.left + 3f, destination.top + 3f),
                            size = Size(destWidth, destHeight)
                        )
                    }
                    val glow = frame.effects?.glow
                    if (glow?.enabled == true) {
                        drawRect(
                            color = PrintPaintSupport.parseAndroidColor(glow.color)?.let { Color(it) }
                                ?: Color(0x55FFFFFF),
                            topLeft = Offset(destination.left - 4f, destination.top - 4f),
                            size = Size(destWidth + 8f, destHeight + 8f)
                        )
                    }
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        native.save()
                        if (frame.flipHorizontal || frame.flipVertical) {
                            val cx = destination.centerX()
                            val cy = destination.centerY()
                            native.translate(cx, cy)
                            native.scale(
                                if (frame.flipHorizontal) -1f else 1f,
                                if (frame.flipVertical) -1f else 1f
                            )
                            native.translate(-cx, -cy)
                        }
                        native.drawBitmap(bitmap, sourceRect, destination, picturePaint)
                        native.restore()
                    }
                    PrintPaintSupport.drawPictureBorder(
                        this, frame.border, destination, context.unitConverter::ptToPx
                    )
                }

                if (layout?.captionLayout != null) {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.save()
                        canvas.nativeCanvas.clipRect(x, destY + destHeight, x + width, y + height)
                        canvas.nativeCanvas.translate(x, destY + destHeight)
                        layout.captionLayout.draw(canvas.nativeCanvas)
                        canvas.nativeCanvas.restore()
                    }
                }
            } else {
                drawRect(
                    color = Color(tokens.placeholderBackground),
                    topLeft = Offset(x, y),
                    size = Size(width, height)
                )
                drawRect(
                    color = Color(tokens.placeholderBorder),
                    topLeft = Offset(x, y),
                    size = Size(width, height),
                    style = Stroke(width = 1f)
                )
                drawLine(
                    color = Color(tokens.placeholderBorder),
                    start = Offset(x, y),
                    end = Offset(x + width, y + height),
                    strokeWidth = 1f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(tokens.placeholderBorder),
                    start = Offset(x + width, y),
                    end = Offset(x, y + height),
                    strokeWidth = 1f,
                    cap = StrokeCap.Round
                )
            }
        }
    }

    private fun croppedSourceRect(
        bitmap: android.graphics.Bitmap,
        frame: FrameStyle
    ): android.graphics.Rect {
        val left = (frame.cropLeft ?: 0.0).coerceIn(0.0, 0.95)
        val top = (frame.cropTop ?: 0.0).coerceIn(0.0, 0.95)
        val right = (frame.cropRight ?: 0.0).coerceIn(0.0, 0.95)
        val bottom = (frame.cropBottom ?: 0.0).coerceIn(0.0, 0.95)
        if (left + right >= 1.0 || top + bottom >= 1.0) {
            return android.graphics.Rect(0, 0, bitmap.width, bitmap.height)
        }
        return android.graphics.Rect(
            (bitmap.width * left).toInt(),
            (bitmap.height * top).toInt(),
            (bitmap.width * (1.0 - right)).toInt().coerceAtLeast(1),
            (bitmap.height * (1.0 - bottom)).toInt().coerceAtLeast(1)
        )
    }
}
