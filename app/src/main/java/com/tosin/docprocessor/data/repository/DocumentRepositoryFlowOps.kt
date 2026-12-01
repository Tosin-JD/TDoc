package com.tosin.docprocessor.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.tosin.docprocessor.data.diagnostics.ParseDiagnosticsReporter
import com.tosin.docprocessor.data.parser.ParserFactory
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.data.parser.text.PlainTextDocumentParser
import com.tosin.docprocessor.data.templates.TemplatePackageCopier
import com.tosin.docprocessor.data.writer.DocumentOutputFormatResolver
import com.tosin.docprocessor.data.writer.common.DocumentTemplateFactory
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.DiagnosticCode
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * File and SAF CRUD operations for [DocumentRepositoryImpl]. The facade owns the
 * injected dependencies; this collaborator performs the resulting flows and
 * document operations without changing their behaviour.
 */
internal class DocumentRepositoryFlowOps(
    private val context: Context,
    private val parserFactory: ParserFactory,
    private val exportAdapter: LegacyDocumentExportAdapter,
    private val parseDiagnosticsReporter: ParseDiagnosticsReporter,
    private val support: DocumentRepositorySupport,
    private val getFileName: suspend (Uri) -> String
) {
    /** Emits the document parsed from a local file path. */
    fun loadDocument(filePath: String): Flow<DocumentData> = flow {
        val file = File(filePath)
        if (!file.exists()) {
            throw IllegalArgumentException("File not found: $filePath")
        }
        val document = parseDocument(filePath)
        emit(document)
    }

    /** Writes a legacy document to its local file path. */
    fun saveDocument(document: DocumentData): Flow<Unit> = flow {
        val file = File(document.id.ifEmpty { document.filename })
        file.outputStream().use { outputStream ->
            val name = file.name.ifBlank { document.filename }
            val mimeType = DocumentOutputFormatResolver.resolve(name, MimeTypes.fromExtension(document.format))
            val parsed = exportAdapter.adapt(document.elements)
            support.writeDocument(parsed, mimeType, outputStream, document.elements)
        }
        emit(Unit)
    }

    /** Parses a local file into the legacy document model. */
    suspend fun parseDocument(filePath: String): DocumentData =
        withContext(Dispatchers.IO) {
            val file = File(filePath)
            val fileName = file.name
            val mimeType = MimeTypes.fromExtension(file.extension).orEmpty()
            val result = file.inputStream().use { inputStream -> parseStream(inputStream, mimeType) }

            DocumentData(
                id = file.absolutePath,
                filename = fileName,
                content = result.content,
                format = file.extension,
                diagnostics = result.diagnostics
            )
        }

    /** Creates a blank document at a SAF destination URI. */
    suspend fun createNewDocument(uri: Uri) {
        val fileName = getFileName(uri)
        val mimeType = DocumentOutputFormatResolver.resolve(fileName, context.contentResolver.getType(uri))
        context.contentResolver.openOutputStream(uri)?.use { outputStream ->
            support.writeDocument(DocumentTemplateFactory.createDefault(mimeType), mimeType, outputStream, emptyList())
        } ?: throw IllegalStateException("Could not open output stream for URI: $uri")
    }

    /** Copies a packaged template into a SAF destination URI. */
    suspend fun createDocumentFromTemplate(uri: Uri, template: DocumentTemplate) {
        TemplatePackageCopier.copyToUri(
            template = template,
            readAsset = { path -> context.assets.open(path).use { it.readBytes() } },
            openOutput = { context.contentResolver.openOutputStream(uri, "w") }
        )
    }

    /** Returns the provider-reported MIME type, or null when unavailable. */
    suspend fun getMimeType(uri: Uri): String? =
        runCatching { context.contentResolver.getType(uri) }.getOrNull()

    /** Renames a SAF document and returns the provider's updated URI. */
    suspend fun renameDocument(uri: Uri, newName: String): Uri =
        withContext(Dispatchers.IO) {
            DocumentsContract.renameDocument(context.contentResolver, uri, newName)
                ?: throw IllegalStateException("Provider did not return a URI for the renamed document")
        }

    suspend fun deleteDocument(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        DocumentsContract.deleteDocument(context.contentResolver, uri)
    }

    /** Moves a SAF document into a destination tree and returns its new URI. */
    suspend fun moveDocument(uri: Uri, destinationTreeUri: Uri): Uri =
        withContext(Dispatchers.IO) {
            val destinationDir = DocumentsContract.buildDocumentUriUsingTree(
                destinationTreeUri,
                DocumentsContract.getDocumentId(destinationTreeUri)
            )
            val path = DocumentsContract.findDocumentPath(context.contentResolver, uri)
                ?: throw IllegalStateException("Could not resolve the document's parent for move")
            val segments = path.path
            val parentId = segments.dropLast(1).lastOrNull() ?: path.rootId
            val sourceParent = DocumentsContract.buildDocumentUri(uri.authority!!, parentId)
            DocumentsContract.moveDocument(context.contentResolver, uri, sourceParent, destinationDir)
                ?: throw IllegalStateException("Provider did not return a URI for the moved document")
        }

    /** Creates a new document inside a SAF tree. */
    suspend fun createDocumentInTree(
        treeUri: Uri,
        displayName: String,
        mimeType: String
    ): Uri? = withContext(Dispatchers.IO) {
        val treeDocument = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getDocumentId(treeUri)
        )
        DocumentsContract.createDocument(context.contentResolver, treeDocument, mimeType, displayName)
    }

    /** Streams bytes from one SAF document to another, returning the byte count. */
    suspend fun copyDocument(sourceUri: Uri, destUri: Uri): Long =
        withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: throw IllegalStateException("Could not open source document: $sourceUri")
            input.use { source ->
                val output = context.contentResolver.openOutputStream(destUri, "w")
                    ?: throw IllegalStateException("Could not open destination document: $destUri")
                output.use { destination ->
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        destination.write(buffer, 0, read)
                        total += read
                    }
                    destination.flush()
                    total
                }
            }
        }

    private suspend fun parseStream(
        inputStream: java.io.InputStream,
        mimeType: String
    ): ParseResult {
        val bytes = inputStream.readBytes()
        val richParser = parserFactory.createRichParser(bytes, mimeType)
        val fallbackDiagnostics = mutableListOf<ParseDiagnostic>()
        if (richParser != null) {
            val result = runCatching {
                richParser.parseWithReport(java.io.ByteArrayInputStream(bytes))
            }.getOrElse { kotlin.Result.failure(it) }
            result.onSuccess { report ->
                val materialized = support.materializeResources(report)
                if (materialized.diagnostics.isNotEmpty()) {
                    parseDiagnosticsReporter.report(
                        materialized.sourceMimeType ?: mimeType,
                        materialized.diagnostics
                    )
                }
                return materialized
            }
            result.onFailure { failure ->
                // Never lose the reason rich parsing failed: record it for
                // diagnostics and surface a fidelity warning to the user
                // instead of silently degrading to the legacy/plain-text path.
                support.recordParseFailure(failure, mimeType)
                fallbackDiagnostics += richParserFallbackDiagnostic(failure)
                parseDiagnosticsReporter.report(mimeType, fallbackDiagnostics)
            }
        }
        val parser = parserFactory.createLegacyParser(mimeType)
        val content = parser?.parse(java.io.ByteArrayInputStream(bytes))?.getOrThrow()
            ?: PlainTextDocumentParser().parseWithReport(java.io.ByteArrayInputStream(bytes))
                .getOrNull()?.content
            ?: support.plainTextDocument(bytes.toString(Charsets.UTF_8))
        return ParseResult(content = content, diagnostics = fallbackDiagnostics)
    }

    /** Rich parse path: returns the full [ParseResult] with diagnostics and the legacy projection. */
    suspend fun parseStreamReport(bytes: ByteArray, mimeType: String): ParseResult {
        val parser = parserFactory.createRichParser(bytes, mimeType)
        val result = if (parser == null) {
            if (mimeType.startsWith("text/")) {
                PlainTextDocumentParser().parseWithReport(java.io.ByteArrayInputStream(bytes))
                    .getOrThrow()
            } else {
                ParseResult(content = support.plainTextDocument(bytes.toString(Charsets.UTF_8)))
            }
        } else {
            support.materializeResources(parser.parseWithReport(java.io.ByteArrayInputStream(bytes)).getOrThrow())
        }
        if (result.diagnostics.isNotEmpty()) {
            parseDiagnosticsReporter.report(result.sourceMimeType, result.diagnostics)
        }
        return result
    }

    private companion object {
        const val COPY_BUFFER_SIZE = 64 * 1024
    }
}

/**
 * User-visible warning emitted when the rich parser fails and the document is
 * opened through the legacy/plain-text fallback. Preserves the [ParseException]
 * context (part name, element) and the original failure message.
 */
internal fun richParserFallbackDiagnostic(failure: Throwable): ParseDiagnostic {
    val context = (failure as? ParseException)?.context
    val where = listOfNotNull(context?.fileName, context?.currentElement)
        .joinToString(separator = ", ")
        .ifBlank { null }
    val reason = failure.message?.takeIf { it.isNotBlank() }
    return ParseDiagnostic(
        severity = ParseDiagnostic.Severity.WARNING,
        message = buildString {
            append("The document could not be fully parsed")
            if (where != null) append(" in $where")
            if (reason != null) append(": $reason")
            append(". It was opened with reduced fidelity.")
        },
        packagePart = context?.fileName,
        construct = "rich-parser-fallback",
        code = DiagnosticCode.OTHER
    )
}
