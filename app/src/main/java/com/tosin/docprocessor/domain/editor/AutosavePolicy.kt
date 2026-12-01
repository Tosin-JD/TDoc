package com.tosin.docprocessor.domain.editor

/**
 * Pure rules deciding when autosave may run (WF-A30). Autosave is a safety net
 * for unsaved edits: it never applies to read-only documents or documents
 * without a writable destination, and it is debounced so bursts of typing
 * coalesce into a single snapshot.
 */
object AutosavePolicy {

    const val DEFAULT_DEBOUNCE_MS = 30_000L

    /** Lifecycle of the autosave indicator shown in the editor. */
    enum class AutosaveStatus { IDLE, SCHEDULED, SAVING, SAVED, FAILED }

    /**
     * True when an autosave snapshot should be written now.
     *
     * @param isDirty content differs from the last persisted write
     * @param isReadOnly document opened view-only (e.g. PDF)
     * @param hasWritableTarget the document has a URI or draft destination
     * @param now current time in millis
     * @param lastChangeAt when the content last changed
     * @param lastAutosaveAt when the previous autosave completed, if any
     * @param debounceMs quiet period required after the last change
     */
    fun shouldAutosave(
        isDirty: Boolean,
        isReadOnly: Boolean,
        hasWritableTarget: Boolean,
        now: Long,
        lastChangeAt: Long,
        lastAutosaveAt: Long?,
        debounceMs: Long = DEFAULT_DEBOUNCE_MS
    ): Boolean {
        if (!isDirty || isReadOnly || !hasWritableTarget) return false
        if (now - lastChangeAt < debounceMs) return false
        // A completed autosave covers everything up to its timestamp; only
        // changes after it need another snapshot.
        if (lastAutosaveAt != null && lastAutosaveAt >= lastChangeAt) return false
        return true
    }
}
