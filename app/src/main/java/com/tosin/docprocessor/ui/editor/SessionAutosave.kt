package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.data.draft.DraftRepository
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.editor.AutosaveCoordinator
import com.tosin.docprocessor.domain.editor.AutosavePolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns the debounced draft-autosave timer, its status surface and the
 * fire-time eligibility checks (WF-A30).
 */
internal class SessionAutosave(
    private val session: EditorSession,
    private val exportAdapter: LegacyDocumentExportAdapter,
    private val draftRepository: DraftRepository
) {
    // The debounce is a var so tests can shorten it; production always uses
    // the policy default. The coordinator owns its scope so a pending flush
    // can still run while the ViewModel is being cleared.
    var debounceMs: Long = AutosavePolicy.DEFAULT_DEBOUNCE_MS

    val coordinator by lazy {
        AutosaveCoordinator(
            CoroutineScope(SupervisorJob() + Dispatchers.IO),
            debounceMs
        )
    }

    private var lastChangeAt = 0L
    private var lastAutosaveAt: Long? = null
    private val inFlight = AtomicBoolean(false)

    fun flush() {
        session.currentUri?.let { coordinator.flush(it.toString()) }
    }

    private fun autosaveKey(): String? = session.currentUri?.toString()

    private fun setAutosaveStatus(status: AutosavePolicy.AutosaveStatus) {
        if (session._uiState.value.autosaveStatus != status) {
            session._uiState.value = session._uiState.value.copy(autosaveStatus = status)
        }
    }

    fun onContentChanged() {
        val uri = session.currentUri
        val state = session._uiState.value
        // Autosave only applies to dirty, writable documents. A clean state
        // (load, explicit save) also drops any still-pending draft timer.
        if (uri == null || state.isReadOnly || !state.hasUnsavedChanges) {
            setAutosaveStatus(AutosavePolicy.AutosaveStatus.IDLE)
            uri?.let { coordinator.cancel(it.toString()) }
            return
        }
        lastChangeAt = System.currentTimeMillis()
        setAutosaveStatus(AutosavePolicy.AutosaveStatus.SCHEDULED)
        coordinator.schedule(uri.toString()) { perform() }
    }

    private suspend fun perform() {
        val key = autosaveKey() ?: return
        val state = session._uiState.value
        // Re-check at fire time: the document may have been saved, closed or
        // switched to read-only while the debounce was pending.
        val eligible = AutosavePolicy.shouldAutosave(
            isDirty = state.hasUnsavedChanges,
            isReadOnly = state.isReadOnly,
            hasWritableTarget = true,
            now = System.currentTimeMillis(),
            lastChangeAt = lastChangeAt,
            lastAutosaveAt = lastAutosaveAt,
            debounceMs = 0
        )
        if (!eligible) {
            setAutosaveStatus(AutosavePolicy.AutosaveStatus.IDLE)
            return
        }
        if (!inFlight.compareAndSet(false, true)) return
        try {
            setAutosaveStatus(AutosavePolicy.AutosaveStatus.SAVING)
            val document = exportAdapter.adapt(session.documentElements, session.parsedDocument)
            draftRepository.saveDraft(key, document)
            val savedAt = System.currentTimeMillis()
            lastAutosaveAt = savedAt
            setAutosaveStatus(
                if (lastChangeAt <= savedAt) {
                    AutosavePolicy.AutosaveStatus.SAVED
                } else {
                    AutosavePolicy.AutosaveStatus.SCHEDULED
                }
            )
            session._uiState.value = session._uiState.value.copy(lastAutosavedAt = savedAt)
        } catch (e: Exception) {
            // Autosave failures must never crash the editor (WF-A30).
            setAutosaveStatus(AutosavePolicy.AutosaveStatus.FAILED)
        } finally {
            inFlight.set(false)
        }
    }
}
