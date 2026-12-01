package com.tosin.docprocessor.data.diagnostics

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Local-only, opt-in diagnostic store (WF-U14).
 *
 * Reports are written as JSON lines to `filesDir/diagnostics/reports.jsonl`.
 * The file is bounded by both report count and byte budget: when a write would
 * exceed either limit, the oldest lines are rotated out. Repeated non-fatal
 * events with the same `(code, stage, messageKey)` are collapsed inside a time
 * window so a hot loop cannot fill storage. Fatal events are never deduplicated.
 *
 * All access is synchronized because fatal reports are written from arbitrary
 * crashing threads while the settings screen reads on the main thread.
 */
class LocalFileCrashReporter(
    private val directory: File,
    private val maxReports: Int = DEFAULT_MAX_REPORTS,
    private val maxTotalBytes: Long = DEFAULT_MAX_TOTAL_BYTES,
    private val dedupWindowMillis: Long = DEFAULT_DEDUP_WINDOW_MILLIS,
    private val clock: () -> Long = System::currentTimeMillis
) : CrashReporter {

    private val lock = Any()
    private val lastNonFatal = HashMap<String, Long>()
    private var appVersion: String = "unknown"

    private val reportFile: File get() = File(directory, REPORT_FILE_NAME)
    private val tempFile: File get() = File(directory, "$REPORT_FILE_NAME.tmp")

    override fun initialize(appVersion: String) {
        synchronized(lock) {
            this.appVersion = DiagnosticRedactor.redact(appVersion).ifBlank { "unknown" }
            runCatching { if (!directory.exists()) directory.mkdirs() }
        }
    }

    override fun recordNonFatal(event: DiagnosticEvent) {
        val safe = DiagnosticRedactor.redactEvent(event)
        synchronized(lock) {
            val now = clock()
            val previous = lastNonFatal[safe.dedupKey]
            val isDuplicate = previous != null && now >= previous && now - previous < dedupWindowMillis
            if (!isDuplicate) {
                if (lastNonFatal.size > MAX_TRACKED_DEDUP_KEYS) {
                    lastNonFatal.entries.removeAll { now < it.value || now - it.value >= dedupWindowMillis }
                }
                lastNonFatal[safe.dedupKey] = now
                appendUnlocked(safe.copy(appVersion = appVersion))
            }
        }
    }

    override fun recordFatal(event: DiagnosticEvent) {
        val safe = DiagnosticRedactor.redactEvent(event).copy(appVersion = appVersion)
        synchronized(lock) { appendUnlocked(safe) }
    }

    override fun reports(): List<DiagnosticEvent> = synchronized(lock) {
        readLinesUnlocked().asReversed().mapNotNull(::decode)
    }

    override fun clear() {
        synchronized(lock) {
            lastNonFatal.clear()
            runCatching {
                if (reportFile.exists()) reportFile.delete()
                if (tempFile.exists()) tempFile.delete()
            }
        }
    }

    override fun exportReport(destination: ReportDestination): Boolean = synchronized(lock) {
        try {
            readLinesUnlocked().asReversed().forEach(destination::writeLine)
            true
        } catch (ignored: Exception) {
            false
        }
    }

    private fun appendUnlocked(event: DiagnosticEvent) {
        try {
            if (!directory.exists() && !directory.mkdirs()) return
            val lines = readLinesUnlocked().toMutableList()
            lines.add(encode(event))
            writeLinesUnlocked(bounded(lines))
        } catch (ignored: IOException) {
            // Diagnostics must never break the app or the crash path.
        } catch (ignored: SecurityException) {
            // App-private storage may be unavailable in restricted profiles.
        }
    }

    /** Keeps the newest events within both budgets. */
    private fun bounded(lines: List<String>): List<String> {
        var kept = lines.takeLast(maxReports.coerceAtLeast(1))
        var bytes = kept.sumOf { it.toByteArray(Charsets.UTF_8).size.toLong() + 1L }
        val budget = maxTotalBytes.coerceAtLeast(1L)
        while (bytes > budget && kept.isNotEmpty()) {
            bytes -= kept.first().toByteArray(Charsets.UTF_8).size.toLong() + 1L
            kept = kept.drop(1)
        }
        return kept
    }

    private fun readLinesUnlocked(): List<String> = try {
        if (reportFile.exists()) reportFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
        else emptyList()
    } catch (ignored: IOException) {
        emptyList()
    }

    private fun writeLinesUnlocked(lines: List<String>) {
        if (lines.isEmpty()) {
            if (reportFile.exists()) reportFile.delete()
            return
        }
        tempFile.bufferedWriter(Charsets.UTF_8).use { writer ->
            lines.forEach { line ->
                writer.write(line)
                writer.newLine()
            }
        }
        if (!tempFile.renameTo(reportFile)) {
            // Some filesystems refuse an atomic rename over an existing file.
            if (reportFile.exists()) reportFile.delete()
            if (!tempFile.renameTo(reportFile)) tempFile.delete()
        }
    }

    private fun encode(event: DiagnosticEvent): String = JSONObject().apply {
        put("kind", event.kind.name)
        put("code", event.code)
        put("stage", event.stage.name)
        put("messageKey", event.messageKey)
        put("stackTrace", event.stackTrace)
        put("timestamp", event.timestamp)
        put("appVersion", event.appVersion)
        put(
            "extra",
            JSONObject().apply { event.extra.forEach { (key, value) -> put(key, value) } }
        )
    }.toString()

    private fun decode(line: String): DiagnosticEvent? = try {
        val json = JSONObject(line)
        val extras = json.optJSONObject("extra")
        val extra = LinkedHashMap<String, String>()
        if (extras != null) {
            val keys = extras.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                extra[key] = extras.optString(key, "")
            }
        }
        DiagnosticEvent(
            kind = DiagnosticEvent.Kind.valueOf(json.getString("kind")),
            code = json.getString("code"),
            stage = DiagnosticEvent.Stage.valueOf(json.getString("stage")),
            messageKey = json.getString("messageKey"),
            stackTrace = json.getString("stackTrace"),
            timestamp = json.getLong("timestamp"),
            appVersion = json.getString("appVersion"),
            extra = extra
        )
    } catch (ignored: JSONException) {
        null
    } catch (ignored: IllegalArgumentException) {
        null
    }

    private companion object {
        const val REPORT_FILE_NAME = "reports.jsonl"
        const val DEFAULT_MAX_REPORTS = 50
        const val DEFAULT_MAX_TOTAL_BYTES = 1_000_000L
        const val DEFAULT_DEDUP_WINDOW_MILLIS = 60_000L
        const val MAX_TRACKED_DEDUP_KEYS = 256
    }
}
