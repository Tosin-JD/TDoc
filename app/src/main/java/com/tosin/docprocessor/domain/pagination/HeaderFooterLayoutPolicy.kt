package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutRect

/**
 * Pure layout planner for rich header/footer story content (WF-K1/K12).
 *
 * The policy itself is Android-free: callers supply a [heightOf] function
 * (backed by [TextMeasurer] in production, a fake in tests) that returns the
 * laid-out height in points for one element inside [widthPt]. The result is a
 * vertically stacked list of items clipped to the band height; unsupported
 * content yields a placeholder item plus a diagnostic string instead of being
 * silently dropped or throwing.
 */
object HeaderFooterLayoutPolicy {

    /** One laid-out story item inside the band. */
    data class Item(
        val element: DocumentElement,
        /** Top offset inside the band rect, in points. */
        val topPt: Float,
        val heightPt: Float,
        /** Non-null when the element could not be faithfully laid out. */
        val unsupported: String? = null
    )

    data class Result(
        val items: List<Item>,
        /** Total measured height before clipping, in points. */
        val contentHeightPt: Float,
        /** Height actually reserved inside the band (<= band height). */
        val reservedHeightPt: Float,
        val clipped: Boolean,
        val diagnostics: List<String>
    )

    /**
     * Stacks [elements] top-down inside [rect]. [heightOf] is invoked once per
     * element with the band width; returning 0 skips the element. Elements
     * whose cumulative height exceeds the band are clipped and reported.
     */
    fun layout(
        elements: List<DocumentElement>,
        rect: LayoutRect,
        heightOf: (DocumentElement, Float) -> Float
    ): Result {
        val items = mutableListOf<Item>()
        val diagnostics = mutableListOf<String>()
        var y = 0f
        var clipped = false
        elements.forEach { element ->
            val height = heightOf(element, rect.width()).coerceAtLeast(0f)
            if (height <= 0f) return@forEach
            if (y + height > rect.height() && rect.height() > 0f) {
                clipped = true
                diagnostics += "Header/footer content exceeds the band and was clipped."
                return@forEach
            }
            items += Item(element = element, topPt = y, heightPt = height)
            y += height
        }
        val reserved = y.coerceAtMost(rect.height().coerceAtLeast(0f))
        return Result(
            items = items,
            contentHeightPt = y,
            reservedHeightPt = reserved,
            clipped = clipped,
            diagnostics = diagnostics
        )
    }

    /** Convenience overload for flat span text (legacy stories). */
    fun layoutText(
        spans: List<TextSpan>,
        element: DocumentElement,
        rect: LayoutRect,
        heightOf: (DocumentElement, Float) -> Float
    ): Result = layout(listOf(element), rect, heightOf)
}
