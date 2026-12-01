package com.tosin.docprocessor.domain.diagnostics

/**
 * Structured, privacy-conscious diagnostic record (WF-U14).
 *
 * This is a plain Kotlin model: no Android types, file handles or document
 * content belong here. [extra] is expected to be *already redacted* by the
 * data layer before an event is created; reporters redact again defensively.
 */
data class DiagnosticEvent(
    val kind: Kind,
    /** Stable, uppercase identifier for the fault; never user-authored text. */
    val code: String,
    val stage: Stage,
    /** Stable lookup key (for example `parse.failed`), never a raw message. */
    val messageKey: String,
    /** Stack trace with sensitive payloads scrubbed; kept for triage. */
    val stackTrace: String,
    val timestamp: Long,
    val appVersion: String,
    val extra: Map<String, String> = emptyMap()
) {
    enum class Kind { FATAL, NON_FATAL }

    enum class Stage { PARSE, LAYOUT, RENDER, EXPORT, UI }

    /** Dedup identity for repeated non-fatal faults. */
    val dedupKey: String get() = "$code|$stage|$messageKey"
}
