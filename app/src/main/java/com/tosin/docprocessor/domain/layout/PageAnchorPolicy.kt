package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.model.layout.LayoutPageId
import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * P4-T12 / P5-T11: keeps the reader on the same *content* across a
 * repagination.
 *
 * Page indices are presentation order; they are not stable. `LayoutPageId`
 * carries the model positions a page starts at, which is stable across
 * repagination (an edit above the viewport shifts every index by one but not
 * the content). This policy anchors on that identity and falls back to
 * `PageModel.stableKey` for snapshots laid out without a rich revision.
 */
object PageAnchorPolicy {

    /**
     * Identity of a page's starting content.
     *
     * The document revision is deliberately excluded: it changes on every edit,
     * while the *page* the user is reading usually does not.
     */
    data class Anchor(
        val sectionIndex: Int,
        val blockId: String?,
        val utf16Offset: Int,
        /** Compose-key fallback, only used when no model position exists. */
        val fallbackKey: String?
    )

    /** Anchor for [page], or null when the page carries no content identity. */
    fun anchorOf(page: PageModel): Anchor? {
        val id = page.layoutPageId
        val start = id?.startPosition
        if (start != null) {
            return Anchor(
                sectionIndex = id.sectionIndex,
                blockId = start.blockId.value,
                utf16Offset = start.utf16Offset,
                fallbackKey = page.stableKey.takeIf { it.isNotBlank() }
            )
        }
        val fallback = page.stableKey.takeIf { it.isNotBlank() } ?: return null
        return Anchor(
            sectionIndex = page.sectionIndex,
            blockId = null,
            utf16Offset = 0,
            fallbackKey = fallback
        )
    }

    /**
     * Index of the page in [pages] that now holds [anchor].
     *
     * Resolution order:
     * 1. the page whose `LayoutPageId` starts at the same block/offset;
     * 2. the last page starting *before* the anchor in the same section (the
     *    anchor's content flowed into that page after a reflow);
     * 3. the same `stableKey`, for snapshots without rich page ids;
     * 4. null — the caller keeps its current index.
     */
    fun resolveIndex(pages: List<PageModel>, anchor: Anchor?): Int? {
        if (anchor == null || pages.isEmpty()) return null

        if (anchor.blockId != null) {
            val exact = pages.indexOfFirst { page ->
                val id = page.layoutPageId ?: return@indexOfFirst false
                val start = id.startPosition ?: return@indexOfFirst false
                id.sectionIndex == anchor.sectionIndex &&
                    start.blockId.value == anchor.blockId &&
                    start.utf16Offset == anchor.utf16Offset
            }
            if (exact >= 0) return exact

            // The anchored content no longer starts a page: use the page that
            // now contains it, i.e. the closest page starting before it.
            val ordered = pages.withIndex()
                .filter { (_, page) ->
                    page.layoutPageId?.sectionIndex == anchor.sectionIndex &&
                        page.layoutPageId.startPosition != null
                }
                .map { (index, page) -> index to page.layoutPageId!!.startPosition!! }
            val before = ordered.lastOrNull { (_, position) ->
                position.blockId.value == anchor.blockId &&
                    position.utf16Offset <= anchor.utf16Offset
            }
            if (before != null) return before.first
            // The whole anchored block moved pages: take its first page.
            ordered.firstOrNull { (_, position) -> position.blockId.value == anchor.blockId }
                ?.let { return it.first }
        }

        val fallback = anchor.fallbackKey
        if (fallback != null) {
            val index = pages.indexOfFirst { it.stableKey == fallback }
            if (index >= 0) return index
        }
        return null
    }

    /** Convenience: the anchor a one-based page counter should follow. */
    fun pageIdForCounter(page: PageModel): LayoutPageId? = page.layoutPageId
}
