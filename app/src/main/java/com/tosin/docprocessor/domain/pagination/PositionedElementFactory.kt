package com.tosin.docprocessor.domain.pagination

import android.graphics.RectF
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.ElementIndentation
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PositionedElement

/** Builds positioned body elements with bounds, indentation and fragment metadata. */
internal class PositionedElementFactory(
    private val measurer: ElementMeasurer,
    private val layoutFactory: ElementLayoutFactory,
    private val indentationResolver: IndentationResolver,
    private val spacingResolver: SpacingResolver
) {

    fun create(
        element: DocumentElement,
        yPositionPt: Float,
        pageIndex: Int,
        dimensions: PageDimensions,
        isDarkMode: Boolean,
        logicalElementId: String = element.id,
        fragmentIndex: Int = 0,
        isFragment: Boolean = false,
        charStart: Int = 0,
        charEnd: Int = 0
    ): PositionedElement {
        val elementHeight = measurer.heightOf(element, dimensions)
        val indent = when (element) {
            is DocumentElement.Paragraph ->
                indentationResolver.resolve(element.style.indentation, element.listInfo)
            else -> ElementIndentation()
        }
        val paragraphSpacingBefore = (element as? DocumentElement.Paragraph)
            ?.let { spacingResolver.resolve(it.style.spacing).beforePt }
            ?: 0f

        val layoutResult = layoutFactory.createLayoutResult(element, dimensions, indent, isDarkMode)

        val bounds = when (element) {
            is DocumentElement.Table -> tableBounds(
                element = element,
                layoutResult = layoutResult,
                dimensions = dimensions,
                yTop = yPositionPt + paragraphSpacingBefore,
                yBottom = yPositionPt + elementHeight
            )

            else -> RectF(
                dimensions.marginLeft + indent.leftPt,
                yPositionPt + paragraphSpacingBefore,
                dimensions.marginLeft + dimensions.printableWidth - indent.rightPt,
                yPositionPt + elementHeight
            )
        }

        return PositionedElement(
            elementId = element.id,
            element = element,
            pageIndex = pageIndex,
            bounds = bounds,
            indentation = indent,
            metadata = mapOf("originalHeight" to elementHeight),
            layoutResult = layoutResult,
            logicalElementId = logicalElementId,
            fragmentIndex = fragmentIndex,
            isFragment = isFragment,
            charStart = charStart,
            charEnd = charEnd
        )
    }

    /** Table width/alignment honours authored `w:jc` when narrower than the column. */
    private fun tableBounds(
        element: DocumentElement.Table,
        layoutResult: LayoutResult,
        dimensions: PageDimensions,
        yTop: Float,
        yBottom: Float
    ): RectF {
        val laidOutWidth = (layoutResult as? LayoutResult.TableLayout)?.layout?.widthPt
            ?: dimensions.printableWidth
        val availableLeft = dimensions.marginLeft
        val availableRight = dimensions.marginLeft + dimensions.printableWidth
        val width = laidOutWidth.coerceIn(0f, dimensions.printableWidth)
        val (left, right) = when (element.presentation?.alignment ?: element.metadata.alignment) {
            TextAlignment.CENTER -> {
                val start = availableLeft + (dimensions.printableWidth - width) / 2f
                start to start + width
            }

            TextAlignment.END -> (availableRight - width) to availableRight
            else -> availableLeft to availableLeft + width
        }
        return RectF(left, yTop, right, yBottom)
    }
}
