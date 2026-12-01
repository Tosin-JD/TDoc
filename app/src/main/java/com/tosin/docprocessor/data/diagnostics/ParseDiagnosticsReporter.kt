package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.document.ParseDiagnostic

/**
 * Sink for high-severity parse diagnostics.
 *
 * The default implementation is intentionally empty: local diagnostics are
 * already surfaced in the UI, and WF-U14 provides an opt-in persistent sink.
 */
interface ParseDiagnosticsReporter {
    fun report(part: String?, diagnostics: List<ParseDiagnostic>) = Unit

    object Noop : ParseDiagnosticsReporter
}
