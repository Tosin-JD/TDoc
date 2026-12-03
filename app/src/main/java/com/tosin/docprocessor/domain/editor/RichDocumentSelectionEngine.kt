package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.DocumentRange
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal

class RichDocumentSelectionEngine {
    fun normalize(document: ParsedDocument, range: DocumentRange): DocumentRange? {
        val anchor = normalizePosition(document, range.anchor) ?: return null
        val focus = normalizePosition(document, range.focus) ?: return null
        return DocumentRange(anchor, focus).normalized()
    }

    fun collapsed(document: ParsedDocument, position: DocumentPosition): DocumentRange? =
        normalizePosition(document, position)?.let { DocumentRange(it, it) }

    fun remap(
        document: ParsedDocument,
        range: DocumentRange?,
        preferredRevision: Long
    ): DocumentRange? {
        if (range == null) return null
        return normalize(document, range)
    }

    private fun normalizePosition(
        document: ParsedDocument,
        position: DocumentPosition
    ): DocumentPosition? {
        val location = RichDocumentTraversal.find(document, position.blockId) ?: return null
        val length = RichDocumentTraversal.textLength(location.block)
        if (position.utf16Offset !in 0..length) return null
        return DocumentPosition(position.blockId, utf16Offset = position.utf16Offset)
    }
}
