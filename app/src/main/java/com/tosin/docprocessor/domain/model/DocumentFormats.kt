package com.tosin.docprocessor.domain.model

/**
 * Single source of truth for "can this app open this file?" Used by recents
 * filtering, pickers and format resolution fallbacks. Extend here as new
 * formats land (WF-A3 binary .doc is already covered via [MimeTypes.DOC]).
 */
object DocumentFormats {

    private val SUPPORTED_MIMES = setOf(
        MimeTypes.DOCX,
        MimeTypes.DOCM,
        MimeTypes.DOTX,
        MimeTypes.DOTM,
        MimeTypes.ODT,
        MimeTypes.DOC,
        MimeTypes.PLAIN_TEXT,
        MimeTypes.MARKDOWN,
        MimeTypes.PDF,
        MimeTypes.RTF,
        MimeTypes.HTML,
        "application/xhtml+xml"
    ).map { it.lowercase() }.toSet()

    private val SUPPORTED_EXTENSIONS = setOf(
        "docx", "docm", "dotx", "dotm", "odt", "doc", "txt", "md", "markdown",
        "log", "csv", "pdf", "rtf", "html", "htm"
    )

    /**
     * True when [mimeType] is a supported document MIME or [fileName]'s
     * extension is a supported document extension. Providers frequently report
     * `application/octet-stream` or null, so the extension check matters.
     */
    fun isSupportedDocument(mimeType: String?, fileName: String): Boolean {
        val mime = mimeType?.substringBefore(';')?.trim()?.lowercase()
        if (mime != null && mime in SUPPORTED_MIMES) return true
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in SUPPORTED_EXTENSIONS
    }
}
