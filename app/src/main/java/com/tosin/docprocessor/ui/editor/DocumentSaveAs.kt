package com.tosin.docprocessor.ui.editor

import android.net.Uri
import com.tosin.docprocessor.core.perf.StageTimer
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.SaveAsDocumentPolicy
import com.tosin.docprocessor.domain.document.SaveAsResult
import com.tosin.docprocessor.domain.editor.AutosavePolicy
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.data.writer.DocumentOutputFormatResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Writes the open document to a new URI and switches the editor to it.
 */
class DocumentSaveAs(
    private val session: EditorSession,
    private val onNonFatal: (
        com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent.Stage,
        String,
        String,
        Throwable
    ) -> Unit
) {
    /** Compatibility wrapper: infers the output format from the URI. */
    fun onSaveAs(uri: Uri?) {
        uri?.let { saveAs(it, null) }
    }

    /**
     * Save As (WF-A26): writes the current document state to [uri], verifies
     * the destination matches [target] when one was picked, then switches the
     * editor to the new file and records it in recents.
     */
    fun saveAs(uri: Uri, target: DocumentOutputTarget?) {
        if (session.uiState.value.isSaving) return
        session.scope.launch(Dispatchers.IO) {
            try {
                session._uiState.value = session._uiState.value.copy(isSaving = true, errorMessage = null)
                val fileName = session.documentRepository.getFileName(uri)
                if (target != null) {
                    when (val validation = SaveAsDocumentPolicy.validateTarget(fileName, target)) {
                        is SaveAsResult.Error -> {
                            session.emit(validation.message)
                            return@launch
                        }

                        SaveAsResult.Success -> Unit
                    }
                    val resolvedMime = runCatching {
                        DocumentOutputFormatResolver.resolve(fileName, session.documentRepository.getMimeType(uri))
                    }.getOrNull()
                    if (DocumentOutputTarget.fromMimeType(resolvedMime) != target) {
                        session.emit(
                            "\"$fileName\" does not match the selected ${target.label} format."
                        )
                        return@launch
                    }
                }
                val exportDocument = session.richDocumentForExport()
                StageTimer.measureSuspend(DiagnosticEvent.Stage.EXPORT) {
                    session.documentRepository.saveDocumentToUri(uri, exportDocument)
                }
                session.draftRepository.deleteDraft(uri.toString())
                session.autosaveCoordinator.cancel(uri.toString())
                val extension = fileName.substringAfterLast('.', "")
                withContext(Dispatchers.Main) {
                    session.currentUri = uri
                    session.currentDocumentUri.value = uri
                    val savedDocument = (session._currentDocument.value ?: DocumentData())
                        .copy(filename = fileName, format = extension)
                    session._currentDocument.value = savedDocument
                    session._uiState.value = session._uiState.value.copy(
                        documentData = savedDocument,
                        hasUnsavedChanges = false,
                        autosaveStatus = AutosavePolicy.AutosaveStatus.IDLE,
                        lastAutosavedAt = null
                    )
                }
                session.recentFileDao.insertFile(
                    RecentFile(
                        uri = uri.toString(),
                        fileName = fileName,
                        mimeType = session.documentRepository.getMimeType(uri)
                            ?: MimeTypes.fromExtension(extension).orEmpty(),
                        fileSize = session.documentRepository.getFileSize(uri)
                    )
                )
                session.emit("Saved as $fileName")
            } catch (e: Exception) {
                onNonFatal(
                    com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent.Stage.EXPORT,
                    "SAVE_FAILED",
                    "document.save.failed",
                    e
                )
                val message = e.localizedMessage ?: "Unable to save file"
                session._uiState.value = session._uiState.value.copy(errorMessage = message)
                session.emit("Save As failed: $message")
            } finally {
                session._uiState.value = session._uiState.value.copy(isSaving = false)
            }
        }
    }
}
