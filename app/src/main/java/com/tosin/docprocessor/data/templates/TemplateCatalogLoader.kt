package com.tosin.docprocessor.data.templates

import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import org.json.JSONObject

/**
 * Pure manifest → [DocumentTemplate] mapping, split from the asset access so
 * unit tests can exercise it without a [android.content.Context].
 *
 * Entries with blank required fields, unsupported MIME types, or duplicate ids
 * are skipped; entries whose asset file is missing are filtered out so the
 * picker never offers a template that cannot be instantiated.
 */
internal class TemplateCatalogLoader(
    private val readManifest: () -> String?,
    private val assetExists: (String) -> Boolean
) {
    fun load(): List<DocumentTemplate> {
        val raw = readManifest() ?: return emptyList()
        val array = runCatching {
            JSONObject(raw).optJSONArray("templates")
        }.getOrNull() ?: return emptyList()

        val seenIds = mutableSetOf<String>()
        return (0 until array.length()).mapNotNull { index ->
            val entry = array.optJSONObject(index) ?: return@mapNotNull null
            val mimeType = entry.optString("mimeType").trim()
            if (mimeType != MimeTypes.DOCX && mimeType != MimeTypes.ODT) {
                return@mapNotNull null
            }
            val name = entry.optString("name").trim()
            val id = entry.optString("id").trim()
            val assetPath = entry.optString("file").trim()
            if (id.isEmpty() || name.isEmpty() || assetPath.isEmpty() || !seenIds.add(id)) {
                return@mapNotNull null
            }
            val thumbnailPath = entry.optString("thumbnail").trim()
                .takeIf { it.isNotEmpty() }
            DocumentTemplate(
                id = id,
                name = name,
                description = entry.optString("description").trim(),
                category = entry.optString("category").trim(),
                mimeType = mimeType,
                assetPath = assetPath,
                suggestedFileName = entry.optString("suggestedFileName").trim()
                    .ifEmpty { defaultFileName(name, mimeType) },
                thumbnailAssetPath = thumbnailPath?.takeIf { assetExists(it) }
            ).takeIf { assetExists(it.assetPath) }
        }
    }

    private fun defaultFileName(name: String, mimeType: String): String {
        val extension = if (mimeType == MimeTypes.ODT) "odt" else "docx"
        val base = name.replace(Regex("[\\/:*?\"<>|]"), "").trim().ifEmpty { "Template" }
        return "$base.$extension"
    }
}
