package com.tosin.docprocessor.domain.model

/**
 * A bundled document template shipped in app assets (WF-A11). Templates are
 * real `.docx`/`.odt` packages copied byte-for-byte to a user-chosen URI —
 * unlike [com.tosin.docprocessor.data.writer.common.DocumentTemplateFactory]
 * blanks, which are generated programmatically.
 *
 * @param id unique catalog id (also used to carry the selection through
 *           process death as `pendingTemplateId`)
 * @param assetPath path inside `assets/`, e.g. `"templates/letter.docx"`
 * @param thumbnailAssetPath optional preview image inside `assets/` shown in
 *           the template gallery (WF-A12); null/blank → placeholder icon
 */
data class DocumentTemplate(
    val id: String,
    val name: String,
    val description: String = "",
    val category: String = "",
    val mimeType: String,
    val assetPath: String,
    val suggestedFileName: String = "",
    val thumbnailAssetPath: String? = null
) {
    /** Uppercase format badge for the picker ("DOCX"/"ODT"). */
    val formatLabel: String
        get() = when (mimeType) {
            MimeTypes.ODT -> "ODT"
            else -> "DOCX"
        }
}
