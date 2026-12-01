package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent

/** Reporter used by JVM tests and as a safe fallback when storage is unavailable. */
object NoopCrashReporter : CrashReporter {
    override fun initialize(appVersion: String) = Unit
    override fun recordNonFatal(event: DiagnosticEvent) = Unit
    override fun recordFatal(event: DiagnosticEvent) = Unit
    override fun reports(): List<DiagnosticEvent> = emptyList()
    override fun clear() = Unit
    override fun exportReport(destination: ReportDestination): Boolean = true
}
