package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.style.PageNumberAlignment
import com.tosin.docprocessor.domain.document.model.style.PageNumberLocation
import com.tosin.docprocessor.domain.document.model.style.PageNumberPlacement
import com.tosin.docprocessor.domain.model.layout.LayoutRect
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind

/**
 * Resolves an authored [PageNumberPlacement] into concrete band + horizontal
 * geometry for one page (WF-K9). Pure Kotlin; consumes [LayoutRect] values in
 * points and returns offsets in points.
 */
object PageNumberPlacementPolicy {

    data class ResolvedPlacement(
        val kind: HeaderFooterKind,
        /** Effective alignment after INSIDE/OUTSIDE parity resolution. */
        val effectiveAlignment: PageNumberAlignment,
        /** Left offset of the field's alignment column within the page. */
        val xOffsetPt: Float,
        /** Width available to the field. */
        val widthPt: Float,
        val rect: LayoutRect
    )

    /**
     * @param placement authored placement; null → footer/center fallback that
     *        matches historical behaviour
     * @param logicalPageNumber authored page number (parity decides INSIDE/OUTSIDE)
     * @param isRtl document direction; swaps INSIDE/OUTSIDE edges
     * @param headerRect / footerRect page band rectangles in points
     * @param gutterPt binding-edge gutter width in points
     */
    fun resolve(
        placement: PageNumberPlacement?,
        logicalPageNumber: Int,
        isRtl: Boolean,
        headerRect: LayoutRect,
        footerRect: LayoutRect,
        gutterPt: Float = 0f
    ): ResolvedPlacement {
        val effective = placement ?: PageNumberPlacement(
            location = PageNumberLocation.FOOTER,
            alignment = PageNumberAlignment.CENTER
        )
        val rect = when (effective.location) {
            PageNumberLocation.HEADER -> headerRect
            PageNumberLocation.FOOTER -> footerRect
        }
        val kind = when (effective.location) {
            PageNumberLocation.HEADER -> HeaderFooterKind.HEADER
            PageNumberLocation.FOOTER -> HeaderFooterKind.FOOTER
        }
        val isOdd = logicalPageNumber % 2 != 0
        val resolved = when (effective.alignment) {
            PageNumberAlignment.LEFT, PageNumberAlignment.CENTER,
            PageNumberAlignment.RIGHT -> effective.alignment

            PageNumberAlignment.INSIDE -> when {
                isRtl -> if (isOdd) PageNumberAlignment.RIGHT else PageNumberAlignment.LEFT
                else -> if (isOdd) PageNumberAlignment.LEFT else PageNumberAlignment.RIGHT
            }

            PageNumberAlignment.OUTSIDE -> when {
                isRtl -> if (isOdd) PageNumberAlignment.LEFT else PageNumberAlignment.RIGHT
                else -> if (isOdd) PageNumberAlignment.RIGHT else PageNumberAlignment.LEFT
            }
        }
        // Gutter inset applies only to parity-dependent placements that
        // resolved onto the binding edge (LEFT for LTR, RIGHT for RTL).
        val bindingEdgeIsLeft = !isRtl
        val parityDependent = effective.alignment == PageNumberAlignment.INSIDE ||
                effective.alignment == PageNumberAlignment.OUTSIDE
        val onBindingEdge = (resolved == PageNumberAlignment.LEFT && bindingEdgeIsLeft) ||
                (resolved == PageNumberAlignment.RIGHT && !bindingEdgeIsLeft)
        val gutterInset = if (parityDependent && onBindingEdge) gutterPt.coerceAtLeast(0f) else 0f
        val (xOffset, width) = when (resolved) {
            PageNumberAlignment.LEFT -> rect.left + gutterInset to rect.width() - gutterInset
            PageNumberAlignment.RIGHT -> rect.left to rect.width() - gutterInset
            PageNumberAlignment.CENTER -> rect.left to rect.width()
            else -> rect.left to rect.width()
        }
        return ResolvedPlacement(
            kind = kind,
            effectiveAlignment = resolved,
            xOffsetPt = xOffset,
            widthPt = width,
            rect = rect
        )
    }
}
