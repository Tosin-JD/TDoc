package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TDocCrashHandlerTest {

    @Test
    fun `records fatal event then delegates to previous handler`() {
        val order = mutableListOf<String>()
        val previous = RecordingHandler { order += "delegate" }
        val recorded = mutableListOf<DiagnosticEvent>()
        val reporter = object : CrashReporter by NoopCrashReporter {
            override fun recordFatal(event: DiagnosticEvent) {
                recorded += event
                order += "record"
            }
        }
        val handler = TDocCrashHandler(reporter, previous, "1.2.3", clock = { 42L })
        val error = IllegalStateException("boom")

        handler.uncaughtException(Thread.currentThread(), error)

        assertEquals(listOf("record", "delegate"), order)
        assertEquals(1, previous.calls.size)
        assertSame(error, previous.calls.single())

        val event = recorded.single()
        assertEquals(DiagnosticEvent.Kind.FATAL, event.kind)
        assertEquals(DiagnosticEvent.Stage.UI, event.stage)
        assertEquals("crash.uncaught", event.messageKey)
        assertEquals(42L, event.timestamp)
        assertEquals("1.2.3", event.appVersion)
        assertTrue(event.code.startsWith("FATAL_"))
        assertTrue(event.stackTrace.contains("IllegalStateException"))
    }

    @Test
    fun `reentrant crash does not record twice or loop`() {
        val previous = RecordingHandler()
        var recordCalls = 0
        lateinit var handler: TDocCrashHandler
        val reporter = object : CrashReporter by NoopCrashReporter {
            override fun recordFatal(event: DiagnosticEvent) {
                recordCalls++
                handler.uncaughtException(Thread.currentThread(), RuntimeException("nested"))
            }
        }
        handler = TDocCrashHandler(reporter, previous, "1.0")

        handler.uncaughtException(Thread.currentThread(), IllegalStateException("outer"))

        assertEquals(1, recordCalls)
        assertEquals(1, previous.calls.size)
    }

    @Test
    fun `reporter failure still delegates to previous handler`() {
        val previous = RecordingHandler()
        val reporter = object : CrashReporter by NoopCrashReporter {
            override fun recordFatal(event: DiagnosticEvent) = throw IllegalStateException("storage down")
        }
        val handler = TDocCrashHandler(reporter, previous, "1.0")

        handler.uncaughtException(Thread.currentThread(), RuntimeException("crash"))

        assertEquals(1, previous.calls.size)
    }

    @Test
    fun `install chains the current default handler`() {
        val original = Thread.getDefaultUncaughtExceptionHandler()
        val previous = RecordingHandler()
        Thread.setDefaultUncaughtExceptionHandler(previous)
        try {
            val handler = TDocCrashHandler.install(NoopCrashReporter, "1.0")
            val error = RuntimeException("crash")
            handler.uncaughtException(Thread.currentThread(), error)
            assertEquals(1, previous.calls.size)
            assertSame(error, previous.calls.single())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(original)
        }
    }

    private class RecordingHandler(
        private val onCall: (Throwable) -> Unit = {}
    ) : Thread.UncaughtExceptionHandler {
        val calls = mutableListOf<Throwable>()

        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            calls += throwable
            onCall(throwable)
        }
    }
}
