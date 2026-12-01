package com.tosin.docprocessor.data.templates

import com.tosin.docprocessor.data.parser.DocumentFormatResolver
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream

/**
 * Instantiates a bundled template at a user-chosen SAF URI by copying the
 * asset bytes verbatim — the template package already is a complete, valid
 * document, so no parsing or rewriting is involved.
 */
object TemplatePackageCopier {

    /** Bundled assets are ours and small; this only guards against a bad manifest. */
    private const val MAX_TEMPLATE_BYTES = 8L * 1024 * 1024

    private const val DOCX_MAIN_PART = "word/document.xml"
    private const val ODF_CONTENT_PART = "content.xml"
    private const val ODF_MANIFEST_PART = "meta-inf/manifest.xml"

    /**
     * @param openOutput opens the destination stream; the caller binds the SAF
     *        URI (kept out of this signature so the copy stays unit-testable
     *        without `android.net.Uri`).
     */
    suspend fun copyToUri(
        template: DocumentTemplate,
        readAsset: (String) -> ByteArray,
        openOutput: () -> OutputStream?
    ) {
        withContext(Dispatchers.IO) {
            val bytes = readAsset(template.assetPath)
            validate(template, bytes)
            openOutput()?.use { it.write(bytes) }
                ?: throw IllegalStateException("Could not open output stream for template: ${template.id}")
        }
    }

    /**
     * Sanity-checks that [bytes] really is the package [template] claims to be,
     * so a corrupt or swapped asset fails before touching the user's file.
     */
    fun validate(template: DocumentTemplate, bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "Template asset is empty: ${template.assetPath}" }
        require(bytes.size <= MAX_TEMPLATE_BYTES) {
            "Template asset is too large (${bytes.size} bytes): ${template.assetPath}"
        }
        val magic = bytes.copyOfRange(0, minOf(bytes.size, 1024))
        require(DocumentFormatResolver.isZipPackage(magic)) {
            "Template asset is not an Office package: ${template.assetPath}"
        }
        val entries = DocumentFormatResolver.sniffZipEntries(bytes).map { it.lowercase() }.toSet()
        when (template.mimeType) {
            MimeTypes.DOCX -> require(DOCX_MAIN_PART in entries) {
                "Template asset does not look like a DOCX package: ${template.assetPath}"
            }
            MimeTypes.ODT -> require(
                ODF_CONTENT_PART in entries && ODF_MANIFEST_PART in entries
            ) {
                "Template asset does not look like an ODT package: ${template.assetPath}"
            }
            else -> throw IllegalArgumentException(
                "Unsupported template MIME type '${template.mimeType}' for ${template.id}"
            )
        }
    }
}
