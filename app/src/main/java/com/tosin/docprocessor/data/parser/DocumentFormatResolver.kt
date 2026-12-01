package com.tosin.docprocessor.data.parser

import com.tosin.docprocessor.data.parser.doc.CfbReader
import com.tosin.docprocessor.domain.model.DocumentFormat
import com.tosin.docprocessor.domain.model.MimeTypes

/**
 * Resolves the real format of an opened document from the signals a SAF provider
 * gives us: reported MIME type, display-name extension, ZIP magic bytes, and
 * (optionally) the entry names and `mimetype` payload inside the package.
 *
 * Both DOCX and ODT are ZIP containers, so MIME/extension alone cannot be trusted
 * (providers frequently report `application/octet-stream` or `null`). For ODF
 * packages the `mimetype` entry's *value* is authoritative: it distinguishes text
 * documents from other ODF types (spreadsheets, presentations, …) that share the
 * container format.
 */
object DocumentFormatResolver {

    /**
     * @param fileName display name or last path segment; may be blank
     * @param reportedMime `ContentResolver.getType(uri)` result; may be null/blank
     * @param magic leading bytes of the file (at least 4 bytes when non-empty)
     * @param zipEntries entry names inside the package, or null when [magic] is not
     *        a ZIP or the caller chose not to scan it
     * @param odfMimetype content of the package's `mimetype` entry, or null when
     *        absent/unreadable; see [sniffMimetypeValue]
     */
    fun resolve(
        fileName: String,
        reportedMime: String?,
        magic: ByteArray,
        zipEntries: Set<String>? = null,
        odfMimetype: String? = null
    ): DocumentFormat {
        val isZip = FormatSignatures.isZipPackage(magic)

        // Package contents are the strongest signal when available.
        if (isZip && zipEntries != null) {
            val mimetype = odfMimetype?.trim()?.lowercase()
            when {
                mimetype != null && mimetype in FormatMimeTable.ODF_TEXT_MIMETYPES ->
                    return DocumentFormat.ODT
                mimetype != null && mimetype.startsWith(FormatMimeTable.ODF_MIME_PREFIX) ->
                    return DocumentFormat.ODF_OTHER
            }
            // ODF packages without a usable mimetype entry still carry a
            // distinctive part layout; some producers omit or mangle the entry.
            if (FormatSignatures.hasOdfStructure(zipEntries)) return DocumentFormat.ODT
            if (zipEntries.any {
                    it.equals(FormatMimeTable.DOCX_MAIN_PART, ignoreCase = true) ||
                        it.equals(FormatMimeTable.OOXML_CONTENT_TYPES, ignoreCase = true)
                }) {
                return DocumentFormat.DOCX
            }
        }

        // OLE2/CFB magic is authoritative for legacy binary documents: it wins
        // over misleading extensions or MIME types. Non-DOC CFB files (XLS,
        // PPT, …) also land here; the DOC parser rejects them with a clear
        // diagnostic when the WordDocument stream is absent.
        if (CfbReader.isCfb(magic)) return DocumentFormat.DOC

        // PDF magic is authoritative and wins over misleading names/MIME types.
        // ZIP packages never reach this point with PDF content (a `.pdf` that is
        // really a DOCX was already classified from its package entries above).
        if (!isZip && FormatSignatures.isPdfPackage(magic)) return DocumentFormat.PDF

        // RTF is a text format with a `{"\rtf` signature. The signature wins over
        // misleading extensions/MIME types: a `.txt` (or anything else) whose
        // bytes start with `{"\rtf` is almost certainly a mislabeled RTF file.
        if (!isZip && FormatSignatures.isRtfPackage(magic)) return DocumentFormat.RTF

        // HTML is a text format with an unambiguous leading signature
        // (`<!doctype html`, `<html`, `<head`, `<body`). Like the RTF rule, the
        // signature wins over misleading extensions/MIME types: a `.txt` (or
        // extensionless/octet-stream) file starting with an HTML document
        // prolog is almost certainly a mislabeled HTML file.
        if (!isZip && FormatSignatures.isHtmlPackage(magic)) return DocumentFormat.HTML

        val byMime = FormatMimeTable.formatForMime(reportedMime)
        val byExtension = FormatMimeTable.formatForExtension(fileName.substringAfterLast('.', ""))

        // An office document claimed by MIME or extension must actually be a ZIP
        // package; anything else (including empty files) is corrupt or renamed.
        // RTF claims are exempt: the format is plain text, not a container.
        // A claimed PDF without `%PDF-` magic is likewise corrupt — unless the
        // bytes are a ZIP package, in which case the ambiguous-ZIP fallback below
        // treats it as DOCX (a renamed container, not a broken PDF).
        val claimed = byMime ?: byExtension
        // A ZIP package claiming to be RTF is a renamed container, not RTF.
        if (claimed == DocumentFormat.RTF && !isZip) return DocumentFormat.RTF
        // HTML claims are likewise exempt from the ZIP requirement: the format
        // is plain text, not a container. A ZIP claiming text/html falls
        // through to the ambiguous-ZIP DOCX fallback below.
        if (claimed == DocumentFormat.HTML) {
            return if (isZip) DocumentFormat.DOCX else DocumentFormat.HTML
        }
        // TXT is exempt from the ZIP requirement like RTF/HTML: it is not a
        // container. A ZIP package claiming text/* is a renamed container, so
        // it falls through to the ambiguous-ZIP DOCX default below.
        if (claimed == DocumentFormat.TXT) {
            return if (isZip) DocumentFormat.DOCX else DocumentFormat.TXT
        }
        if (claimed != null && claimed != DocumentFormat.PDF) {
            return if (isZip) claimed else DocumentFormat.UNSUPPORTED
        }

        // Ambiguous ZIP with no usable metadata: DOCX is the more common case and
        // its parser validates the package anyway.
        if (isZip) return DocumentFormat.DOCX

        return DocumentFormat.UNSUPPORTED
    }

