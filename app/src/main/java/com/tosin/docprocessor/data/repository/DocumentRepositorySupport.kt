package com.tosin.docprocessor.data.repository

import android.content.Context
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.writer.WriterFactory
import com.tosin.docprocessor.data.writer.txt.PlainTextExporter
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentElement
import java.io.File
import java.io.OutputStream

/**
 * Diagnostics, resource materialisation and write helpers shared by the
 * repository facade and its flow-based document operations.
 */
internal class DocumentRepositorySupport(
    private val context: Context,
    private val writerFactory: WriterFactory,
    private val crashReporter: CrashReporter
) {
    /** Records an unclassified parse failure with the offending part name. */
    fun recordParseFailure(failure: Throwable, part: String?) {
        recordNonFatal(
            code = "PARSE_UNCLASSIFIED_ERROR",
            stage = DiagnosticEvent.Stage.PARSE,
            messageKey = "parse.failed",
            failure = failure,
            extra = part?.let { mapOf("packagePart" to it) } ?: emptyMap()
        )
    }

    /** Records a failed document write. */
    fun recordExportFailure(failure: Throwable) = recordNonFatal(
        code = "SAVE_FAILED",
        stage = DiagnosticEvent.Stage.EXPORT,
        messageKey = "document.save.failed",
        failure = failure
    )

    private fun recordNonFatal(
        code: String,
        stage: DiagnosticEvent.Stage,
        messageKey: String,
        failure: Throwable,
        extra: Map<String, String> = emptyMap()
    ): Unit {
        runCatching {
            crashReporter.recordNonFatal(
                DiagnosticEvent(
                    kind = DiagnosticEvent.Kind.NON_FATAL,
                    code = code,
                    stage = stage,
                    messageKey = messageKey,
                    stackTrace = runCatching { failure.stackTraceToString() }.getOrDefault(failure.toString()),
                    timestamp = System.currentTimeMillis(),
                    appVersion = "unknown",
                    extra = extra
                )
            )
        }
    }

    /**
     * Writes parsed resource bytes to the app cache so image renderers can load
     * them by file path, then remaps [DocumentElement.Image] source URIs to those
     * files. Logical URIs are preserved in the rich [ParseResult.document]; only
     * the temporary legacy projection is rewritten.
     */
    fun materializeResources(result: ParseResult): ParseResult {
        if (result.document.resources.isEmpty()) return result
        val cacheDir = File(context.cacheDir, "media").apply { mkdirs() }
        val pathById = result.document.resources.mapValues { (id, resource) ->
            resource.bytes?.let { bytes ->
                val file = File(cacheDir, id.map { if (it == '/') '_' else it }.joinToString(""))
                if (!file.exists()) file.writeBytes(bytes)
                file.absolutePath
            }
        }
        if (pathById.values.none { it != null }) return result
        val remapped = result.content.map { element ->
            if (element is DocumentElement.Image) {
                pathById[element.sourceUri]?.let { element.copy(sourceUri = it) } ?: element
            } else {
                element
            }
        }
        return result.copy(content = remapped)
    }

    /** Creates the single-paragraph legacy document used for plain text fallbacks. */
    fun plainTextDocument(text: String): List<DocumentElement> =
        listOf(DocumentElement.Paragraph(spans = listOf(TextSpan(text = text))))

    /** Writes a parsed document through its format writer or the text fallback. */
    suspend fun writeDocument(
        document: ParsedDocument,
        mimeType: String,
        outputStream: OutputStream,
        plainTextContent: List<DocumentElement>? = null
    ) {
        val writer = writerFactory.createWriter(mimeType)
        if (writer != null) {
            writer.write(document, outputStream)
        } else if (mimeType.startsWith("text/")) {
            outputStream.writer(Charsets.UTF_8).apply {
                write(PlainTextExporter.export(document, plainTextContent))
                flush()
            }
        } else {
            throw IllegalArgumentException("Unsupported output format: $mimeType")
        }
    }
}
