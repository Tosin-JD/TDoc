package com.tosin.docprocessor.data.draft

import com.tosin.docprocessor.domain.draft.DocumentDraft
import com.tosin.docprocessor.domain.document.model.SourceFormat
import org.json.JSONObject

/**
 * (De)serializes [DocumentDraft] metadata to JSON (WF-A31). The document
 * payload itself is stored as a sibling file written by the regular document
 * writers, so this codec only covers the metadata envelope.
 *
 * Returns null on any malformed input, missing field, or unsupported schema
 * version so corrupted drafts are skipped and removed by the caller.
 */
object DocumentDraftSerializer {

    private const val KEY_ID = "id"
    private const val KEY_DOCUMENT_KEY = "documentKey"
    private const val KEY_SOURCE_URI = "sourceUri"
    private const val KEY_FILE_NAME = "fileName"
    private const val KEY_MIME_TYPE = "mimeType"
    private const val KEY_SOURCE_FORMAT = "sourceFormat"
    private const val KEY_MODIFIED_AT = "modifiedAt"
    private const val KEY_SCHEMA_VERSION = "schemaVersion"

    fun serialize(draft: DocumentDraft): String = JSONObject()
        .put(KEY_ID, draft.id)
        .put(KEY_DOCUMENT_KEY, draft.documentKey)
        .apply { draft.sourceUri?.let { put(KEY_SOURCE_URI, it) } }
        .put(KEY_FILE_NAME, draft.fileName)
        .put(KEY_MIME_TYPE, draft.mimeType)
        .put(KEY_SOURCE_FORMAT, draft.sourceFormat.name)
        .put(KEY_MODIFIED_AT, draft.modifiedAt)
        .put(KEY_SCHEMA_VERSION, draft.schemaVersion)
        .toString()

    fun deserialize(json: String): DocumentDraft? = runCatching {
        val obj = JSONObject(json)
        val schemaVersion = obj.optInt(KEY_SCHEMA_VERSION, -1)
        if (schemaVersion != DocumentDraft.SCHEMA_VERSION) return null
        DocumentDraft(
            id = obj.getString(KEY_ID),
            documentKey = obj.getString(KEY_DOCUMENT_KEY),
            sourceUri = obj.optString(KEY_SOURCE_URI).takeIf { it.isNotBlank() },
            fileName = obj.getString(KEY_FILE_NAME),
            mimeType = obj.optString(KEY_MIME_TYPE).orEmpty(),
            sourceFormat = SourceFormat.valueOf(obj.getString(KEY_SOURCE_FORMAT)),
            modifiedAt = obj.getLong(KEY_MODIFIED_AT),
            schemaVersion = schemaVersion
        )
    }.getOrNull()
}
