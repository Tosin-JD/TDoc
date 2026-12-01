package com.tosin.docprocessor.domain.model.layout

import android.text.StaticLayout
import com.tosin.docprocessor.domain.model.DocumentBlock

/**
 * Pre-measured element ready for a canvas paint pass (TODO2 Phase 2).
 *
 * [PositionedElement] already carries the immutable block, its geometry and a
 * typed [LayoutResult], so it is the renderable element in the current engine.
 * The alias gives pagination/rendering the stable name from the plan without
 * duplicating the hierarchy.
 */
typealias RenderableElement = PositionedElement

/** Immutable identity used to reuse a pre-measured layout. */
data class LayoutCacheKey(
    val elementId: String,
    val styleHash: Int,
    val viewportWidthPt: Float
)

val RenderableElement.block: DocumentBlock
    get() = element

val RenderableElement.layout: StaticLayout?
    get() = (layoutResult as? LayoutResult.TextLayout)?.layout

val RenderableElement.xOffsetPt: Float get() = bounds.left
val RenderableElement.yOffsetPt: Float get() = bounds.top
val RenderableElement.widthPt: Float get() = bounds.width()
val RenderableElement.heightPt: Float get() = bounds.height()

/** Pre-measured cells of a table block, used by the canvas border pass. */
val RenderableElement.tableCells: List<TableCellLayout>
    get() = (layoutResult as? LayoutResult.TableLayout)?.layout?.rowLayouts
        ?.flatMap { it.cells }.orEmpty()

/** Content/style/width key matching the TODO2 cache-invalidation rules. */
val RenderableElement.layoutCacheKey: LayoutCacheKey
    get() = LayoutCacheKey(
        elementId = logicalElementId,
        styleHash = 31 * element.hashCode() + layoutResult.hashCode(),
        viewportWidthPt = widthPt
    )
