package com.tosin.docprocessor.domain.model

object MimeTypes {
    const val DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    const val ODT = "application/vnd.oasis.opendocument.text"
    const val DOC = "application/msword"
    const val DOCM = "application/vnd.ms-word.document.macroEnabled.main+xml"
    const val DOTX = "application/vnd.openxmlformats-officedocument.wordprocessingml.template"
    const val DOTM = "application/vnd.ms-word.template.macroEnabled.main+xml"
    const val PLAIN_TEXT = "text/plain"
    const val MARKDOWN = "text/markdown"
    const val PDF = "application/pdf"
    const val RTF = "application/rtf"
    const val HTML = "text/html"

    /** Alternative MIME types providers report for RTF files. */
    val RTF_ALIASES: List<String> = listOf("text/rtf", "application/x-rtf", "text/richtext")

    /** Alternative MIME types treated as HTML on import. */
    val HTML_ALIASES: List<String> = listOf("application/xhtml+xml")

    /** MIME types offered by the SAF open-document picker on the Home screen. */
    val OPEN_DOCUMENT_MIME_TYPES: Array<String> =
        arrayOf(DOCX, ODT, DOC, DOCM, DOTX, DOTM, PLAIN_TEXT, MARKDOWN, PDF, RTF, HTML) +
            RTF_ALIASES.toTypedArray() + HTML_ALIASES.toTypedArray()

    fun fromExtension(extension: String): String? = when (extension.lowercase()) {
        "docx" -> DOCX
        "odt" -> ODT
        "doc" -> DOC
        "docm" -> DOCM
        "dotx" -> DOTX
        "dotm" -> DOTM
        "pdf" -> PDF
        "rtf" -> RTF
        "html", "htm" -> HTML
        "txt", "md", "markdown", "log", "csv" -> PLAIN_TEXT
        else -> null
    }
}
