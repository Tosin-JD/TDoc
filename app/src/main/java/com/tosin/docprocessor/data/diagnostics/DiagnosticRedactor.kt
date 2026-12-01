package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent

/**
 * Pure, dependency-free redaction rules for diagnostic reports (WF-U14).
 *
 * Policy: keep stable codes and stack frames, but remove anything that may
 * contain user data — file paths, URI query strings, e-mail addresses and
 * free-form text. Redaction is idempotent so stored reports can safely be
 * passed through it again when exported.
 */
object DiagnosticRedactor {
    private const val REDACTED = "[redacted]"
    private const val UNKNOWN_CODE = "UNKNOWN_CODE"
    private const val UNKNOWN_MESSAGE_KEY = "diagnostic.unspecified"
    private const val MAX_VALUE_CHARS = 128
    private const val MAX_STACK_TRACE_CHARS = 16_000
    private const val MAX_EXTRA_ENTRIES = 16

    private val PLACEHOLDERS = setOf(
        REDACTED,
        "[uri]",
        "[path]",
        "[email]",
        "[query-redacted]",
        "[truncated]"
    )

    private val URI = Regex("""(?:content|file|https?|ftp)://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val WINDOWS_PATH = Regex("""[A-Za-z]:[\\/][^\s"'<>]*""")
    private val UNIX_PATH = Regex("""/[^\s"'<>]+""")
    private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val QUERY = Regex("""[?&][^=\s#]+=[^\s#&]+""")
    private val QUOTED_TEXT = Regex("\"[^\"\\r\\n]{1,200}\"")
    private val CODE = Regex("""[A-Z][A-Z0-9_]{1,63}""")
    private val MESSAGE_KEY = Regex("""[a-zA-Z][a-zA-Z0-9._:-]{0,127}""")
    private val EXTRA_KEY = Regex("""[A-Za-z][A-Za-z0-9._-]{0,63}""")
    private val SENSITIVE_KEY = Regex(
        """(?i)(path|uri|url|file|name|email|text|message|token|query|user|address|title|body)"""
    )

    /** Redacts a free-form value. Anything not a short token is replaced. */
    fun redact(value: String?): String {
        if (value.isNullOrEmpty()) return ""
        if (value in PLACEHOLDERS) return value
        val scrubbed = scrub(value)
        if (scrubbed.length > MAX_VALUE_CHARS || scrubbed.any { it.isWhitespace() }) return REDACTED
        return scrubbed
    }

    /** Stable codes are preserved; arbitrary strings cannot become codes. */
    fun redactCode(code: String?): String {
        val trimmed = code?.trim().orEmpty()
        return if (CODE.matches(trimmed)) trimmed else UNKNOWN_CODE
    }

    /** Stable message keys are preserved; arbitrary strings cannot become keys. */
    fun redactMessageKey(messageKey: String?): String {
        val trimmed = messageKey?.trim().orEmpty()
        return if (MESSAGE_KEY.matches(trimmed)) trimmed else UNKNOWN_MESSAGE_KEY
    }

    /**
     * Keeps exception types and stack frames (the useful triage signal), but
     * scrubs payloads and caps the size so a single event cannot fill storage.
     */
    fun redactStackTrace(trace: String?): String {
        if (trace.isNullOrEmpty()) return ""
        var value = scrub(trace)
        value = QUOTED_TEXT.replace(value, "\"$REDACTED\"")

        val newline = value.indexOf('\n')
        val header = if (newline >= 0) value.substring(0, newline) else value
        val rest = if (newline >= 0) value.substring(newline) else ""
        val separator = header.indexOf(": ")
        val safeHeader = if (separator >= 0) {
            val exceptionType = header.substring(0, separator)
            "${exceptionType}: ${redact(header.substring(separator + 2))}"
        } else {
            header
        }
        value = safeHeader + rest

        if (value.length > MAX_STACK_TRACE_CHARS) {
            value = value.take(MAX_STACK_TRACE_CHARS) + "\n[truncated]"
        }
        return value
    }

    /**
     * Drops keys that commonly carry PII, validates remaining keys and redacts
     * all values. The result is safe to store verbatim.
     */
    fun redactExtra(extra: Map<String, String>): Map<String, String> {
        val safe = LinkedHashMap<String, String>()
        for ((key, value) in extra) {
            if (safe.size >= MAX_EXTRA_ENTRIES) break
            if (!EXTRA_KEY.matches(key) || SENSITIVE_KEY.containsMatchIn(key)) continue
            safe[key] = redact(value)
        }
        return safe
    }

    /** Applies every rule to an event; never mutates the input. */
    fun redactEvent(event: DiagnosticEvent): DiagnosticEvent = event.copy(
        code = redactCode(event.code),
        messageKey = redactMessageKey(event.messageKey),
        stackTrace = redactStackTrace(event.stackTrace),
        appVersion = redact(event.appVersion).ifBlank { "unknown" },
        extra = redactExtra(event.extra)
    )

    private fun scrub(value: String): String = QUERY.replace(
        EMAIL.replace(
            UNIX_PATH.replace(
                WINDOWS_PATH.replace(
                    URI.replace(value, "[uri]"),
                    "[path]"
                ),
                "[path]"
            ),
            "[email]"
        ),
        "[query-redacted]"
    )
}
