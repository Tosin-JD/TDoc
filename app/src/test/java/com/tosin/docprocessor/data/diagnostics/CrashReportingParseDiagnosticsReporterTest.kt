package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.document.DiagnosticCode
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class CrashReportingParseDiagnosticsReporterTest {

    @Test
    fun `forwards only unrecoverable errors with stable fields`() {
        val recorded = mutableListOf<DiagnosticEvent>()
        val sink = object : CrashReporter by NoopCrashReporter {
            override fun recordNonFatal(event: DiagnosticEvent) {
                recorded += event
            }
        }
        val bridge = CrashReportingParseDiagnosticsReporter(sink, appVersion = "1.2.3", clock = { 7L })

        bridge.report(
            "content://provider/docs/7?token=secret",
            listOf(
                ParseDiagnostic(
                    severity = ParseDiagnostic.Severity.ERROR,
                    message = "Private document text",
                    code = DiagnosticCode.ZIP_LIMIT_EXCEEDED,
                    recoverable = false
                ),
                ParseDiagnostic(
                    severity = ParseDiagnostic.Severity.WARNING,
                    message = "Expected warning",
                    recoverable = false
                ),
                ParseDiagnostic(
                    severity = ParseDiagnostic.Severity.ERROR,
                    message = "Handled error",
                    recoverable = true
                )
            )
        )

        assertEquals(1, recorded.size)
        val event = recorded.single()
        assertEquals(DiagnosticEvent.Kind.NON_FATAL, event.kind)
        assertEquals(DiagnosticEvent.Stage.PARSE, event.stage)
        assertEquals("ZIP_LIMIT_EXCEEDED", event.code)
        assertEquals("parse.diagnostic.error", event.messageKey)
        assertEquals(7L, event.timestamp)
        assertEquals("1.2.3", event.appVersion)

        // The reporter redacts the package part on write.
        val redacted = DiagnosticRedactor.redactEvent(event)
        assertEquals(mapOf("packagePart" to "[uri]"), redacted.extra)
    }
}
