package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticRedactorTest {

    @Test
    fun `redacts uris paths emails queries and free text`() {
        assertEquals("[uri]", DiagnosticRedactor.redact("content://com.example.provider/docs/42?token=secret"))
        assertEquals("[path]", DiagnosticRedactor.redact("/data/user/0/com.tosin/Documents/private.docx"))
        assertEquals("[path]", DiagnosticRedactor.redact("C:\\Users\\Alice\\notes.txt"))
        assertEquals("[email]", DiagnosticRedactor.redact("alice@example.com"))
        assertEquals("[query-redacted]", DiagnosticRedactor.redact("?token=abc123"))
        assertEquals("[redacted]", DiagnosticRedactor.redact("Alice wrote section four"))
        assertEquals("", DiagnosticRedactor.redact(null))
    }

    @Test
    fun `stable codes and message keys survive but arbitrary text does not`() {
        assertEquals("PARSE_FAILED", DiagnosticRedactor.redactCode("PARSE_FAILED"))
        assertEquals("UNKNOWN_CODE", DiagnosticRedactor.redactCode("Alice wrote section four"))
        assertEquals("parse.failed", DiagnosticRedactor.redactMessageKey("parse.failed"))
        assertEquals(
            "diagnostic.unspecified",
            DiagnosticRedactor.redactMessageKey("Dear Alice, please see the document")
        )
    }

    @Test
    fun `extra drops pii keys and redacts remaining values`() {
        val safe = DiagnosticRedactor.redactExtra(
            mapOf(
                "fileName" to "resume.docx",
                "sourceUri" to "content://docs/7?token=secret",
                "attempt" to "3",
                "note" to "hello world"
            )
        )
        assertEquals(setOf("attempt", "note"), safe.keys)
        assertEquals("3", safe["attempt"])
        assertEquals("[redacted]", safe["note"])
    }

    @Test
    fun `stack trace keeps frames but scrubs payloads`() {
        val trace = "java.lang.IllegalStateException: Alice wrote /data/user/0/secret.txt\n" +
            "\tat com.tosin.Parser.parse(Parser.kt:42)"
        val safe = DiagnosticRedactor.redactStackTrace(trace)

        assertTrue(safe.startsWith("java.lang.IllegalStateException:"))
        assertTrue(safe.contains("Parser.kt:42"))
        assertFalse(safe.contains("Alice"))
        assertFalse(safe.contains("secret.txt"))
    }

    @Test
    fun `redaction is idempotent for stored events`() {
        val event = DiagnosticEvent(
            kind = DiagnosticEvent.Kind.NON_FATAL,
            code = "PARSE_FAILED",
            stage = DiagnosticEvent.Stage.PARSE,
            messageKey = "parse.failed",
            stackTrace = "java.lang.IllegalStateException: Alice\n\tat com.tosin.Parser.parse(Parser.kt:42)",
            timestamp = 10L,
            appVersion = "1.2.3",
            extra = mapOf("attempt" to "2")
        )
        val once = DiagnosticRedactor.redactEvent(event)
        assertEquals(once, DiagnosticRedactor.redactEvent(once))
    }
}
