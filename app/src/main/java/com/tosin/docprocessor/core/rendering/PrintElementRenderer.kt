package com.tosin.docprocessor.core.rendering

import androidx.compose.ui.graphics.drawscope.DrawScope
import com.tosin.docprocessor.core.rendering.print.PrintChartRenderer
import com.tosin.docprocessor.core.rendering.print.PrintDrawingRenderer
import com.tosin.docprocessor.core.rendering.print.PrintEquationRenderer
import com.tosin.docprocessor.core.rendering.print.PrintImageRenderer
import com.tosin.docprocessor.core.rendering.print.PrintMediaRenderer
import com.tosin.docprocessor.core.rendering.print.PrintRenderContext
import com.tosin.docprocessor.core.rendering.print.PrintShapeRenderer
import com.tosin.docprocessor.core.rendering.print.PrintTableBorders
import com.tosin.docprocessor.core.rendering.print.PrintTableRenderer
import com.tosin.docprocessor.core.rendering.print.PrintTextRenderer
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter

class PrintElementRenderer(
    private val unitConverter: UnitConverter,
    private val imageDecoder: ImageSourceDecoder? = null,
    private val imageLoader: DocumentImageLoader? = null,
    private val onDiagnostic: ((ParseDiagnostic) -> Unit)? = null
) {
    private val context = PrintRenderContext(unitConverter, imageDecoder, imageLoader, onDiagnostic)
    private val text = PrintTextRenderer(context)
    private val images = PrintImageRenderer(context)
    private val drawings = PrintDrawingRenderer(context, text)
    private val shapes = PrintShapeRenderer(context, drawings)
    private val equations = PrintEquationRenderer(context, drawings)
    private val charts = PrintChartRenderer(context, drawings)
    private val media = PrintMediaRenderer(context, drawings)
    private val borders = PrintTableBorders(context)
    private val tables = PrintTableRenderer(context, borders)

    fun DrawScope.render(
        positionedElement: PositionedElement,
        renderTextContent: Boolean = true,
        activeEditingElementId: String? = null,
        isDarkMode: Boolean = false
    ) {
        val bounds = positionedElement.bounds
        val x = unitConverter.ptToPx(bounds.left)
        val y = unitConverter.ptToPx(bounds.top)
        val width = unitConverter.ptToPx(bounds.width())
        val height = unitConverter.ptToPx(bounds.height())
        val tokens = context.tokens(isDarkMode)

        val isBeingEdited = activeEditingElementId != null && (
                positionedElement.elementId == activeEditingElementId ||
                        positionedElement.logicalElementId == activeEditingElementId
                )
        val shouldRenderText = renderTextContent && !isBeingEdited

        when (val element = positionedElement.element) {
            is DocumentElement.Image ->
                images.renderImage(this, element, positionedElement.layoutResult, x, y, width, height, tokens)

            is DocumentElement.Table ->
                tables.renderTable(
                    this, element, positionedElement.layoutResult, x, y, width, height, tokens, isDarkMode
                )

            is DocumentElement.Drawing ->
                drawings.renderDrawing(
                    this, element, positionedElement.layoutResult, x, y, width, height, tokens, isDarkMode
                )

            is DocumentElement.Shape ->
                shapes.renderShapeObject(this, element, positionedElement.layoutResult, x, y, width, height, tokens)

            is DocumentElement.TextBox ->
                shapes.renderTextBoxObject(this, element, positionedElement.layoutResult, x, y, width, height, tokens)

            is DocumentElement.WordArt ->
                shapes.renderObjectLabel(this, positionedElement.layoutResult, x, y, width, height)

            is DocumentElement.Equation ->
                equations.renderEquation(this, element, positionedElement.layoutResult, x, y, width, height, tokens)

            is DocumentElement.Chart ->
                charts.renderChartObject(this, element, positionedElement.layoutResult, x, y, width, height, tokens)

            is DocumentElement.SmartArt ->
                charts.renderSmartArtObject(this, element, positionedElement.layoutResult, x, y, width, height, tokens)

            is DocumentElement.Icon ->
                media.renderIconObject(this, element, positionedElement.layoutResult, x, y, width, height, tokens)

            is DocumentElement.Media ->
                media.renderMediaObject(this, element, positionedElement.layoutResult, x, y, width, height, tokens)

            is DocumentElement.HorizontalRule ->
                shapes.renderHorizontalRule(this, element, x, y, width, height, tokens)

            is DocumentElement.HeaderFooter -> {
                if (shouldRenderText) {
                    text.renderHeaderFooter(this, element, positionedElement.layoutResult, x, y, width, height, tokens)
                }
            }

            else -> {
                renderParagraphChrome(element, x, y, width, height, isDarkMode)
                if (shouldRenderText) {
                    text.renderTextOrPlaceholder(this, positionedElement.layoutResult, x, y, width, height, tokens)
                }
            }
        }
    }

    /**
     * P-04: paints authored paragraph shading (`w:shd`) and borders (`w:pBdr`)
     * behind the text. The border box hugs the text region — paragraph
     * before/after spacing is excluded, matching Word's behaviour.
     */
    private fun DrawScope.renderParagraphChrome(
        element: DocumentElement,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        isDarkMode: Boolean
    ) {
        val style = when (element) {
            is DocumentElement.Paragraph -> element.style
            is DocumentElement.SectionHeader -> element.style
            else -> return
        }
        val spacing = style.spacing
        val beforePx = spacing.before?.let { unitConverter.ptToPx(it / 20f) } ?: 0f
        val afterPx = spacing.after?.let { unitConverter.ptToPx(it / 20f) } ?: 0f
        val top = y + beforePx
        val boxHeight = (height - beforePx - afterPx).coerceAtLeast(1f)

        style.shading?.fill?.let { fill ->
            parseColor(fill)?.let { argb ->
                drawRect(
                    color = androidx.compose.ui.graphics.Color(argb),
                    topLeft = androidx.compose.ui.geometry.Offset(x, top),
                    size = androidx.compose.ui.geometry.Size(width, boxHeight)
                )
            }
        }

        style.borders.forEach { border ->
            if (border.style.equals("nil", true) || border.style.equals("none", true)) return@forEach
            val color = parseColor(border.color ?: "auto") ?: parseColor("000000") ?: return@forEach
            val strokeWidth = ((border.widthPoints ?: 0.5).toFloat() * 2f).coerceIn(0.5f, 8f)
            val c = androidx.compose.ui.graphics.Color(color)
            val leftTop = androidx.compose.ui.geometry.Offset(x, top)
            val rightBottom = androidx.compose.ui.geometry.Offset(x + width, top + boxHeight)
            when (border.side) {
                "top" -> drawLine(c, leftTop, androidx.compose.ui.geometry.Offset(x + width, top), strokeWidth)
                "bottom" -> drawLine(
                    c,
                    androidx.compose.ui.geometry.Offset(x, top + boxHeight),
                    rightBottom,
                    strokeWidth
                )

                "left" -> drawLine(c, leftTop, androidx.compose.ui.geometry.Offset(x, top + boxHeight), strokeWidth)
                "right" -> drawLine(c, androidx.compose.ui.geometry.Offset(x + width, top), rightBottom, strokeWidth)
                // `between`/`bar` have no single-edge equivalent; draw the box.
                else -> drawRect(
                    color = c,
                    topLeft = leftTop,
                    size = androidx.compose.ui.geometry.Size(width, boxHeight),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth)
                )
            }
        }
    }

    private fun parseColor(value: String): Int? {
        val normalized = when {
            value.equals("auto", true) -> return null
            value.startsWith("#") -> value
            value.startsWith("rgb") -> value
            else -> "#$value"
        }
        return runCatching { android.graphics.Color.parseColor(normalized) }.getOrNull()
    }
}
