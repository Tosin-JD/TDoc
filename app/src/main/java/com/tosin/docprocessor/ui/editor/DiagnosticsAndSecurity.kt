package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import com.tosin.docprocessor.domain.document.DiagnosticsSummary
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val MAX_RENDERER_DIAGNOSTICS = 32

/**
 * Records diagnostics and applies document security flags.
 */
class DiagnosticsAndSecurity(
    private val session: EditorSession
) {
    /** WF-U6/U2/U14: surfaces bounded image-decode degradation in the diagnostics pane. */
    fun recordRendererDiagnostic(diagnostic: ParseDiagnostic) {
        if (diagnostic.severity == ParseDiagnostic.Severity.ERROR) {
            recordNonFatal(
                stage = DiagnosticEvent.Stage.RENDER,
                code = diagnostic.code?.name ?: "RENDER_UNCLASSIFIED_ERROR",
                messageKey = "render.diagnostic.error"
            )
        }
        val current = session._diagnostics.value
        val duplicate = current.any { existing ->
            existing.code == diagnostic.code &&
                existing.construct == diagnostic.construct &&
                existing.message == diagnostic.message
        }
        if (duplicate) return
        val updated = (current + diagnostic).takeLast(MAX_RENDERER_DIAGNOSTICS)
        session._diagnostics.value = updated
        session._uiState.value = session._uiState.value.copy(diagnostics = DiagnosticsSummary.from(updated))
    }

    /** WF-R5: mark/unmark the document as final (persisted in settings). */
    fun setMarkedAsFinal(marked: Boolean) {
        session.parsedDocument = session.parsedDocument.copy(
            settings = session.parsedDocument.settings.copy(markedAsFinal = marked)
        )
        session._uiState.value = session._uiState.value.copy(
            isMarkedAsFinal = marked,
            finalEditAnyway = false
        )
        session.syncDocumentState(hasUnsavedChanges = true)
    }

    /** WF-R5: session-scoped "Edit Anyway" for a marked-as-final document. */
    fun editAnywayFromFinal() {
        session._uiState.value = session._uiState.value.copy(finalEditAnyway = true)
    }

    /** WF-R4: set/clear the read-only recommendation flag. */
    fun setReadOnlyRecommendation(recommended: Boolean) {
        session.parsedDocument = session.parsedDocument.copy(
            settings = session.parsedDocument.settings.copy(readOnlyRecommended = recommended)
        )
        session._uiState.value = session._uiState.value.copy(isReadOnlyRecommended = recommended)
        session.syncDocumentState(hasUnsavedChanges = true)
    }

    /** WF-R8: run the document inspector and expose findings. */
    fun runDocumentInspection() {
        val report = com.tosin.docprocessor.domain.security.inspection.DocumentInspector.inspect(session.parsedDocument)
        session._uiState.value = session._uiState.value.copy(
            securityWarnings = report.findings.map { "${it.category}: ${it.description}" }
        )
        session.emit("Inspection found ${report.totalFindings} item(s)")
    }

    /**
     * WF-U14: records only stable identifiers. Free-form exception messages,
     * URIs and document text are never copied into a diagnostic report.
     */
    fun recordNonFatal(
        stage: DiagnosticEvent.Stage,
        code: String,
        messageKey: String,
        stackTrace: String = "",
        extra: Map<String, String> = emptyMap()
    ) {
        runCatching {
            session.crashReporter.recordNonFatal(
                DiagnosticEvent(
                    kind = DiagnosticEvent.Kind.NON_FATAL,
                    code = code,
                    stage = stage,
                    messageKey = messageKey,
                    stackTrace = stackTrace,
                    timestamp = System.currentTimeMillis(),
                    appVersion = "unknown",
                    extra = extra
                )
            )
        }
    }

    fun recordNonFatal(
        stage: DiagnosticEvent.Stage,
        code: String,
        messageKey: String,
        failure: Throwable
    ) {
        recordNonFatal(
            stage = stage,
            code = code,
            messageKey = messageKey,
            stackTrace = runCatching { failure.stackTraceToString() }.getOrDefault(failure.toString())
        )
    }
}
