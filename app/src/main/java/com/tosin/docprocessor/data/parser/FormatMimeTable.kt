package com.tosin.docprocessor.data.parser

import com.tosin.docprocessor.domain.model.DocumentFormat
import com.tosin.docprocessor.domain.model.MimeTypes

/**
 * Constants and lookup tables shared by format detection.
 *
 * Keeping the MIME/extension mappings here lets [DocumentFormatResolver] stay a
 * readable precedence chain while the sniffers and ZIP inspector use the same
 * part names and limits.
 */
internal object FormatMimeTable {
    private val DOCX_EXTENSIONS = setOf("docx", "docm", "dotx", "dotm")
    private val ODT_EXTENSIONS = setOf("odt")
    private val DOC_EXTENSIONS = setOf("doc")
    private val HTML_EXTENSIONS = setOf("html", "htm")
    private val TXT_EXTENSIONS = setOf("txt", "md", "markdown", "log", "csv")

    /** ODF text-document media types that OdtDocumentParser can read. */
    val ODF_TEXT_MIMETYPES = setOf(
        "application/vnd.oasis.opendocument.text",
        "application/vnd.oasis.opendocument.text-template",
        "application/vnd.oasis.opendocument.text-web"
    )

    const val ODF_MIME_PREFIX = "application/vnd.oasis.opendocument."
    const val ODF_MIMETYPE_ENTRY = "mimetype"
    const val PDF_MAGIC = "%PDF-"

    /**
     * Real-world PDFs occasionally carry a junk prefix (BOM, whitespace, stray
     * bytes) before the `%PDF-` header, so detection scans a bounded window
     * rather than requiring the magic at offset zero.
     */
    const val PDF_SCAN_LENGTH = 1024
    const val DOCX_MAIN_PART = "word/document.xml"
    const val OOXML_CONTENT_TYPES = "[Content_Types].xml"
    const val ODF_CONTENT_PART = "content.xml"
    const val ODF_STYLES_PART = "styles.xml"
    const val ODF_MANIFEST_PART = "META-INF/manifest.xml"

    /** Upper bound for reading the `mimetype` entry; the spec caps it far below this. */
    const val MIMETYPE_MAX_BYTES = 1024
    const val HTML_SNIFF_LENGTH = 512
    val HTML_SIGNATURE_PREFIXES = listOf("<!doctype html", "<html", "<head", "<body")

    /** Maps a provider-reported MIME type to a supported format, if recognised. */
    fun formatForMime(mime: String?): DocumentFormat? {
        val normalized = mime?.substringBefore(';')?.trim()?.lowercase()
        return when (normalized) {
            MimeTypes.DOCX.lowercase(), MimeTypes.DOCM.lowercase(),
            MimeTypes.DOTX.lowercase(), MimeTypes.DOTM.lowercase(),
            "application/vnd.openxmlformats-officedocument.wordprocessingml.template.main+xml"
                -> DocumentFormat.DOCX
            MimeTypes.ODT.lowercase() -> DocumentFormat.ODT
            MimeTypes.DOC.lowercase(), "application/x-msword", "application/vnd.ms-word" -> DocumentFormat.DOC
            MimeTypes.PDF.lowercase(), "application/x-pdf", "application/acrobat" -> DocumentFormat.PDF
            MimeTypes.RTF.lowercase(), "text/rtf", "application/x-rtf", "text/richtext" ->
                DocumentFormat.RTF
            MimeTypes.HTML.lowercase(), "application/xhtml+xml" -> DocumentFormat.HTML
            // Any other text/* payload (plain text, markdown, csv, calendar, …)
            // opens as TXT; the decoder decides whether the bytes are really text.
            else -> if (normalized?.startsWith("text/") == true) {
                DocumentFormat.TXT
            } else {
                null
            }
        }
    }

    /** Maps a display-name extension to a supported format, if recognised. */
    fun formatForExtension(extension: String): DocumentFormat? = when (extension.lowercase()) {
        in DOCX_EXTENSIONS -> DocumentFormat.DOCX
        in ODT_EXTENSIONS -> DocumentFormat.ODT
        in DOC_EXTENSIONS -> DocumentFormat.DOC
        "pdf" -> DocumentFormat.PDF
        "rtf" -> DocumentFormat.RTF
        in HTML_EXTENSIONS -> DocumentFormat.HTML
        in TXT_EXTENSIONS -> DocumentFormat.TXT
        else -> null
    }
}