    /** Canonical MIME type for [format], for dispatch into [ParserFactory]. */
    fun mimeTypeFor(format: DocumentFormat): String? = when (format) {
        DocumentFormat.DOCX -> MimeTypes.DOCX
        DocumentFormat.ODT -> MimeTypes.ODT
        DocumentFormat.DOC -> MimeTypes.DOC
        DocumentFormat.PDF -> MimeTypes.PDF
        DocumentFormat.RTF -> MimeTypes.RTF
        DocumentFormat.HTML -> MimeTypes.HTML
        DocumentFormat.TXT -> MimeTypes.PLAIN_TEXT
        DocumentFormat.ODF_OTHER, DocumentFormat.UNSUPPORTED -> null
    }

    /**
     * True when [bytes] contains the `%PDF-` header within the first
     * [FormatMimeTable.PDF_SCAN_LENGTH] bytes. Tolerates a leading BOM/whitespace/junk prefix,
     * mirroring Acrobat's detection.
     */
    fun isPdfPackage(bytes: ByteArray): Boolean = FormatSignatures.isPdfPackage(bytes)

    /**
     * True when [bytes] begins (after optional BOM/whitespace) with the RTF
     * signature `{"\rtf`. Only the leading bytes are inspected.
     */
    fun isRtfPackage(bytes: ByteArray): Boolean = FormatSignatures.isRtfPackage(bytes)

    /**
     * True when [bytes] begins (after optional BOM/whitespace, `<?xml …?>`
     * processing instructions, and comments) with an HTML document prolog:
     * `<!doctype html`, `<html`, `<head`, or `<body` (case-insensitive).
     * Only the leading bytes are inspected; charset detection is left to the
     * parser, so UTF-16 documents simply won't match here and rely on
     * extension/MIME claims instead.
     */
    fun isHtmlPackage(bytes: ByteArray): Boolean = FormatSignatures.isHtmlPackage(bytes)

    /** True when [magic] has a ZIP container signature (local, spanned or empty archive). */
    fun isZipPackage(magic: ByteArray): Boolean = FormatSignatures.isZipPackage(magic)

    /**
     * Lists entry names in a ZIP package without decompressing entry data.
     * Returns an empty set for non-ZIP or unreadable input.
     */
    fun sniffZipEntries(bytes: ByteArray): Set<String> = ZipFormatInspector.sniffZipEntries(bytes)

    /**
     * Reads the payload of the `mimetype` entry (the ODF media-type declaration).
     * Returns null for non-ZIP input, packages without the entry, or unreadable
     * archives. Only a bounded prefix is read so a hostile entry cannot stall
     * detection.
     */
    fun sniffMimetypeValue(bytes: ByteArray): String? = ZipFormatInspector.sniffMimetypeValue(bytes)
}
