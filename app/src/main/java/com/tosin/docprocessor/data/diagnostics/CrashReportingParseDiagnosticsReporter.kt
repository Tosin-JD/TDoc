package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent

/**
 * Real implementation of the WF-U2 seam, forwarding only unrecoverable parse
 * errors to a [CrashReporter]. Expected warnings, recoverable diagnostics and
 * user-facing error messages are deliberately not reported as crashes.
 *
 * Bound by `AppModule` so the WF-U2 parse seam forwards unrecoverable errors
 * to the local-only reporter.
 */
class CrashReportingParseDiagnosticsReporter(
    private val crashReporter: CrashReporter,
    private val appVersion: String = "unknown",
    private val clock: () -> Long = System::currentTimeMillis
) : ParseDiagnosticsReporter {

    override fun report(part: String?, diagnostics: List<ParseDiagnostic>) {
        diagnostics
            .asSequence()
            .filter { it.severity == ParseDiagnostic.Severity.ERROR && !it.recoverable }
            .forEach { diagnostic ->
                crashReporter.recordNonFatal(
                    DiagnosticEvent(
                        kind = DiagnosticEvent.Kind.NON_FATAL,
                        // Stable enum name only; the parser's free-form message
                        // is never carried into a report.
                        code = diagnostic.code?.name ?: "PARSE_UNCLASSIFIED_ERROR",
                        stage = DiagnosticEvent.Stage.PARSE,
                        messageKey = "parse.diagnostic.error",
                        stackTrace = "",
                        timestamp = clock(),
                        appVersion = appVersion,
                        // Package part names are redacted by the reporter.
                        extra = part?.let { mapOf("packagePart" to it) } ?: emptyMap()
                    )
                )
            }
    }
}
