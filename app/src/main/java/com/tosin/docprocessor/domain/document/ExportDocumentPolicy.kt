package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.model.MimeTypes

/**
 * Writable output targets shared by Export (WF-A24) and Save As (WF-A26).
 * [mimeType] is what `DocumentsContract.createDocument`/writers expect;
 * [extension] is appended to suggested names when missing.
 */
enum class DocumentOutputTarget(
    val mimeType: String,
    val extension: String,
    val label: String
) {
    DOCX(MimeTypes.DOCX, "docx", "Word document (.docx)"),
    ODT(MimeTypes.ODT, "odt", "OpenDocument text (.odt)"),
    RTF(MimeTypes.RTF, "rtf", "Rich Text (.rtf)"),
    HTML(MimeTypes.HTML, "html", "Web page (.html)"),
    TXT(MimeTypes.PLAIN_TEXT, "txt", "Plain text (.txt)");

    companion object {
        /** Maps a resolved output MIME back to a target; null when unsupported. */
        fun fromMimeType(mimeType: String?): DocumentOutputTarget? {
            val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase() ?: return null
            return when {
                normalized == MimeTypes.DOCX.lowercase() ||
                    normalized == MimeTypes.DOCM.lowercase() ||
                    normalized == MimeTypes.DOTX.lowercase() ||
                    normalized == MimeTypes.DOTM.lowercase() -> DOCX
                normalized == MimeTypes.ODT.lowercase() -> ODT
                normalized == MimeTypes.RTF.lowercase() ||
                    normalized == "text/rtf" || normalized == "application/x-rtf" -> RTF
                normalized == MimeTypes.HTML.lowercase() ||
                    normalized == "application/xhtml+xml" -> HTML
                normalized.startsWith("text/") -> TXT
                else -> null
            }
        }
    }
}

/**
 * Pure rules for exporting/copying a document to a chosen folder (WF-A24).
 */
object ExportDocumentPolicy {

    /** Export choices shown in the format sheet; [SAME_FORMAT] byte-copies. */
    enum class ExportChoice(val label: String) {
        SAME_FORMAT("Same format"),
        DOCX("Word document (.docx)"),
        ODT("OpenDocument text (.odt)"),
        RTF("Rich Text (.rtf)"),
        HTML("Web page (.html)"),
        TXT("Plain text (.txt)");

        fun toTarget(): DocumentOutputTarget? = when (this) {
            SAME_FORMAT -> null
            DOCX -> DocumentOutputTarget.DOCX
            ODT -> DocumentOutputTarget.ODT
            RTF -> DocumentOutputTarget.RTF
            HTML -> DocumentOutputTarget.HTML
            TXT -> DocumentOutputTarget.TXT
        }
    }

    /**
     * True when the export can stream bytes verbatim: only the "same format"
     * choice qualifies — every explicit target re-encodes through a writer.
     */
    fun shouldByteCopy(choice: ExportChoice): Boolean = choice == ExportChoice.SAME_FORMAT

    /** Suggested destination name: keeps the base name, swaps/ensures extension. */
    fun suggestExportName(fileName: String, target: DocumentOutputTarget?): String {
        val base = fileName.substringBeforeLast('.', fileName).ifBlank { "document" }
        val extension = target?.extension
            ?: fileName.substringAfterLast('.', "").ifBlank { "docx" }
        return "$base.$extension"
    }
}
