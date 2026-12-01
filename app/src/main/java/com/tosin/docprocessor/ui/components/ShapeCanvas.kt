package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.ShapeType

/**
 * Canvas preview for an authored [ShapeType], honouring fill/stroke colours
 * and rotation-independent frame style. Optional [text] is drawn below it.
 */
@Composable
internal fun ShapeCanvas(type: ShapeType, frame: FrameStyle, text: String?) {
    val fill = parseColor(frame.fillColor) ?: Color.Transparent
    val stroke = parseColor(frame.border?.color ?: frame.strokeColor) ?: Color.Gray
    Canvas(modifier = Modifier.fillMaxWidth().height(96.dp)) {
        val w = size.width * 0.7f
        val h = size.height * 0.7f
        val left = (size.width - w) / 2f
        val top = (size.height - h) / 2f
        when (type) {
            ShapeType.RECTANGLE, ShapeType.ROUNDED_RECTANGLE -> {
                drawRect(
                    color = fill,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    style = Fill
                )
                drawRect(
                    color = stroke,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    style = Stroke(3f)
                )
            }

            ShapeType.ELLIPSE -> {
                drawOval(color = fill, topLeft = Offset(left, top), size = Size(w, h))
                drawOval(color = stroke, topLeft = Offset(left, top), size = Size(w, h), style = Stroke(3f))
            }

            ShapeType.LINE -> drawLine(
                stroke, Offset(left, size.height / 2f), Offset(left + w, size.height / 2f), 3f
            )

            ShapeType.ARROW -> {
                drawLine(stroke, Offset(left, size.height / 2f), Offset(left + w, size.height / 2f), 3f)
                drawLine(
                    stroke, Offset(left + w, size.height / 2f),
                    Offset(left + w - 20f, size.height / 2f - 12f), 3f
                )
                drawLine(
                    stroke, Offset(left + w, size.height / 2f),
                    Offset(left + w - 20f, size.height / 2f + 12f), 3f
                )
            }

            ShapeType.DIAMOND, ShapeType.TRIANGLE, ShapeType.FREEFORM -> {
                val path = Path().apply {
                    when (type) {
                        ShapeType.DIAMOND -> {
                            moveTo(left + w / 2f, top)
                            lineTo(left + w, top + h / 2f)
                            lineTo(left + w / 2f, top + h)
                            lineTo(left, top + h / 2f)
                        }

                        ShapeType.TRIANGLE -> {
                            moveTo(left + w / 2f, top)
                            lineTo(left + w, top + h)
                            lineTo(left, top + h)
                        }

                        else -> {
                            moveTo(left, top + h)
                            lineTo(left + w / 3f, top)
                            lineTo(left + 2f * w / 3f, top + h / 2f)
                            lineTo(left + w, top)
                            lineTo(left + w * 0.8f, top + h)
                        }
                    }
                    close()
                }
                drawPath(path, fill)
                drawPath(path, stroke, style = Stroke(3f))
            }
        }
    }
    if (!text.isNullOrBlank()) {
        Text(text = text, modifier = Modifier.fillMaxWidth())
    }
}
