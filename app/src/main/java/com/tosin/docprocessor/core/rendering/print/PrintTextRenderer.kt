package com.tosin.docprocessor.core.rendering.print

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult

/** Text placeholder drawing and header/footer separator. */
internal class PrintTextRenderer(context: PrintRenderContext) {

    fun renderTextOrPlaceholder(
        scope: DrawScope,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens
    ) {
        with(scope) {
            val layout = (layoutResult as? LayoutResult.TextLayout)?.layout
            if (layout != null) {
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.save()
                    canvas.nativeCanvas.clipRect(x, y, x + width, y + height)
                    canvas.nativeCanvas.translate(x, y)
                    layout.draw(canvas.nativeCanvas)
                    canvas.nativeCanvas.restore()
                }
                return
            }

            drawRect(
                color = Color(tokens.placeholderBorder).copy(alpha = 0.15f),
                topLeft = Offset(x, y),
                size = Size(width, height),
                style = Stroke(width = 1f)
            )
        }
    }

    fun renderHeaderFooter(
        scope: DrawScope,
        element: DocumentElement.HeaderFooter,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens
    ) {
        with(scope) {
            val separatorColor = Color(tokens.secondaryText).copy(alpha = 0.25f)
            if (element.content.kind == HeaderFooterKind.HEADER) {
                drawLine(separatorColor, Offset(x, y + height), Offset(x + width, y + height), strokeWidth = 0.5f)
            } else {
                drawLine(separatorColor, Offset(x, y), Offset(x + width, y), strokeWidth = 0.5f)
            }
            renderTextOrPlaceholder(scope, layoutResult, x, y, width, height, tokens)
        }
    }
}
