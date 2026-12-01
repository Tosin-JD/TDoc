package com.tosin.docprocessor.core.rendering

import android.content.Context
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.RenderableElement
import com.tosin.docprocessor.domain.model.layout.layout
import com.tosin.docprocessor.domain.pagination.UnitConverter

/**
 * Single canvas paint entry point used by `CanvasPageView` (TODO2 Phase 3/4).
 *
 * Text blocks are painted straight from the pre-measured `StaticLayout` held by
 * [RenderableElement], so typing never rebuilds Compose text nodes. Rich
 * objects (images, tables, equations, charts, …) still delegate to the typed
 * print painters inside [PrintElementRenderer] to preserve authored fidelity;
 * that renderer remains available for PDF/export paths.
 */
class CanvasBlockPainter internal constructor(
    private val renderer: PrintElementRenderer,
    val unitConverter: UnitConverter
) {

    fun DrawScope.paint(
        element: RenderableElement,
        activeEditingElementId: String? = null,
        isDarkMode: Boolean = false
    ) {
        val isBeingEdited = activeEditingElementId != null &&
                (element.elementId == activeEditingElementId ||
                        element.logicalElementId == activeEditingElementId)

        if (!isBeingEdited && isDirectTextBlock(element) && element.layout != null) {
            element.drawPreMeasuredText(this, unitConverter)
            return
        }

        with(renderer) {
            render(
                positionedElement = element,
                activeEditingElementId = activeEditingElementId,
                isDarkMode = isDarkMode
            )
        }
    }

    private fun isDirectTextBlock(element: RenderableElement): Boolean =
        element.element is DocumentElement.Paragraph ||
                element.element is DocumentElement.SectionHeader

    companion object {
        fun create(
            context: Context,
            unitConverter: UnitConverter,
            imageLoader: DocumentImageLoader? = null,
            onDiagnostic: ((ParseDiagnostic) -> Unit)? = null
        ): CanvasBlockPainter = CanvasBlockPainter(
            renderer = PrintElementRenderer(
                unitConverter = unitConverter,
                imageDecoder = imageLoader?.let { ImageSourceDecoder(context, it) },
                imageLoader = imageLoader,
                onDiagnostic = onDiagnostic
            ),
            unitConverter = unitConverter
        )
    }
}
