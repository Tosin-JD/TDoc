package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.ParseDiagnostic.Severity

/**
 * Pure severity rules shared by every parser collector.
 *
 * Content that is omitted is an error, content kept opaquely is a warning, and
 * purely informational compatibility notes stay at INFO.
 */
object DiagnosticsPolicy {
    fun severityFor(code: DiagnosticCode): Severity = when (code) {
        DiagnosticCode.UNSUPPORTED_BLOCK,
        DiagnosticCode.UNSUPPORTED_INLINE,
        DiagnosticCode.ENCRYPTED_UNSUPPORTED,
        DiagnosticCode.ZIP_LIMIT_EXCEEDED -> Severity.ERROR

        DiagnosticCode.PART_PRESERVED,
        DiagnosticCode.VALIDATION_WARNING,
        DiagnosticCode.FONT_SUBSTITUTED -> Severity.WARNING

        DiagnosticCode.OTHER -> Severity.INFO
    }

    fun isContentLoss(diagnostic: ParseDiagnostic): Boolean =
        diagnostic.severity == Severity.ERROR && diagnostic.recoverable.not()
}
