package com.tosin.docprocessor.data.writer

import com.tosin.docprocessor.domain.export.ExportFormatCapabilityPolicy
import com.tosin.docprocessor.domain.model.MimeTypes

/**
 * Variant formats (.docm, .dotx, .dotm) are import-only distinctions; output is
 * always the base transitional package — macros and template semantics never
 * leak into saved files.
 */
object DocumentOutputFormatResolver {
    fun resolve(fileName: String, providerMimeType: String?): String {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        val normalizedMimeType = providerMimeType?.substringBefore(';')?.trim()?.lowercase()
        when (extension) {
            "docx", "docm", "dotx", "dotm" -> return MimeTypes.DOCX
            "odt" -> return MimeTypes.ODT
            "rtf" -> return MimeTypes.RTF
            "html", "htm" -> return MimeTypes.HTML
            "pdf" -> throw IllegalArgumentException(PDF_UNAVAILABLE_MESSAGE)
        }
        when (normalizedMimeType) {
            MimeTypes.DOCX.lowercase(), MimeTypes.ODT.lowercase() -> return normalizedMimeType
            MimeTypes.RTF.lowercase(), "text/rtf", "application/x-rtf" -> return MimeTypes.RTF
            MimeTypes.HTML.lowercase(), "application/xhtml+xml" -> return MimeTypes.HTML
            MimeTypes.PDF.lowercase() -> throw IllegalArgumentException(PDF_UNAVAILABLE_MESSAGE)
            // OOXML variants (.docm/.dotx/.dotm) save as transitional DOCX.
            MimeTypes.DOCM.lowercase(), MimeTypes.DOTX.lowercase(),
            MimeTypes.DOTM.lowercase() -> return MimeTypes.DOCX
        }
        // Known-but-unavailable formats (XPS, EPUB, PDF/A, tagged PDF, …) fail
        // with the capability policy's reason instead of a generic message.
        ExportFormatCapabilityPolicy.unavailableReason(extension)?.let {
            throw IllegalArgumentException(it)
        }
        ExportFormatCapabilityPolicy.unavailableReason(normalizedMimeType.orEmpty())?.let {
            throw IllegalArgumentException(it)
        }
        if (normalizedMimeType?.startsWith("text/") == true) return normalizedMimeType
        if (extension == "txt") return "text/plain"
        throw IllegalArgumentException(
            "Cannot save unsupported document format: ${fileName.ifBlank { providerMimeType.orEmpty() }}"
        )
    }

    private const val PDF_UNAVAILABLE_MESSAGE =
        "Cannot save as PDF here: use “Export as PDF” from the document menu " +
                "to write a PDF file."
}
