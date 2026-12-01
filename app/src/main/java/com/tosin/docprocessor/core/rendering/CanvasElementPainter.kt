package com.tosin.docprocessor.core.rendering

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.tosin.docprocessor.domain.model.layout.RenderableElement
import com.tosin.docprocessor.domain.model.layout.heightPt
import com.tosin.docprocessor.domain.model.layout.layout
import com.tosin.docprocessor.domain.model.layout.widthPt
import com.tosin.docprocessor.domain.model.layout.xOffsetPt
import com.tosin.docprocessor.domain.model.layout.yOffsetPt
import com.tosin.docprocessor.domain.pagination.UnitConverter

/**
 * Canvas paint entry points for [RenderableElement] (TODO2 Phase 3).
 *
 * [draw] is the single-element path used by `CanvasPageView`; non-text objects
 * still delegate their authored rendering to the existing typed renderers so
 * fidelity is preserved while the page itself is painted in one canvas pass.
 */
fun RenderableElement.draw(
    scope: DrawScope,
    painter: PrintElementRenderer,
    activeEditingElementId: String? = null,
    isDarkMode: Boolean = false
) {
    with(painter) {
        scope.render(
            positionedElement = this@draw,
            activeEditingElementId = activeEditingElementId,
            isDarkMode = isDarkMode
        )
    }
}

/** Paints only the pre-measured `StaticLayout`, without a secondary renderer. */
fun RenderableElement.drawPreMeasuredText(
    scope: DrawScope,
    unitConverter: UnitConverter
) {
    val measured = layout ?: return
    val x = unitConverter.ptToPx(xOffsetPt)
    val y = unitConverter.ptToPx(yOffsetPt)
    scope.drawIntoCanvas { canvas ->
        canvas.nativeCanvas.save()
        canvas.nativeCanvas.clipRect(x, y, x + unitConverter.ptToPx(widthPt), y + unitConverter.ptToPx(heightPt))
        canvas.nativeCanvas.translate(x, y)
        measured.draw(canvas.nativeCanvas)
        canvas.nativeCanvas.restore()
    }
}
