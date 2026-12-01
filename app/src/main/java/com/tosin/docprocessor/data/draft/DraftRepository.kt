package com.tosin.docprocessor.data.draft

import com.tosin.docprocessor.domain.draft.DocumentDraft
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument

/**
 * Snapshot store for autosave drafts (WF-A30) with crash-recovery metadata
 * (WF-A31). Drafts are keyed by document identity (usually the SAF URI) and
 * are independent of the user's original file.
 */
interface DraftRepository {
    suspend fun saveDraft(documentKey: String, document: ParsedDocument)
    suspend fun loadDraft(documentKey: String): ParsedDocument?
    suspend fun deleteDraft(documentKey: String)

    /**
     * Saves a draft together with its recovery metadata (WF-A31). Implementations
     * that only support the legacy key/document pair may delegate to
     * [saveDraft] and ignore the metadata.
     */
    suspend fun saveDraft(draft: DocumentDraft, document: ParsedDocument) {
        saveDraft(draft.documentKey, document)
    }

    /** All recoverable draft metadata, newest first. Corrupted entries are skipped. */
    suspend fun listDrafts(): List<DocumentDraft> = emptyList()

    /**
     * Loads a draft as a full [ParseResult] (rich document plus the legacy
     * content projection the editor renders). Null when missing or corrupt.
     */
    suspend fun loadDraftResult(documentKey: String): ParseResult? =
        loadDraft(documentKey)?.let { ParseResult(document = it) }

    /** Deletes every draft; used by tests and "discard all" flows. */
    suspend fun deleteAllDrafts() = Unit

    /** Removes drafts older than [maxAgeMs]; returns the number deleted. */
    suspend fun cleanupOldDrafts(maxAgeMs: Long): Int = 0
}
