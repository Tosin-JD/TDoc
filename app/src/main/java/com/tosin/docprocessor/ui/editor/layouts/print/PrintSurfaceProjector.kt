package com.tosin.docprocessor.ui.editor.layouts.print

import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.SelectionGranularityPolicy
import com.tosin.docprocessor.domain.layout.SelectionRect
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.ui.editor.selection.PrintSurfaceRegistry

/**
 * TODO10C C.1/C.2 — projects a retained [PageModel]'s body text fragments
 * into [PrintSurfaceRegistry] records.
 *
 * Only `pageModel.elements` (body) are projected: header/footer *story*
 * surfaces are excluded from Phase-2 selection (TODO10C C.1.5) because they
 * are stories, not body blocks, and `RichSelectionProjection` cannot
 * represent them.
 *
 * Offset convention (verified against `PrintFragmentResolver` and
 * `TextEdits.updateParagraphFragment`):
 * - `charStart`/`charEnd` are **rendered** stream offsets; the list label is
 *   materialized once at the start of a split list paragraph.
 * - `logicalStart = charStart - labelOffset` (clamped ≥ 0),
 *   `logicalEnd = charEnd - labelOffset`; non-paragraph elements
 *   (SectionHeader) carry `charStart == charEnd == 0` and span the whole
 *   logical text instead.
 * - `labelPrefixInLayout` is the label length inside *this fragment's*
 *   `StaticLayout` text (non-zero only at rendered offset 0 of a list
 *   paragraph); it is the inverse mapping used by hit-testing and by
 *   highlight rect projection.
 */
object PrintSurfaceProjector {

    /** Registration arguments for one fragment (mirrors `registerFragment`). */
    data class Spec(
        val surfaceKey: String,
        val elementId: String,
        val kind: DocumentSelection.Kind,
        val contentLength: Int,
        val pageIndex: Int,
        val orderInPage: Int,
        val canvasBounds: SelectionRect,
        val logicalStart: Int,
        val logicalEnd: Int,
        val labelPrefixInLayout: Int,
        val metrics: PrintSurfaceRegistry.TextMetrics?
    )

    /**
     * All selectable text fragments of [page]'s body in `page.elements`
     * order. Fragments without a retained `StaticLayout` (empty paragraphs,
     * non-text elements) produce no spec — they have no glyphs to select.
     *
     * @param elements flat document elements (logical lookup for list labels
     *   and content length).
     * @param ptToPx `unitConverter::ptToPx` — converts pt bounds to the
     *   renderer's canvas-px space.
     * @param metricsOf extracts [PrintSurfaceRegistry.TextMetrics] from a
     *   positioned element; injectable for tests.
     */
    fun forPage(
        page: PageModel,
        elements: List<DocumentElement>,
        ptToPx: (Float) -> Float,
        metricsOf: (PositionedElement) -> PrintSurfaceRegistry.TextMetrics? =
            ::defaultMetrics
    ): List<Spec> = page.elements.mapIndexedNotNull { order, positioned ->
        val logical = elements.firstOrNull { it.id == positioned.logicalElementId }
            ?: positioned.element
        val isText = positioned.element is DocumentElement.Paragraph ||
                positioned.element is DocumentElement.SectionHeader
        if (!isText) return@mapIndexedNotNull null
        val metrics = metricsOf(positioned) ?: return@mapIndexedNotNull null
        val contentLength = SelectionGranularityPolicy.contentLength(logical)
        if (contentLength <= 0) return@mapIndexedNotNull null

        val logicalStart = PrintFragmentResolver.logicalContentStart(positioned, logical)
        if (logicalStart >= contentLength) return@mapIndexedNotNull null
        // Paragraph charEnd counts the rendered stream (label included on
        // fragment 0 of a split list); headers report 0/0 and span whole.
        val logicalEnd = PrintFragmentResolver.logicalEnd(positioned, logical)
            .coerceIn(logicalStart, contentLength)
        if (logicalEnd <= logicalStart) return@mapIndexedNotNull null

        Spec(
            surfaceKey = surfaceKey(positioned, page.index),
            elementId = positioned.logicalElementId,
            kind = SelectionGranularityPolicy.kindOf(logical),
            contentLength = contentLength,
            pageIndex = page.index,
            orderInPage = order,
            canvasBounds = elementBoundsToPxRect(
                positioned.bounds.left,
                positioned.bounds.top,
                positioned.bounds.right,
                positioned.bounds.bottom,
                ptToPx
            ).let { rect ->
                SelectionRect(rect.left, rect.top, rect.right, rect.bottom)
            },
            logicalStart = logicalStart,
            logicalEnd = logicalEnd,
            labelPrefixInLayout = PrintFragmentResolver.labelPrefixInLayout(positioned, logical),
            metrics = metrics
        )
    }

    /**
     * Recomputed per layout pass and never persisted: repagination re-fragments,
     * so keys are derived fresh each pass (TODO10 §17.4).
     */
    fun surfaceKey(positioned: PositionedElement, pageIndex: Int): String =
        "print:${positioned.logicalElementId}#f${positioned.fragmentIndex}" +
                "@${positioned.charStart}-${positioned.charEnd}:$pageIndex"

    private fun defaultMetrics(positioned: PositionedElement): PrintSurfaceRegistry.TextMetrics? =
        (positioned.layoutResult as? LayoutResult.TextLayout)?.layout
            ?.let { PrintSurfaceRegistry.StaticLayoutMetrics(it) }
}
