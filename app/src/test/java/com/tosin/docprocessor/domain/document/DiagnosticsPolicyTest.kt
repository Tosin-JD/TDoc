package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsPolicyTest {

    @Test
    fun `omitted content is an error`() {
        assertEquals(
            ParseDiagnostic.Severity.ERROR,
            DiagnosticsPolicy.severityFor(DiagnosticCode.UNSUPPORTED_BLOCK)
        )
        assertEquals(
            ParseDiagnostic.Severity.ERROR,
            DiagnosticsPolicy.severityFor(DiagnosticCode.ZIP_LIMIT_EXCEEDED)
        )
    }

    @Test
    fun `preserved content is a warning`() {
        assertEquals(
            ParseDiagnostic.Severity.WARNING,
            DiagnosticsPolicy.severityFor(DiagnosticCode.PART_PRESERVED)
        )
    }

    @Test
    fun `collector preserves carry a stable code`() {
        val collector = DiagnosticsCollector("word/document.xml")

        collector.preserve("w:customXml")

        val diagnostic = collector.diagnostics.single()
        assertEquals(DiagnosticCode.PART_PRESERVED, diagnostic.code)
        assertEquals(ParseDiagnostic.Severity.WARNING, diagnostic.severity)
        assertEquals(CompatibilityLevel.PRESERVED_NOT_RENDERED, collector.compatibilityLevel())
    }

    @Test
    fun `diagnostics are stable values`() {
        val first = DiagnosticsCollector("word/document.xml")
        val second = DiagnosticsCollector("word/document.xml")
        first.preserve("w:customXml")
        second.preserve("w:customXml")

        assertEquals(first.diagnostics, second.diagnostics)
        assertTrue(first.diagnostics.first().recoverable)
    }
}
