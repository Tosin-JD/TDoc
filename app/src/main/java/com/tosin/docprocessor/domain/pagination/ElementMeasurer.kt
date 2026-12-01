package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.framedStyle
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.objectPlainText
import kotlin.math.ceil

/** Measures element heights and owns the height/image layout caches. */
internal class ElementMeasurer(
    private val textMeasurer: TextMeasurer,
    private val unitConverter: UnitConverter,
    private val registry: LayoutRegistry,
    private val imageDimensionsProvider: ImageDimensionsProvider,
    private val tableLayouts: TableLayoutBuilder,
    private val imageLayoutConfig: ImageLayoutConfig
) : EstimateMetrics {

    private val indentationResolver = IndentationResolver()
    private val spacingResolver = SpacingResolver()
    private val measuredImageLayouts = mutableMapOf<String, LayoutResult.ImageLayout>()

    fun heightOf(element: DocumentElement, dimensions: PageDimensions): Float {
        registry.get(element.id, element)?.let { return it }

        val height = when (element) {
            is DocumentElement.Paragraph -> {
                val indent = indentationResolver.resolve(element.style.indentation, element.listInfo)
                val spacing = spacingResolver.resolve(element.style.spacing)
                var textHeight = textMeasurer.measureParagraph(
                    element.renderSpans(),
                    element.style,
                    dimensions.printableWidth,
                    indent,
                    letterSpacingPt = dimensions.docGridCharSpacePt
                )
                // WF-J14: snap paragraph height to the document grid pitch
                // unless the paragraph opts out via `w:snapToGrid` (P-05).
                val pitch = if (element.style.snapToGrid != false) {
                    dimensions.docGridLinePitchPt
                } else {
                    0f
                }
                if (pitch > 0f) {
                    textHeight = ceil(textHeight / pitch).toFloat() * pitch
                }
                spacing.beforePt + textHeight + spacing.afterPt
            }

            is DocumentElement.SectionHeader -> {
                val spacing = spacingResolver.resolve(element.style.spacing)
                var textHeight = textMeasurer.measureParagraph(
                    element.renderSpans(),
                    element.style,
                    dimensions.printableWidth,
                    letterSpacingPt = dimensions.docGridCharSpacePt
                )
                // WF-J14: snap paragraph height to the document grid pitch
                // unless the paragraph opts out via `w:snapToGrid` (P-05).
                val pitch = if (element.style.snapToGrid != false) {
                    dimensions.docGridLinePitchPt
                } else {
                    0f
                }
                if (pitch > 0f) {
                    textHeight = ceil(textHeight / pitch).toFloat() * pitch
                }
                spacing.beforePt + textHeight + spacing.afterPt
            }

            is DocumentElement.Table ->
                tableLayouts.build(element, dimensions.printableWidth).totalHeightPt.coerceAtLeast(24f)

            is DocumentElement.Image -> measureImage(element, dimensions)
            is DocumentElement.Drawing -> measureDrawing(element, dimensions)
            is DocumentElement.Shape,
            is DocumentElement.TextBox,
            is DocumentElement.WordArt,
            is DocumentElement.Chart,
            is DocumentElement.SmartArt,
            is DocumentElement.Icon,
            is DocumentElement.Equation,
            is DocumentElement.Media -> measureFramedObject(element, dimensions)

            is DocumentElement.EmbeddedObject -> measureEmbeddedObject(element, dimensions)
            is DocumentElement.Section,
            is DocumentElement.PageBreak -> 0f

            is DocumentElement.HorizontalRule ->
                (element.style.thicknessPoints.coerceIn(0.25, 12.0) + 8.0).toFloat()

            else -> 10f
        }

        registry.put(element.id, element, height)
        return height
    }

    fun imageLayoutFor(
        element: DocumentElement.Image,
        dimensions: PageDimensions,
        isDarkMode: Boolean = false
    ): LayoutResult.ImageLayout = measuredImageLayouts.getOrPut(element.id) {
        resolveImageLayout(
            element = element,
            availableWidthPt = dimensions.printableWidth,
            maxHeightPt = dimensions.bodyHeight * imageLayoutConfig.maxHeightFraction,
            isDarkMode = isDarkMode
        )
    }

    fun clearImageCache() = measuredImageLayouts.clear()

    private fun measureImage(
        element: DocumentElement.Image,
        dimensions: PageDimensions
    ): Float {
        // Measurement always bakes the light-mode caption; getOrPut preserves
        // that cached layout during a dark-mode render, matching print history.
        val layout = imageLayoutFor(element, dimensions, isDarkMode = false)
        val captionHeight = layout.captionLayout?.let { unitConverter.pxToPt(it.height.toFloat()) } ?: 0f
        val captionSpacing = if (captionHeight > 0f) imageLayoutConfig.captionSpacingPt else 0f
        return layout.displayHeightPt + captionSpacing + captionHeight
    }

    private fun resolveImageLayout(
        element: DocumentElement.Image,
        availableWidthPt: Float,
        maxHeightPt: Float,
        isDarkMode: Boolean
    ): LayoutResult.ImageLayout {
        val intrinsic = imageDimensionsProvider.intrinsicPoints(element.sourceUri)
        val scaled = ImageFrameLayoutPolicy.scale(
            intrinsicWidth = intrinsic?.widthPt,
            intrinsicHeight = intrinsic?.heightPt,
            availableWidth = availableWidthPt,
            maxHeight = maxHeightPt,
            frameStyle = element.frameStyle,
            fallbackHeight = imageLayoutConfig.fallbackHeightPt
        )

        val caption = element.caption?.takeIf { it.isNotBlank() }
        val captionLayout = caption?.let {
            textMeasurer.buildPlainTextLayout(
                text = it,
                fontSize = 10f,
                widthPt = availableWidthPt,
                isDarkMode = isDarkMode
            )
        }

        return LayoutResult.ImageLayout(
            intrinsicWidthPt = scaled.intrinsicWidth,
            intrinsicHeightPt = scaled.intrinsicHeight,
            displayWidthPt = scaled.displayWidth,
            displayHeightPt = scaled.displayHeight,
            sourceUri = element.sourceUri,
            caption = caption,
            captionLayout = captionLayout
        )
    }

    private fun measureDrawing(element: DocumentElement.Drawing, dimensions: PageDimensions): Float {
        val widthPt = element.info.widthEmu?.let { it / 914400f * 72f }
        val heightPt = element.info.heightEmu?.let { it / 914400f * 72f }
        if (widthPt == null || heightPt == null || widthPt <= 0f) return 200f

        val scale = if (widthPt > dimensions.printableWidth) dimensions.printableWidth / widthPt else 1f
        return (heightPt * scale).coerceAtLeast(1f)
    }

    /** Reserves the authored frame box, grown when the label needs more room. */
    private fun measureFramedObject(
        element: DocumentElement,
        dimensions: PageDimensions
    ): Float {
        val size = ObjectFrameLayoutPolicy.size(
            frameStyle = element.framedStyle,
            availableWidthPt = dimensions.printableWidth,
            maxHeightPt = dimensions.bodyHeight * PrintPaginationConstants.FRAMED_OBJECT_MAX_HEIGHT_FRACTION
        )
        val equationHeight = (element as? DocumentElement.Equation)?.let { eq ->
            val source = eq.linear?.trim()?.takeIf { it.isNotEmpty() }
                ?: eq.latex?.trim()?.takeIf { it.isNotEmpty() }
                ?: eq.omml?.let {
                    it.replace(Regex("<[^>]+>"), "").replace(Regex("\\s+"), " ").trim()
                }?.takeIf { it.isNotEmpty() }
            source?.let {
                com.tosin.docprocessor.domain.equation.layout.EquationLayoutEngine
                    .intrinsicSizePt(it).second + ObjectFrameLayoutPolicy.VERTICAL_PADDING_PT
            }
        } ?: 0f
        val label = element.objectPlainText().takeIf { it.isNotBlank() }
        val contentHeight = label?.let {
            textMeasurer.measurePlainText(
                text = it,
                fontSize = PrintPaginationConstants.OBJECT_LABEL_FONT_SIZE_PT,
                widthPt = (size.widthPt - 2 * PrintPaginationConstants.OBJECT_LABEL_INSET_PT)
                    .coerceAtLeast(1f)
            )
        } ?: 0f
        return maxOf(
            size.heightPt,
            contentHeight + ObjectFrameLayoutPolicy.VERTICAL_PADDING_PT,
            equationHeight
        ).coerceAtLeast(PrintPaginationConstants.MIN_FRAMED_OBJECT_HEIGHT_PT)
    }

    private fun measureEmbeddedObject(
        element: DocumentElement.EmbeddedObject,
        dimensions: PageDimensions
    ): Float {
        val label = "embedded object: ${element.info.programId ?: element.info.kind}"
        val textHeight = textMeasurer.measurePlainText(
            text = label,
            fontSize = PrintPaginationConstants.OBJECT_LABEL_FONT_SIZE_PT,
            widthPt = dimensions.printableWidth
        )
        return (textHeight + ObjectFrameLayoutPolicy.VERTICAL_PADDING_PT)
            .coerceAtLeast(PrintPaginationConstants.MIN_FRAMED_OBJECT_HEIGHT_PT)
    }

    override fun paragraphPt(
        element: DocumentElement.Paragraph,
        dimensions: PageDimensions
    ): Float {
        val indent = indentationResolver.resolve(element.style.indentation, element.listInfo)
        val spacing = spacingResolver.resolve(element.style.spacing)
        return spacing.beforePt + textMeasurer.measureParagraph(
            element.spans,
            element.style,
            dimensions.printableWidth,
            indent,
            letterSpacingPt = dimensions.docGridCharSpacePt
        ) + spacing.afterPt
    }

    override fun sectionHeaderPt(
        element: DocumentElement.SectionHeader,
        dimensions: PageDimensions
    ): Float = textMeasurer.measurePlainText(
        element.text,
        fontSize = 14f,
        isBold = true,
        widthPt = dimensions.printableWidth
    )

    override fun tablePt(element: DocumentElement.Table, dimensions: PageDimensions): Float =
        tableLayouts.build(element, dimensions.printableWidth).totalHeightPt

    override fun imagePt(element: DocumentElement.Image, dimensions: PageDimensions): Float =
        heightOf(element, dimensions)

    override fun drawingPt(element: DocumentElement.Drawing, dimensions: PageDimensions): Float =
        measureDrawing(element, dimensions)
}
