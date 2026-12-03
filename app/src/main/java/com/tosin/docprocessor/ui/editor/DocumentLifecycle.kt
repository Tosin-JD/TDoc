package com.tosin.docprocessor.ui.editor

import android.net.Uri
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.core.perf.StageTimer
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.SaveAsDocumentPolicy
import com.tosin.docprocessor.domain.document.SaveAsResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.editor.AutosavePolicy
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.data.writer.DocumentOutputFormatResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Opens, creates, saves, and closes documents through the repository.
 */
class DocumentLifecycle(
    private val session: EditorSession,
    private val applyParseResult: suspend (Uri, ParseResult) -> Unit,
    private val reportFidelityLosses: suspend (ParsedDocument, Uri) -> Unit,
    private val requestLayout: (force: Boolean) -> Unit,
    private val onNonFatal: (
        com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent.Stage,
        String,
        String,
        Throwable
    ) -> Unit
) {
    fun onFilePicked(uri: Uri?) {
        uri?.let {
            val previous = session.currentUri
            val hasUnsaved = session.uiState.value.hasUnsavedChanges
            session.currentUri = it
            session.currentDocumentUri.value = it
            session.scope.launch(Dispatchers.IO) {
                // An external open can land while the current document has
                // unsaved edits; write those out first so switching documents
                // never discards the user's work.
                if (hasUnsaved && previous != null && previous != it &&
                    !session.uiState.value.isReadOnly
                ) {
                    if (!writeDocumentToUri(previous)) {
                        session.emit("Could not save the previous document before opening the shared file.")
                    }
                }
                session._uiState.value = session._uiState.value.copy(isLoading = true, errorMessage = null)
                try {
                    val result = StageTimer.measureSuspend(DiagnosticEvent.Stage.PARSE) {
                        session.documentRepository.readDocumentFromUri(it)
                    }
                    applyParseResult(it, result)
                } catch (e: Exception) {
                    session._uiState.value = session._uiState.value.copy(
                        errorMessage = e.message ?: "Failed to load file"
                    )
                    session.emit("Failed to open file: ${e.localizedMessage}")
                } finally {
                    session._uiState.value = session._uiState.value.copy(isLoading = false)
                }
            }
        }
    }

    fun onFileCreated(uri: Uri?, templateId: String? = null) {
        uri?.let {
            // Recomposition/config change can re-deliver the same URI; rewriting
            // the template would discard content the user already typed.
            if (session.currentUri == it && session.documentElements.isNotEmpty()) return
            session.currentUri = it
            session.currentDocumentUri.value = it
            session.scope.launch(Dispatchers.IO) {
                session._uiState.value = session._uiState.value.copy(isLoading = true, errorMessage = null)
                try {
                    val template = templateId?.let { id ->
                        // A stale or unknown template id must fail loudly: silently
                        // falling back to a blank document would lose the template.
                        session.templateProvider.findTemplate(id)
                            ?: throw IllegalArgumentException("Unknown document template: $id")
                    }
                    if (template != null) {
                        session.documentRepository.createDocumentFromTemplate(it, template)
                    } else {
                        session.documentRepository.createNewDocument(it)
                    }
                    // Parse the written package back so documentElements,
                    // parsedDocument and diagnostics come from the exact same
                    // path as opening an existing file.
                    val created = StageTimer.measureSuspend(DiagnosticEvent.Stage.PARSE) {
                        session.documentRepository.readDocumentFromUri(it)
                    }
                    applyParseResult(it, created)
                } catch (e: Exception) {
                    session._uiState.value = session._uiState.value.copy(
                        errorMessage = e.message ?: "Failed to create document"
                    )
                    session.emit("Failed to create document: ${e.localizedMessage}")
                } finally {
                    session._uiState.value = session._uiState.value.copy(isLoading = false)
                }
            }
        }
    }

    /**
     * Explicit save from preview or edit mode (WF-A25). Writes the current
     * editor state back to [session.currentUri]; refuses while already saving
     * or for read-only documents. Unsaved documents must go through Save As.
     */
    fun saveCurrentFile() {
        val state = session.uiState.value
        if (state.isSaving || state.isReadOnly) return
        val uri = session.currentUri ?: run {
            session.emit("No file to save. Use Save As first.")
            return
        }
        session.scope.launch(Dispatchers.IO) {
            session._uiState.value = session._uiState.value.copy(isSaving = true, errorMessage = null)
            try {
                if (writeDocumentToUri(uri)) {
                    session.syncDocumentState(hasUnsavedChanges = false)
                    session.emit("File saved successfully!")
                }
            } finally {
                session._uiState.value = session._uiState.value.copy(isSaving = false)
            }
        }
    }

    fun saveDocumentToUri(uri: Uri) {
        session.scope.launch(Dispatchers.IO) {
            session._uiState.value = session._uiState.value.copy(isSaving = true)
            try {
                if (writeDocumentToUri(uri)) {
                    session.currentUri = uri
                    session.currentDocumentUri.value = uri
                    session.syncDocumentState(hasUnsavedChanges = false)
                    session.emit("File saved successfully!")
                }
            } finally {
                session._uiState.value = session._uiState.value.copy(isSaving = false)
            }
        }
    }

    /**
     * Writes the current rich document snapshot to [uri]. Returns true on
     * success; failures surface through `errorMessage`/events and return
     * false so callers can skip follow-up state changes (e.g. leaving edit
     * mode).
     */
    internal suspend fun writeDocumentToUri(uri: Uri): Boolean {
        return try {
            val exportDocument = session.richDocumentForExport()
            val report = StageTimer.measureSuspend(DiagnosticEvent.Stage.EXPORT) {
                session.documentRepository.saveDocumentToUriReporting(uri, exportDocument)
            }
            // Tell the user when the provider forced a non-atomic replace
            // instead of silently pretending the save was atomic (WF-A27).
            report.warning?.let { session.emit(it) }
            reportFidelityLosses(exportDocument, uri)
            // The explicit save supersedes any pending draft snapshot.
            session.draftRepository.deleteDraft(uri.toString())
            session.autosaveCoordinator.cancel(uri.toString())
            session._uiState.value = session._uiState.value.copy(
                autosaveStatus = AutosavePolicy.AutosaveStatus.IDLE,
                lastAutosavedAt = null
            )
            true
        } catch (e: Exception) {
            onNonFatal(
                com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent.Stage.EXPORT,
                "SAVE_FAILED",
                "document.save.failed",
                e
            )
            val message = e.localizedMessage ?: "Unable to save file"
            session._uiState.value = session._uiState.value.copy(errorMessage = message)
            session.emit("Save failed: $message")
            false
        }
    }

    fun saveEditsAndExitEditMode() {
        val state = session.uiState.value
        if (state.editorMode != EditorMode.EDIT || state.isSaving) return
        val uri = session.currentUri
        if (uri == null) {
            session._uiState.value = state.copy(errorMessage = "No file to save. Use Save As first.")
            session.emit("No file to save. Use Save As first.")
            return
        }
        session.scope.launch(Dispatchers.IO) {
            session._uiState.value = session._uiState.value.copy(isSaving = true, errorMessage = null)
            try {
                if (writeDocumentToUri(uri)) {
                    val savedDocument = session._currentDocument.value?.copy(content = session.documentElements)
                    session._currentDocument.value = savedDocument
                    session._uiState.value = session._uiState.value.copy(
                        documentData = savedDocument,
                        editorMode = EditorMode.PREVIEW,
                        activeEditingElementId = null,
                        activeSelection = null,
                        pendingFocusElementId = null,
                        pendingFocusOffset = 0,
                        pendingSelectAllElementId = null,
                        errorMessage = null,
                        hasUnsavedChanges = false
                    )
                    session.emit("File saved successfully!")
                }
            } finally {
                session._uiState.value = session._uiState.value.copy(isSaving = false)
            }
        }
    }

    fun closeDocument() {
        session.imageLoader?.clearNow()
        // Cancel the pending timer but keep any written draft: it is the only
        // recovery copy when the document closes with unsaved changes.
        session.currentUri?.let { session.autosaveCoordinator.cancel(it.toString()) }
        session.currentUri = null
        session.currentDocumentUri.value = null
        session.replaceRichDocument(ParsedDocument())
        session.printPages = emptyList()
        session._currentDocument.value = null
        session._diagnostics.value = emptyList()
        session._uiState.value = EditorUiState()
    }
}
