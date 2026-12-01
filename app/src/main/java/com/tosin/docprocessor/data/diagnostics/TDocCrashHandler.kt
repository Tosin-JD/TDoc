package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import java.io.PrintWriter
import java.io.StringWriter
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Chained default uncaught exception handler (WF-U14).
 *
 * Records a fatal event synchronously, then always delegates to the handler
 * that was installed before us so the platform crash behaviour is unchanged.
 * A re-entrant crash (for example one raised while writing the report) is
 * ignored rather than recursing.
 */
class TDocCrashHandler(
    private val reporter: CrashReporter,
    private val previousHandler: Thread.UncaughtExceptionHandler,
    private val appVersion: String,
    private val clock: () -> Long = System::currentTimeMillis
) : Thread.UncaughtExceptionHandler {

    private val recording = AtomicBoolean(false)

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        if (!recording.compareAndSet(false, true)) return
        try {
            runCatching { reporter.recordFatal(eventFor(throwable)) }
        } finally {
            recording.set(false)
        }
        previousHandler.uncaughtException(thread, throwable)
    }

    private fun eventFor(throwable: Throwable): DiagnosticEvent = DiagnosticEvent(
        kind = DiagnosticEvent.Kind.FATAL,
        code = codeFor(throwable),
        // An uncaught fault has no reliable originating feature; UI is the
        // conservative default until call sites pass explicit non-fatal stages.
        stage = DiagnosticEvent.Stage.UI,
        messageKey = "crash.uncaught",
        stackTrace = stackTraceOf(throwable),
        timestamp = clock(),
        appVersion = appVersion
    )

    private fun stackTraceOf(throwable: Throwable): String = StringWriter().use { buffer ->
        PrintWriter(buffer).use { writer ->
            throwable.printStackTrace(writer)
            writer.flush()
        }
        buffer.toString()
    }

    /** Stable code derived from the exception class, never from its message. */
    private fun codeFor(throwable: Throwable): String {
        val raw = throwable.javaClass.name
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .uppercase()
        return ("FATAL_$raw").take(64).trimEnd('_').ifBlank { "FATAL_UNKNOWN" }
    }

    companion object {
        /** Installs a chained handler and returns it for tests/diagnostics. */
        fun install(reporter: CrashReporter, appVersion: String): TDocCrashHandler {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
                ?: Thread.UncaughtExceptionHandler { _, error -> error.printStackTrace() }
            return TDocCrashHandler(reporter, previous, appVersion).also {
                Thread.setDefaultUncaughtExceptionHandler(it)
            }
        }
    }
}
