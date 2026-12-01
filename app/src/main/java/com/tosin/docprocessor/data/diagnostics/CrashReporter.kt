package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent

/**
 * Sink for fatal and non-fatal diagnostics (WF-U14).
 *
 * Implementations must never throw from a recording method: reporters are
 * called from crash paths and from ordinary background work.
 */
interface CrashReporter {
    /** Supplies the app version used for reports; safe to call more than once. */
    fun initialize(appVersion: String)

    fun recordNonFatal(event: DiagnosticEvent)

    /** Called synchronously from the uncaught exception handler. */
    fun recordFatal(event: DiagnosticEvent)

    /** Stored reports, newest first. */
    fun reports(): List<DiagnosticEvent>

    fun clear()

    /**
     * Streams stored reports, newest first, one JSON object per line.
     * Returns false if the destination failed; no Android types are exposed
     * so this remains testable on the JVM.
     */
    fun exportReport(destination: ReportDestination): Boolean
}

fun interface ReportDestination {
    fun writeLine(line: String)
}

/** Convenience for building a shareable payload (already redacted). */
fun CrashReporter.exportToText(): String {
    val builder = StringBuilder()
    val ok = exportReport { line -> builder.append(line).append('\n') }
    return if (ok) builder.toString() else ""
}
