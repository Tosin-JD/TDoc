package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.model.MimeTypes

/**
 * Pure naming/MIME rules for "Make a copy" (WF-A22). Byte-level copy preserves
 * package parts exactly, so the destination MIME only needs to describe the
 * same payload — never a re-encode target.
 */
object CopyDocumentPolicy {

    /** Suggested display name for the copy: "Copy of report.docx". */
    fun suggestCopyName(fileName: String): String {
        val base = fileName.ifBlank { "document" }
        return "Copy of $base"
    }

    /**
     * MIME to request from `CreateDocument`. Prefers the source document's own
     * MIME so providers keep the right type filter; falls back to the file
     * extension, then a wildcard when nothing is known.
     */
    fun resolveCopyMime(sourceMimeType: String?, fileName: String): String {
        sourceMimeType?.substringBefore(';')?.trim()
            ?.takeIf { it.isNotEmpty() && it != "application/octet-stream" && it != "*/*" }
            ?.let { return it }
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return MimeTypes.fromExtension(ext) ?: "*/*"
    }
}
