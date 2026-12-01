package com.tosin.docprocessor.domain.model

import com.tosin.docprocessor.domain.document.ParseDiagnostic

/**
 * Snapshot of a document passed between parsing, pagination and rendering.
 *
 * [content] is typed as the immutable [DocumentBlock] model from TODO2 Phase 1.
 * [elements] is the parser/writer-facing view used by code that needs the
 * concrete [DocumentElement] hierarchy; every block currently produced by the
 * app is a [DocumentElement], so the view is lossless.
 */
data class DocumentData(
    val id: String = "",
    val filename: String = "",
    val content: List<DocumentBlock> = emptyList(),
    val format: String = "", // "docx", "odt", etc.
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
    /**
     * Non-fatal parse diagnostics (e.g. rich-parser fallback warnings) so the
     * UI can surface fidelity loss on paths that only carry [DocumentData].
     */
    val diagnostics: List<ParseDiagnostic> = emptyList()
) {
    val elements: List<DocumentElement>
        get() = content.map { it as DocumentElement }
}
