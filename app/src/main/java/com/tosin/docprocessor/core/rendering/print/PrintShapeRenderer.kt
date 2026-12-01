package com.tosin.docprocessor.core.rendering.print

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.document.model.style.RuleAnchor
import com.tosin.docprocessor.domain.document.model.style.ShapeType
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult

/** Shapes, paths, text boxes and horizontal rules. */
internal class PrintShapeRenderer(
    private val context: PrintRenderContext,
    private val drawings: PrintDrawingRenderer
) {

    fun renderHorizontalRule(
        scope: DrawScope,
        element: DocumentElement.HorizontalRule,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens
    ) {
        with(scope) {
            val style = element.style
            val thicknessPx = context.unitConverter.ptToPx(
                style.thicknessPoints.coerceIn(0.25, 12.0).toFloat()
            )
            val ruleWidthPx = width * style.widthFraction.coerceIn(0.05, 1.0).toFloat()
            val ruleColor =
                style.color?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
                    ?: Color(tokens.contentText)
            val offsetX = when (style.anchor) {
                RuleAnchor.CENTER -> x + (width - ruleWidthPx) / 2f
                RuleAnchor.RIGHT -> x + width - ruleWidthPx
                RuleAnchor.LEFT -> x
            }
            drawLine(
                color = ruleColor,
                start = Offset(offsetX, y + height / 2f),
                end = Offset(offsetX + ruleWidthPx, y + height / 2f),
                strokeWidth = thicknessPx
            )
        }
    }

    fun renderShapeObject(
        scope: DrawScope,
        element: DocumentElement.Shape,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens
    ) {
        with(scope) {
            val box = drawings.objectBox(layoutResult, x, y, width, height)
            val (fill, stroke) = drawings.objectPaints(element.frameStyle)
            val left = box.left
            val top = box.top
            val w = box.width
            val h = box.height
            when (element.shapeType) {
                ShapeType.RECTANGLE -> {
                    fill?.let {
                        drawRect(
                            it,
                            Offset(left, top),
                            Size(w, h)
                        )
                    }
                    drawRect(
                        stroke,
                        Offset(left, top),
                        Size(w, h),
                        style = Stroke(width = 2f)
                    )
                }

                ShapeType.ROUNDED_RECTANGLE -> {
                    val corner = CornerRadius(w * 0.08f, h * 0.08f)
                    fill?.let {
                        drawRoundRect(
                            it,
                            Offset(left, top),
                            Size(w, h),
                            cornerRadius = corner
                        )
                    }
                    drawRoundRect(
                        stroke,
                        Offset(left, top),
                        Size(w, h),
                        cornerRadius = corner,
                        style = Stroke(width = 2f)
                    )
                }

                ShapeType.ELLIPSE -> {
                    fill?.let {
                        drawOval(
                            it,
                            Offset(left, top),
                            Size(w, h)
                        )
                    }
                    drawOval(
                        stroke,
                        Offset(left, top),
                        Size(w, h),
                        style = Stroke(width = 2f)
                    )
                }

                ShapeType.LINE -> {
                    drawLine(
                        stroke,
                        Offset(left, top + h / 2f),
                        Offset(left + w, top + h / 2f),
                        strokeWidth = 2f
                    )
                }

                ShapeType.ARROW -> {
                    val midY = top + h / 2f
                    drawLine(
                        stroke,
                        Offset(left, midY),
                        Offset(left + w, midY),
                        strokeWidth = 2f
                    )
                    val head = (h * 0.25f).coerceAtLeast(6f)
                    drawLine(
                        stroke,
                        Offset(left + w, midY),
                        Offset(left + w - head, midY - head),
                        strokeWidth = 2f
                    )
                    drawLine(
                        stroke,
                        Offset(left + w, midY),
                        Offset(left + w - head, midY + head),
                        strokeWidth = 2f
                    )
                }

                else -> {
                    val path = shapePath(element, left, top, w, h)
                    fill?.let { drawPath(path, it) }
                    drawPath(path, stroke, style = Stroke(width = 2f))
                }
            }
            drawings.drawObjectLabel(scope, layoutResult, box)
        }
    }

    /** Polygon path for DIAMOND/TRIANGLE/FREEFORM. */
    private fun shapePath(
        element: DocumentElement.Shape,
        left: Float,
        top: Float,
        w: Float,
        h: Float
    ): Path {
        val path = Path()
        val points = element.points
        if (points.size >= 2) {
            points.forEachIndexed { index, (fx, fy) ->
                val px = left + fx.coerceIn(0f, 1f) * w
                val py = top + fy.coerceIn(0f, 1f) * h
                if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            return path
        }
        when (element.shapeType) {
            ShapeType.DIAMOND -> {
                path.moveTo(left + w / 2f, top)
                path.lineTo(left + w, top + h / 2f)
                path.lineTo(left + w / 2f, top + h)
                path.lineTo(left, top + h / 2f)
            }

            ShapeType.TRIANGLE -> {
                path.moveTo(left + w / 2f, top)
                path.lineTo(left + w, top + h)
                path.lineTo(left, top + h)
            }

            else -> {
                path.moveTo(left, top + h)
                path.lineTo(left + w / 3f, top)
                path.lineTo(left + 2f * w / 3f, top + h / 2f)
                path.lineTo(left + w, top)
                path.lineTo(left + w * 0.8f, top + h)
            }
        }
        path.close()
        return path
    }

    fun renderTextBoxObject(
        scope: DrawScope,
        element: DocumentElement.TextBox,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens
    ) {
        with(scope) {
            val box = drawings.objectBox(layoutResult, x, y, width, height)
            val (fill, stroke) = drawings.objectPaints(element.frameStyle)
            drawRect(
                color = fill ?: Color(tokens.placeholderBackground),
                topLeft = Offset(box.left, box.top),
                size = Size(box.width, box.height)
            )
            drawRect(
                color = stroke,
                topLeft = Offset(box.left, box.top),
                size = Size(box.width, box.height),
                style = Stroke(width = 1f)
            )
            drawings.drawObjectLabel(scope, layoutResult, box)
        }
    }

    fun renderObjectLabel(
        scope: DrawScope,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float
    ) {
        with(scope) {
            val box = drawings.objectBox(layoutResult, x, y, width, height)
            drawings.drawObjectLabel(scope, layoutResult, box)
        }
    }
}
