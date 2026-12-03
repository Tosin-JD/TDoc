package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange

/**
 * Pure-Kotlin layout fragment backed by authoritative [DocumentPosition] endpoints.
 * Independent of flat `DocumentElement`s or Compose field lifecycles.
 */
data class DocumentLayoutFragment(
    val pageIndex: Int,
    val blockId: String,
    val modelStart: DocumentPosition,
    val modelEnd: DocumentPosition,
    val bounds: SelectionRect
) {
    val modelRange: DocumentRange
        get() = DocumentRange(modelStart, modelEnd).normalized()

    /**
     * Page-independent fragment identity: the same logical fragment keeps this
     * key across repagination and page movement (P4-T12).
     */
    val stableKey: String
        get() = "$blockId:${modelStart.utf16Offset}-${modelEnd.utf16Offset}"

    fun toLayoutFragment(): LayoutFragment = LayoutFragment(
        pageIndex = pageIndex,
        blockId = blockId,
        charStart = modelStart.utf16Offset,
        charEnd = modelEnd.utf16Offset,
        bounds = bounds,
        modelStart = modelStart,
        modelEnd = modelEnd
    )

    fun contains(position: DocumentPosition): Boolean {
        if (modelStart.blockId != modelEnd.blockId || position.blockId != modelStart.blockId) {
            return false
        }
        val range = modelRange
        val point = DocumentRange(position, position)
        return DocumentRange.compare(range.anchor, point.anchor) <= 0 &&
                DocumentRange.compare(point.focus, range.focus) <= 0
    }
}
