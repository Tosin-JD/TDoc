package com.tosin.docprocessor.domain.draft

import com.tosin.docprocessor.domain.document.model.SourceFormat

/**
 * Metadata for a recovered autosave draft (WF-A31). The serialized document
 * payload lives next to this metadata in app-private storage; [payload] is only
 * populated when a single draft is loaded for restore, never in listings.
 */
data class DocumentDraft(
    /** Stable identity; equals [documentKey] (usually the SAF URI string). */
    val id: String,
    val documentKey: String,
    val sourceUri: String?,
    val fileName: String,
    val mimeType: String,
    val sourceFormat: SourceFormat,
    val modifiedAt: Long,
    val schemaVersion: Int = SCHEMA_VERSION,
    /** Serialized document bytes (writer output); null in metadata listings. */
    val payload: ByteArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DocumentDraft) return false
        return id == other.id &&
            documentKey == other.documentKey &&
            sourceUri == other.sourceUri &&
            fileName == other.fileName &&
            mimeType == other.mimeType &&
            sourceFormat == other.sourceFormat &&
            modifiedAt == other.modifiedAt &&
            schemaVersion == other.schemaVersion &&
            payload.contentEquals(other.payload)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + documentKey.hashCode()
        result = 31 * result + (sourceUri?.hashCode() ?: 0)
        result = 31 * result + fileName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + sourceFormat.hashCode()
        result = 31 * result + modifiedAt.hashCode()
        result = 31 * result + schemaVersion
        result = 31 * result + (payload?.contentHashCode() ?: 0)
        return result
    }

    companion object {
        const val SCHEMA_VERSION = 1
    }
}
