package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LocalFileCrashReporterTest {

    private lateinit var directory: File

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("tdoc-diagnostics-test").toFile()
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun `writes and reads redacted json lines`() {
        val reporter = LocalFileCrashReporter(directory, clock = { 1_000L })
        reporter.initialize("1.2.3")
        reporter.recordFatal(
            event(
                kind = DiagnosticEvent.Kind.FATAL,
                code = "FATAL_CRASH",
                stackTrace = "java.lang.IllegalStateException: boom\n\tat com.tosin.Parser.parse(Parser.kt:42)",
                extra = mapOf("fileName" to "private.docx", "attempt" to "2")
            )
        )

        val stored = reporter.reports()
        assertEquals(1, stored.size)
        assertEquals(DiagnosticEvent.Kind.FATAL, stored[0].kind)
        assertEquals("FATAL_CRASH", stored[0].code)
        assertEquals("1.2.3", stored[0].appVersion)
        assertFalse(stored[0].extra.containsKey("fileName"))
        assertEquals("2", stored[0].extra["attempt"])

        val raw = File(directory, "reports.jsonl").readText()
        assertTrue(raw.contains("\"kind\":\"FATAL\""))
        assertFalse(raw.contains("private.docx"))
    }

    @Test
    fun `rotates by report count and byte budget`() {
        val reporter = LocalFileCrashReporter(
            directory,
            maxReports = 2,
            maxTotalBytes = Long.MAX_VALUE,
            clock = { 1L }
        )
        listOf("FATAL_ONE", "FATAL_TWO", "FATAL_THREE").forEach { code ->
            reporter.recordFatal(event(kind = DiagnosticEvent.Kind.FATAL, code = code))
        }

        assertEquals(listOf("FATAL_THREE", "FATAL_TWO"), reporter.reports().map { it.code })
        assertEquals(2, File(directory, "reports.jsonl").readLines().size)

        val byteBounded = LocalFileCrashReporter(
            File(directory, "byte-bounded"),
            maxReports = 10,
            maxTotalBytes = 200L,
            clock = { 1L }
        )
        byteBounded.recordFatal(
            event(
                kind = DiagnosticEvent.Kind.FATAL,
                code = "FATAL_HUGE",
                stackTrace = "at com.example.Foo.bar(Foo.kt:1)\n".repeat(200)
            )
        )
        assertTrue(byteBounded.reports().isEmpty())
    }

    @Test
    fun `dedups non fatals by code stage and message key within window`() {
        var now = 10_000L
        val reporter = LocalFileCrashReporter(
            directory,
            dedupWindowMillis = 1_000L,
            clock = { now }
        )
        val first = event()
        reporter.recordNonFatal(first)

        now += 500L
        reporter.recordNonFatal(first.copy(timestamp = now))
        assertEquals(1, reporter.reports().size)

        now += 600L
        reporter.recordNonFatal(first.copy(timestamp = now))
        assertEquals(2, reporter.reports().size)

        // Fatal events always get through, even with an identical identity.
        reporter.recordFatal(first.copy(kind = DiagnosticEvent.Kind.FATAL, timestamp = now))
        reporter.recordFatal(first.copy(kind = DiagnosticEvent.Kind.FATAL, timestamp = now))
        assertEquals(4, reporter.reports().size)
    }

    @Test
    fun `exports newest first and reports destination failures`() {
        val reporter = LocalFileCrashReporter(directory, clock = { 1L })
        reporter.recordFatal(event(code = "FATAL_OLD", timestamp = 1L))
        reporter.recordFatal(event(code = "FATAL_NEW", timestamp = 2L))

        val exported = reporter.exportToText()
        val exportedLines = exported.lines().filter { it.isNotBlank() }
        assertEquals(2, exportedLines.size)
        assertTrue(exportedLines.first().contains("FATAL_NEW"))
        assertFalse(reporter.exportReport { throw IllegalStateException("destination failed") })
    }

    @Test
    fun `clears reports and dedup history`() {
        val reporter = LocalFileCrashReporter(directory, clock = { 1L })
        reporter.recordNonFatal(event())
        assertEquals(1, reporter.reports().size)

        reporter.clear()
        assertTrue(reporter.reports().isEmpty())
        reporter.recordNonFatal(event())
        assertEquals(1, reporter.reports().size)
    }

    private fun event(
        kind: DiagnosticEvent.Kind = DiagnosticEvent.Kind.NON_FATAL,
        code: String = "PARSE_FAILED",
        stage: DiagnosticEvent.Stage = DiagnosticEvent.Stage.PARSE,
        messageKey: String = "parse.failed",
        stackTrace: String = "java.lang.IllegalStateException: boom\n\tat com.tosin.Parser.parse(Parser.kt:42)",
        timestamp: Long = 1L,
        extra: Map<String, String> = emptyMap()
    ) = DiagnosticEvent(kind, code, stage, messageKey, stackTrace, timestamp, "1.0", extra)
}
