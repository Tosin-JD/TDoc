package com.tosin.docprocessor.core.rendering.print

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult

/** Generic drawings, shared object boxes/labels and object paints. */
internal class PrintDrawingRenderer(
    private val context: PrintRenderContext,
    private val text: PrintTextRenderer
) {

    /** The authored object box, centered inside the element bounds. */
    internal data class ObjectBox(val left: Float, val top: Float, val width: Float, val height: Float)

    fun renderDrawing(
        scope: DrawScope,
        element: DocumentElement.Drawing,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens,
        isDarkMode: Boolean
    ) {
        with(scope) {
            val pageBg = tokens.pageBackground
            DocumentTextColorResolver.resolveBackgroundColor(
                element.info.fillColor, tokens, isDarkMode, pageBg
            )?.let { argb ->
                drawRect(
                    color = Color(argb),
                    topLeft = Offset(x, y),
                    size = Size(width, height)
                )
            }
            DocumentTextColorResolver.parseColorString(element.info.strokeColor)?.let { argb ->
                val stroke = DocumentTextColorResolver.resolveBorderColorArgb(
                    argb, tokens, isDarkMode, pageBg
                )
                drawRect(
                    color = Color(stroke),
                    topLeft = Offset(x, y),
                    size = Size(width, height),
                    style = Stroke(width = 1f)
                )
            }
            text.renderTextOrPlaceholder(scope, layoutResult, x, y, width, height, tokens)
        }
    }

    fun objectBox(
        layoutResult: LayoutResult,
        boundsLeft: Float,
        boundsTop: Float,
        boundsWidth: Float,
        boundsHeight: Float
    ): ObjectBox {
        val obj = layoutResult as? LayoutResult.ObjectLayout
            ?: return ObjectBox(boundsLeft, boundsTop, boundsWidth, boundsHeight)
        val w = context.unitConverter.ptToPx(obj.widthPt).coerceAtMost(boundsWidth)
        val h = context.unitConverter.ptToPx(obj.heightPt).coerceAtMost(boundsHeight)
        val left = boundsLeft + (boundsWidth - w).coerceAtLeast(0f) / 2f
        return ObjectBox(left, boundsTop + (boundsHeight - h).coerceAtLeast(0f) / 2f, w, h)
    }

    fun drawObjectLabel(scope: DrawScope, layoutResult: LayoutResult, box: ObjectBox) {
        with(scope) {
            val label = (layoutResult as? LayoutResult.ObjectLayout)?.labelLayout ?: return
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.save()
                canvas.nativeCanvas.clipRect(box.left, box.top, box.left + box.width, box.top + box.height)
                canvas.nativeCanvas.translate(box.left + 4f, box.top + 4f)
                label.draw(canvas.nativeCanvas)
                canvas.nativeCanvas.restore()
            }
        }
    }

    fun objectPaints(frame: FrameStyle): Pair<Color?, Color> {
        val fill = PrintPaintSupport.parseAndroidColor(frame.fillColor)?.let { Color(it) }
        val stroke = PrintPaintSupport.parseAndroidColor(frame.border?.color ?: frame.strokeColor)
            ?.let { Color(it) } ?: Color(android.graphics.Color.DKGRAY)
        return fill to stroke
    }
}
