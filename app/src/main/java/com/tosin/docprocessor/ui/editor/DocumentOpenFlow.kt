package com.tosin.docprocessor.ui.editor

import android.net.Uri
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.export.FidelityContract
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.DiagnosticsSummary
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.security.activecontent.ActiveContentAssessment
import com.tosin.docprocessor.domain.security.activecontent.ActiveContentPolicy
import com.tosin.docprocessor.domain.security.activecontent.MacroOpenDecision
import com.tosin.docprocessor.domain.security.activecontent.MacroOpenPolicy
import com.tosin.docprocessor.domain.security.activecontent.MacroOpenResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Applies parsed document results, draft restores, and the macro-open gate.
 */
class DocumentOpenFlow(
    private val session: EditorSession,
    private val setPrintScalePercent: (Int?) -> Unit
) {
    /** Holds a macro-bearing document awaiting the user's open-mode decision. */
    private data class PendingMacroOpen(
        val uri: Uri,
        val result: ParseResult,
        val gate: MacroOpenResult
    )

    private var pendingMacroOpen: PendingMacroOpen? = null

    /**
     * Opens a recovered autosave draft (WF-A31). When [uri] is present the
     * draft is associated with that document; otherwise it opens as an
     * unsaved document that must be written via Save As.
     */
    fun openRestoredDraft(result: ParseResult, uri: Uri?, fileName: String) {
        session.scope.launch(Dispatchers.IO) {
            session._uiState.value = session._uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                if (uri != null) {
                    session.currentUri = uri
                    session.currentDocumentUri.value = uri
                    applyParseResult(uri, result)
                    // The draft may differ from what is on disk; treat the
                    // restored content as unsaved work.
                    session.syncDocumentState(hasUnsavedChanges = true)
                } else {
                    applyDraftResult(result, fileName)
                }
            } catch (e: Exception) {
                session._uiState.value = session._uiState.value.copy(
                    errorMessage = e.message ?: "Failed to restore draft"
                )
                session.emit("Failed to restore draft: ${e.localizedMessage}")
            } finally {
                session._uiState.value = session._uiState.value.copy(isLoading = false)
            }
        }
    }

    private suspend fun applyDraftResult(result: ParseResult, fileName: String) {
        val elements = result.content
        val document = DocumentData(
            filename = fileName,
            content = elements,
            format = fileName.substringAfterLast('.', "txt")
        )
        val openError = result.diagnostics
            .firstOrNull { it.severity == ParseDiagnostic.Severity.ERROR }
        session.imageLoader?.clearNow()
        withContext(Dispatchers.Main) {
            session.editHistory.clear()
            session.documentElements = elements
            session.parsedDocument = result.document
            session._currentDocument.value = document
            session._diagnostics.value = result.diagnostics
            session.syncDocumentState(document, hasUnsavedChanges = true)
            session.refreshHistoryFlags()
            session._uiState.value = session._uiState.value.copy(
                compatibility = result.compatibility,
                diagnostics = DiagnosticsSummary.from(result.diagnostics),
                outline = result.document.outline,
                protected = result.document.settings.isProtected,
                isReadOnly = result.readOnly,
                errorMessage = openError?.message
            )
        }
        session.emit("Restored draft: $fileName")
    }

    /** Shared tail of the open and create flows: state, recents, diagnostics, event. */
    suspend fun applyParseResult(uri: Uri, result: ParseResult) {
        // WF-R10: gate macro-enabled/active-content documents before editing.
        val assessment = ActiveContentPolicy.assess(
            parts = result.preservedParts + result.document.opaqueParts,
            sourceMimeType = result.sourceMimeType
        )
        val macroResult = MacroOpenPolicy.decide(assessment)
        if (macroResult.decision == MacroOpenDecision.REQUIRE_CONFIRMATION) {
            pendingMacroOpen = PendingMacroOpen(uri, result, macroResult)
            withContext(Dispatchers.Main) {
                session._uiState.value = session._uiState.value.copy(
                    pendingMacroGate = MacroGateState(
                        title = macroResult.title,
                        message = macroResult.message
                    ),
                    securityWarnings = assessment.warnings,
                    macroContentStripped = true
                )
            }
            return
        }
        applyParseResultInner(uri, result, assessment)
    }

    /** WF-R10: user confirmed opening a macro-enabled document without macros. */
    fun confirmOpenMacroDocument(asReadOnly: Boolean = false) {
        val pending = pendingMacroOpen ?: return
        pendingMacroOpen = null
        session.scope.launch(Dispatchers.IO) {
            applyParseResultInner(pending.uri, pending.result, null, forcedReadOnly = asReadOnly)
        }
    }

    /** WF-R10: user cancelled the macro-enabled open. */
    fun cancelOpenMacroDocument() {
        pendingMacroOpen = null
        session._uiState.value = session._uiState.value.copy(pendingMacroGate = null)
        session.emit("Open cancelled")
    }

    private suspend fun applyParseResultInner(
        uri: Uri,
        result: ParseResult,
        assessment: ActiveContentAssessment?,
        forcedReadOnly: Boolean = false
    ) {
        val elements = result.content
        val fileName = session.documentRepository.getFileName(uri)
        val document = DocumentData(
            filename = fileName,
            content = elements,
            format = fileName.substringAfterLast('.', "txt")
        )
        session.recentFileDao.insertFile(
            RecentFile(
                uri = uri.toString(),
                fileName = fileName,
                mimeType = result.sourceMimeType
                    ?: mimeTypeFor(result.document.sourceFormat),
                fileSize = session.documentRepository.getFileSize(uri)
            )
        )
        val openError = result.diagnostics
            .firstOrNull { it.severity == ParseDiagnostic.Severity.ERROR }
        setPrintScalePercent(session.homePreferences.printScalePercent(uri.toString()))
        session.imageLoader?.clearNow()
        withContext(Dispatchers.Main) {
            session.editHistory.clear()
            session.documentElements = elements
            session.parsedDocument = result.document
            session._currentDocument.value = document
            session._diagnostics.value = result.diagnostics
            session.syncDocumentState(document, hasUnsavedChanges = false)
            session.refreshHistoryFlags()
            session._uiState.value = session._uiState.value.copy(
                compatibility = result.compatibility,
                diagnostics = DiagnosticsSummary.from(result.diagnostics),
                outline = result.document.outline,
                protected = result.document.settings.isProtected,
                isReadOnly = result.readOnly || forcedReadOnly,
                errorMessage = openError?.message,
                securityWarnings = assessment?.warnings.orEmpty(),
                macroContentStripped = assessment?.hasFindings == true,
                isReadOnlyRecommended = result.document.settings.readOnlyRecommended,
                isMarkedAsFinal = result.document.settings.markedAsFinal,
                pendingMacroGate = null
            )
        }
        if (openError == null) {
            session.emit("Opened: $fileName")
        }
    }

    /**
     * WF-S13: surfaces documented fidelity loss for the written target so
     * approximations are never silent. Emits a single concise event listing the
     * first few degradations; the full contract lives in [FidelityContract].
     */
    suspend fun reportFidelityLosses(document: ParsedDocument, uri: Uri) {
        val mime = runCatching { session.documentRepository.getMimeType(uri) }.getOrNull()
        val target = DocumentOutputTarget.fromMimeType(mime) ?: return
        val losses = FidelityContract.detectLosses(document, target)
        if (losses.isEmpty()) return
        val shown = losses.take(3).joinToString("; ")
        val more = if (losses.size > 3) " (+${losses.size - 3} more)" else ""
        session.scope.launch {
            session.emit("Note: ${target.label} approximates some content: $shown$more")
        }
    }

    private fun mimeTypeFor(sourceFormat: SourceFormat): String = when (sourceFormat) {
        SourceFormat.DOCX -> MimeTypes.DOCX
        SourceFormat.ODT -> MimeTypes.ODT
        SourceFormat.DOC -> MimeTypes.DOC
        SourceFormat.PDF -> MimeTypes.PDF
        SourceFormat.RTF -> MimeTypes.RTF
        SourceFormat.HTML -> MimeTypes.HTML
        SourceFormat.TXT -> MimeTypes.PLAIN_TEXT
        SourceFormat.UNKNOWN -> ""
    }
}
