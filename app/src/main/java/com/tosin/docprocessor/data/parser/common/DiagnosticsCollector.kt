package com.tosin.docprocessor.data.parser.common

import com.tosin.docprocessor.data.diagnostics.ParseDiagnosticsReporter
import com.tosin.docprocessor.domain.document.CompatibilityLevel
import com.tosin.docprocessor.domain.document.DiagnosticCode
import com.tosin.docprocessor.domain.document.DiagnosticsPolicy
import com.tosin.docprocessor.domain.document.ParseDiagnostic

/**
 * Collects [ParseDiagnostic]s during a parse. Every mapper receives one and
 * records anything it recognises but cannot fully map, so no construct is
 * silently dropped.
 */
class DiagnosticsCollector(private val part: String? = null) {

    private val items = mutableListOf<ParseDiagnostic>()

    val diagnostics: List<ParseDiagnostic> get() = items.toList()

    fun info(
        construct: String,
        message: String,
        elementPath: String? = null,
        code: DiagnosticCode? = null
    ) {
        items += ParseDiagnostic(
            severity = code?.let(DiagnosticsPolicy::severityFor)
                ?: ParseDiagnostic.Severity.INFO,
            message = message,
            packagePart = part,
            construct = construct,
            elementPath = elementPath,
            code = code
        )
    }

    fun warning(
        construct: String,
        message: String,
        elementPath: String? = null,
        code: DiagnosticCode? = null
    ) {
        items += ParseDiagnostic(
            severity = code?.let(DiagnosticsPolicy::severityFor)
                ?: ParseDiagnostic.Severity.WARNING,
            message = message,
            packagePart = part,
            construct = construct,
            elementPath = elementPath,
            recoverable = true,
            code = code
        )
    }

    fun error(
        construct: String,
        message: String,
        elementPath: String? = null,
        code: DiagnosticCode? = null
    ) {
        items += ParseDiagnostic(
            severity = code?.let(DiagnosticsPolicy::severityFor)
                ?: ParseDiagnostic.Severity.ERROR,
            message = message,
            packagePart = part,
            construct = construct,
            elementPath = elementPath,
            recoverable = true,
            code = code
        )
    }

    fun preserve(construct: String, elementPath: String? = null) {
        warning(
            construct,
            "Preserved as opaque content; not rendered.",
            elementPath,
            code = DiagnosticCode.PART_PRESERVED
        )
    }

    fun merge(other: DiagnosticsCollector) {
        items += other.diagnostics
    }

    fun merge(otherDiagnostics: List<ParseDiagnostic>) {
        items += otherDiagnostics
    }

    /** Forwards non-info diagnostics to the WF-U2 reporter seam. */
    fun reportTo(reporter: ParseDiagnosticsReporter) {
        val reportable = diagnostics.filter { it.severity != ParseDiagnostic.Severity.INFO }
        if (reportable.isNotEmpty()) reporter.report(part, reportable)
    }

    /** Aggregate compatibility level implied by the collected diagnostics. */
    fun compatibilityLevel(): CompatibilityLevel = when {
        items.any { it.severity == ParseDiagnostic.Severity.ERROR } ->
            CompatibilityLevel.UNSUPPORTED_WITH_WARNING
        items.any { it.severity == ParseDiagnostic.Severity.WARNING } ->
            CompatibilityLevel.PRESERVED_NOT_RENDERED
        else -> CompatibilityLevel.RENDERED_SUPPORTED
    }
}
