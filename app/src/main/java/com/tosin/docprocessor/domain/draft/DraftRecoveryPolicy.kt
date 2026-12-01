package com.tosin.docprocessor.domain.draft

/**
 * Validation and cleanup rules for recovered drafts (WF-A31). Pure logic so it
 * can be unit tested without Android dependencies.
 */
object DraftRecoveryPolicy {

    /** Drafts older than this are deleted on app start. */
    const val MAX_DRAFT_AGE_MS: Long = 7L * 24 * 60 * 60 * 1000

    /** Upper bound for a single draft payload; larger drafts are refused. */
    const val MAX_DRAFT_BYTES: Long = 64L * 1024 * 1024

    fun shouldCleanupDraft(
        modifiedAt: Long,
        now: Long = System.currentTimeMillis(),
        maxAgeMs: Long = MAX_DRAFT_AGE_MS
    ): Boolean = now - modifiedAt > maxAgeMs

    /**
     * A draft is recoverable when its schema version is supported and the
     * metadata is complete enough to route the restore (a file name to display
     * and a key to associate the restored document with).
     */
    fun isDraftRecoverable(draft: DocumentDraft): Boolean =
        draft.schemaVersion == DocumentDraft.SCHEMA_VERSION &&
            draft.id.isNotBlank() &&
            draft.documentKey.isNotBlank() &&
            draft.fileName.isNotBlank()
}
