package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.framedStyle
import com.tosin.docprocessor.domain.model.layout.ElementIndentation
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.objectPlainText

/** Builds the typed [LayoutResult] payload attached to each positioned element. */
internal class ElementLayoutFactory(
    private val textMeasurer: TextMeasurer,
    private val unitConverter: UnitConverter,
    private val measurer: ElementMeasurer,
    private val tableLayouts: TableLayoutBuilder
) {

    fun createLayoutResult(
        element: DocumentElement,
        dimensions: PageDimensions,
        indentation: ElementIndentation = ElementIndentation(),
        isDarkMode: Boolean = false
    ): LayoutResult {
        val widthPt = dimensions.printableWidth
        return when (element) {
            is DocumentElement.Paragraph ->
                textMeasurer.buildParagraphLayout(
                    element.renderSpans(),
                    element.style,
                    widthPt,
                    indentation,
                    isDarkMode,
                    letterSpacingPt = dimensions.docGridCharSpacePt
                )?.let { LayoutResult.TextLayout(it) } ?: LayoutResult.Empty

            is DocumentElement.SectionHeader ->
                textMeasurer.buildParagraphLayout(
                    spans = element.renderSpans(),
                    style = element.style,
                    widthPt = widthPt,
                    isDarkMode = isDarkMode,
                    letterSpacingPt = dimensions.docGridCharSpacePt
                )?.let { LayoutResult.TextLayout(it) } ?: LayoutResult.Empty

            is DocumentElement.Table ->
                LayoutResult.TableLayout(tableLayouts.build(element, widthPt, indentation, isDarkMode))

            is DocumentElement.Image ->
                measurer.imageLayoutFor(element, dimensions, isDarkMode)

            is DocumentElement.Drawing ->
                buildTextLayoutResult("drawing: ${element.info.kind}", widthPt, isDarkMode)

            is DocumentElement.Note ->
                buildTextLayoutResult(
                    "${element.info.kind.name.lowercase()}: ${element.info.text}", widthPt, isDarkMode
                )

            is DocumentElement.Comment ->
                buildTextLayoutResult(
                    "comment by ${element.info.author ?: "unknown"}: ${element.info.text}",
                    widthPt,
                    isDarkMode
                )

            is DocumentElement.Bookmark ->
                buildTextLayoutResult(
                    "bookmark ${element.info.boundary.name.lowercase()}: ${element.info.name.ifBlank { element.info.id }}",
                    widthPt,
                    isDarkMode
                )

            is DocumentElement.Field ->
                buildTextLayoutResult(
                    "field ${element.info.type}: ${element.info.instruction}", widthPt, isDarkMode
                )

            is DocumentElement.Metadata ->
                buildTextLayoutResult(
                    buildString {
                        append(element.info.title ?: element.info.kind)
                        append(": ")
                        append(element.info.summary)
                    },
                    widthPt,
                    isDarkMode
                )

            is DocumentElement.EmbeddedObject ->
                buildTextLayoutResult(
                    "embedded object: ${element.info.programId ?: element.info.kind}",
                    widthPt,
                    isDarkMode
                )

            is DocumentElement.Shape,
            is DocumentElement.TextBox,
            is DocumentElement.WordArt,
            is DocumentElement.Chart,
            is DocumentElement.SmartArt,
            is DocumentElement.Icon,
            is DocumentElement.Equation,
            is DocumentElement.Media ->
                framedObjectLayout(
                    element,
                    widthPt,
                    dimensions.bodyHeight * PrintPaginationConstants.FRAMED_OBJECT_MAX_HEIGHT_FRACTION,
                    isDarkMode
                )

            else -> LayoutResult.Empty
        }
    }

    /** Authored frame box plus a pre-shaped label layout for editable objects. */
    private fun framedObjectLayout(
        element: DocumentElement,
        availableWidthPt: Float,
        maxHeightPt: Float,
        isDarkMode: Boolean
    ): LayoutResult {
        val size = ObjectFrameLayoutPolicy.size(
            frameStyle = element.framedStyle,
            availableWidthPt = availableWidthPt,
            maxHeightPt = maxHeightPt
        )
        val label = element.objectPlainText().takeIf { it.isNotBlank() }
        val labelLayout = label?.let {
            textMeasurer.buildPlainTextLayout(
                text = it,
                fontSize = PrintPaginationConstants.OBJECT_LABEL_FONT_SIZE_PT,
                isBold = element is DocumentElement.WordArt || element is DocumentElement.Chart,
                widthPt = (size.widthPt - 2 * PrintPaginationConstants.OBJECT_LABEL_INSET_PT)
                    .coerceAtLeast(1f),
                isDarkMode = isDarkMode
            )
        }
        return LayoutResult.ObjectLayout(
            widthPt = size.widthPt,
            heightPt = size.heightPt,
            label = label,
            labelLayout = labelLayout
        )
    }

    private fun buildTextLayoutResult(
        text: String,
        widthPt: Float,
        isDarkMode: Boolean
    ): LayoutResult {
        val layout = textMeasurer.buildPlainTextLayout(
            text = text,
            fontSize = 10f,
            widthPt = widthPt,
            isDarkMode = isDarkMode
        )
        return layout?.let { LayoutResult.TextLayout(it) } ?: LayoutResult.Empty
    }
}
