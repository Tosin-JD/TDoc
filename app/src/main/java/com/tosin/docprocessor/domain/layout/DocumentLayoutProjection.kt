package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * Builds a rich, layout-authoritative [DocumentLayoutSnapshot] from the live
 * pagination result (P4-T12 / P5-T11).
 *
 * Each [DocumentElement]-backed page fragment is translated into a
 * [DocumentLayoutFragment] whose endpoints are authoritative
 * [DocumentPosition]s, so hit-testing, caret placement and cross-page
 * selection no longer depend on flat element indices or page index.
 */
object DocumentLayoutProjection {

    fun snapshot(
        document: ParsedDocument,
        pages: List<PageModel>,
        revision: DocumentRevision,
        widthKey: Int,
        fontScaleKey: Int
    ): DocumentLayoutSnapshot = DocumentLayoutSnapshot(
        revision = LayoutRevision(revision, widthKey, fontScaleKey),
        fragments = fragments(document, pages)
    )

    fun fragments(
        document: ParsedDocument,
        pages: List<PageModel>
    ): List<DocumentLayoutFragment> = buildList {
        pages.forEach { page ->
            page.elements.forEach { positioned ->
                val blockId = positioned.logicalElementId
                    .ifBlank { positioned.elementId }
                    .takeIf { it.isNotBlank() }
                    ?: return@forEach
                if (positioned.element is DocumentElement.Section) return@forEach
                if (positioned.element is DocumentElement.Metadata) return@forEach
                val stableId = StableNodeId(blockId)
                val start = positioned.charStart.coerceAtLeast(0)
                val end = positioned.charEnd.coerceAtLeast(start)
                add(
                    DocumentLayoutFragment(
                        pageIndex = page.index,
                        blockId = blockId,
                        modelStart = DocumentPosition(stableId, utf16Offset = start),
                        modelEnd = DocumentPosition(stableId, utf16Offset = end),
                        bounds = SelectionRect(
                            left = positioned.bounds.left,
                            top = positioned.bounds.top,
                            right = positioned.bounds.right,
                            bottom = positioned.bounds.bottom
                        )
                    )
                )
            }
        }
    }
}
