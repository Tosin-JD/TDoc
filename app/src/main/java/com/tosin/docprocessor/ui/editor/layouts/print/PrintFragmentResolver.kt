package com.tosin.docprocessor.ui.editor.layouts.print

import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PositionedElement

/**
 * Fragment addressing for print-layout editing (TODO10A).
 *
 * A paragraph split across pages produces one [PositionedElement] per
 * fragment; every fragment shares the logical element's `id`, so
 * `elementId`-only lookups always resolve to the first fragment in page
 * order. These helpers disambiguate fragments by their rendered
 * `[charStart, charEnd)` stream and convert between the three offset
 * spaces used by print editing:
 *
 * - **Rendered stream** — `charStart`/`charEnd` index the concatenation of
 *   all fragment span texts, which materializes the list label once at the
 *   start of a split list paragraph.
 * - **Layout/field text** — the [android.text.StaticLayout] and
 *   `TextFieldValue` text of one fragment; identical strings, local offsets.
 * - **Logical (document) offsets** — offsets into the logical element's
 *   master spans (`DocumentSelection`, `pendingFocus*`), which never
 *   contain the label.
 *
 * Keys are computed per layout pass and never persisted: repagination may
 * re-fragment, so resolution always re-derives from the current
 * [PositionedElement]s.
 */
internal object PrintFragmentResolver {

    /**
     * Stable key identifying one positioned fragment within a single layout
     * pass. Unique per `(logicalElementId, fragmentIndex, charStart, charEnd)`
     * tuple; safe as a `remember`/`LaunchedEffect` key because a re-fragment
     * changes at least one component.
     */
    fun key(positioned: PositionedElement): String =
        "${positioned.logicalElementId}#f${positioned.fragmentIndex}" +
                "@${positioned.charStart}-${positioned.charEnd}"

    /**
     * Length of the list label materialized into [positioned]'s own span
     * stream — non-zero only for fragments of a *split* list paragraph
     * (their `listLabel` was cleared and the label lives inside `spans`).
     * This is the `labelOffset` convention used by
     * `TextEdits.updateParagraphFragment` and the editor mount block.
     */
    fun labelOffset(positioned: PositionedElement, logical: DocumentElement?): Int {
        val fragment = positioned.element as? DocumentElement.Paragraph ?: return 0
        val master = logical as? DocumentElement.Paragraph ?: return 0
        return if (fragment.listLabel == null && master.listLabel != null) {
            "${master.listLabel} ".length
        } else {
            0
        }
    }

    /**
     * Length of the list-label prefix present at the start of [positioned]'s
     * layout/field text. Unlike [labelOffset] this is also non-zero for an
     * *unsplit* list paragraph (its `renderSpans()` prepends the label to the
     * `StaticLayout` even though the field shows the marker separately) and
     * zero for continuation fragments, which start mid-stream.
     */
    fun labelPrefixInLayout(positioned: PositionedElement, logical: DocumentElement?): Int {
        val master = logical as? DocumentElement.Paragraph ?: return 0
        return if (positioned.charStart == 0 && master.listLabel != null) {
            "${master.listLabel} ".length
        } else {
            0
        }
    }

    /**
     * Logical (master-span) offset at which [positioned]'s content begins —
     * `charStart` converted out of rendered coordinates and clamped to the
     * content region (fragment 0 of a split list paragraph reports `-label`
     * unclamped in the raw formula; the label itself has no master offset).
     */
    fun logicalContentStart(positioned: PositionedElement, logical: DocumentElement?): Int =
        (positioned.charStart - labelOffset(positioned, logical)).coerceAtLeast(0)

    /**
     * Logical (master-span) offset at which [positioned]'s content ends —
     * exclusive. Paragraphs derive it from the rendered `charEnd` stream
     * (label materialized on fragment 0 is subtracted via [labelOffset]);
     * non-paragraph elements report `charStart == charEnd == 0` and span the
     * whole logical text. Always ≥ [logicalContentStart].
     */
    fun logicalEnd(positioned: PositionedElement, logical: DocumentElement?): Int {
        val start = logicalContentStart(positioned, logical)
        val end = when (positioned.element) {
            is DocumentElement.Paragraph ->
                positioned.charEnd - labelOffset(positioned, logical)

            is DocumentElement.SectionHeader ->
                (logical as? DocumentElement.SectionHeader)?.text?.length
                    ?: (positioned.element as DocumentElement.SectionHeader).text.length

            else -> start
        }
        return end.coerceAtLeast(start)
    }

    /**
     * Converts an offset inside [positioned]'s layout text (the
     * `StaticLayout`/`TextFieldValue` coordinate space reported by
     * `PrintSelectionEngine.hitTest`) into a logical document offset.
     * Offsets landing inside the materialized label clamp to the fragment's
     * content start.
     */
    fun layoutOffsetToDocument(
        positioned: PositionedElement,
        logical: DocumentElement?,
        layoutOffset: Int
    ): Int {
        val contentOffset = (layoutOffset - labelPrefixInLayout(positioned, logical))
            .coerceAtLeast(0)
        return logicalContentStart(positioned, logical) + contentOffset
    }

    /**
     * Picks the fragment of [logical] whose logical `[start, end)` range
     * contains [activeOffset]. A boundary offset belongs to the later
     * fragment, except at the very end of the last fragment. With no offset
     * the first fragment wins; with no match the first candidate is returned
     * as a defensive fallback (unreachable for valid offsets).
     */
    fun resolve(
        candidates: List<PositionedElement>,
        activeOffset: Int?,
        logical: DocumentElement?
    ): PositionedElement? {
        if (candidates.isEmpty()) return null
        if (activeOffset == null) {
            return candidates.firstOrNull { it.fragmentIndex == 0 }
                ?: candidates.first()
        }
        val lastIndex = candidates.lastIndex
        for (index in candidates.indices) {
            val positioned = candidates[index]
            val start = logicalContentStart(positioned, logical)
            val end = positioned.charEnd - labelOffset(positioned, logical)
            val isLast = index == lastIndex
            if (activeOffset >= start &&
                (activeOffset < end || (activeOffset == end && isLast))
            ) {
                return positioned
            }
        }
        return candidates.firstOrNull()
    }
}
