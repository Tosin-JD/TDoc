package com.tosin.docprocessor.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.diagnostics.NoopCrashReporter
import com.tosin.docprocessor.data.diagnostics.ParseDiagnosticsReporter
import com.tosin.docprocessor.data.parser.DocumentFormatResolver
import com.tosin.docprocessor.data.parser.ParserFactory
import com.tosin.docprocessor.data.parser.text.PlainTextDocumentParser
import com.tosin.docprocessor.data.writer.DocumentOutputFormatResolver
import com.tosin.docprocessor.data.writer.WriterFactory
import com.tosin.docprocessor.domain.document.AtomicWritePolicy
import com.tosin.docprocessor.domain.document.CompatibilityLevel
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentFormat
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import java.io.ByteArrayOutputStream
import javax.inject.Inject

/**
 * SAF-backed [DocumentRepository] implementation.
 *
 * URI reads/writes and MIME heuristics stay on the facade; file flows, SAF CRUD
 * and diagnostics/resource support are delegated to private collaborators.
 */
class DocumentRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val parserFactory: ParserFactory,
    private val writerFactory: WriterFactory,
    private val parseDiagnosticsReporter: ParseDiagnosticsReporter = ParseDiagnosticsReporter.Noop,
    private val crashReporter: CrashReporter = NoopCrashReporter
) : DocumentRepository {

    private val support = DocumentRepositorySupport(context, writerFactory, crashReporter)
    private val flowOps = DocumentRepositoryFlowOps(
        context = context,
        parserFactory = parserFactory,
        parseDiagnosticsReporter = parseDiagnosticsReporter,
        support = support,
        getFileName = { uri -> getFileName(uri) }
    )

    /** Reads and parses a document from a SAF URI with full diagnostics. */
    override suspend fun readDocumentFromUri(uri: Uri): ParseResult {
        val contentResolver = context.contentResolver
        val fileName = getFileName(uri)
        val reportedMime = contentResolver.getType(uri)

        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return ParseResult(
                content = support.plainTextDocument("Failed to open file"),
                diagnostics = listOf(
                    ParseDiagnostic(
                        severity = ParseDiagnostic.Severity.ERROR,
                        message = "Could not open file: $uri"
                    )
                )
            )

        // Pass a 1 KB prefix: PDF detection tolerates a junk header offset, and
        // ZIP/CFB signatures only inspect the first few bytes anyway.
        val magic = bytes.copyOfRange(0, minOf(bytes.size, MAGIC_PREFIX_LENGTH))
        val isZip = DocumentFormatResolver.isZipPackage(magic)
        val zipEntries = if (isZip) DocumentFormatResolver.sniffZipEntries(bytes) else null
        val format = DocumentFormatResolver.resolve(
            fileName = fileName,
            reportedMime = reportedMime,
            magic = magic,
            zipEntries = zipEntries,
            odfMimetype = if (isZip) DocumentFormatResolver.sniffMimetypeValue(bytes) else null
        )

        if (format == DocumentFormat.ODF_OTHER) {
            return ParseResult(
                diagnostics = listOf(
                    ParseDiagnostic(
                        severity = ParseDiagnostic.Severity.ERROR,
                        message = "This ODF document ($fileName) is not a text document " +
                                "(for example a spreadsheet or presentation) and cannot be opened."
                    )
                ),
                compatibility = CompatibilityLevel.UNSUPPORTED_WITH_WARNING
            )
        }

        val resolvedMime = DocumentFormatResolver.mimeTypeFor(format)
        if (resolvedMime != null) {
            return runCatching { flowOps.parseStreamReport(bytes, resolvedMime) }
                .getOrElse { failure ->
                    support.recordParseFailure(failure, fileName)
                    ParseResult(
                        diagnostics = listOf(
                            ParseDiagnostic(
                                severity = ParseDiagnostic.Severity.ERROR,
                                message = failure.message ?: "Failed to parse document"
                            )
                        ),
                        compatibility = CompatibilityLevel.UNSUPPORTED_WITH_WARNING,
                        sourceMimeType = sourceMimeFor(fileName, reportedMime, resolvedMime)
                    )
                }.let { result ->
                    val withMime = if (result.sourceMimeType != null) result
                    else result.copy(sourceMimeType = sourceMimeFor(fileName, reportedMime, resolvedMime))
                    val withXhtml = if (reportedMime?.substringBefore(';')?.trim()?.lowercase() == "application/xhtml+xml") {
                        withMime.copy(
                            diagnostics = withMime.diagnostics + ParseDiagnostic(
                                severity = ParseDiagnostic.Severity.INFO,
                                message = "XHTML document was parsed as HTML."
                            )
                        )
                    } else withMime
                    withMarkdownHint(withXhtml, fileName)
                }
        }

        // Not an openable office package. Genuine text still opens as a plain
        // document; binary content is rejected with a diagnostic instead of being
        // dumped into the editor as mojibake.
        return if (isTextual(fileName, reportedMime, bytes)) {
            parsePlainTextReport(bytes)
        } else {
            ParseResult(
                diagnostics = listOf(
                    ParseDiagnostic(
                        severity = ParseDiagnostic.Severity.ERROR,
                        message = "Unsupported or invalid document format: $fileName"
                    )
                ),
                compatibility = CompatibilityLevel.UNSUPPORTED_WITH_WARNING
            )
        }
    }

    /**
     * Variant-aware MIME for recents: `.docm`/`.dotx`/`.dotm` must not collapse
     * to the plain DOCX MIME or they would reopen/save under the wrong type.
     */
    private fun sourceMimeFor(fileName: String, reportedMime: String?, resolvedMime: String?): String? {
        if (resolvedMime == null) return reportedMime?.takeIf { it.isNotBlank() }
        if (resolvedMime != MimeTypes.DOCX) return resolvedMime
        val ext = fileName.substringAfterLast('.', "").lowercase()
        MimeTypes.fromExtension(ext)?.takeIf { it != MimeTypes.DOCX }?.let { return it }
        val mime = reportedMime?.substringBefore(';')?.trim()?.lowercase()
        return if (mime in OOXML_VARIANT_MIMES) mime else resolvedMime
    }

    private fun isTextual(fileName: String, reportedMime: String?, bytes: ByteArray): Boolean {
        val mime = reportedMime?.lowercase().orEmpty()
        if (mime.startsWith("text/") || mime == "application/json") return true
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return extension in TEXT_EXTENSIONS && bytes.none { it == 0.toByte() }
    }

    /** Markdown renders as plain text for now; tell the user it isn't rendered. */
    private fun withMarkdownHint(result: ParseResult, fileName: String): ParseResult {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        if (extension !in MARKDOWN_EXTENSIONS) return result
        return result.copy(
            diagnostics = result.diagnostics + ParseDiagnostic(
                severity = ParseDiagnostic.Severity.INFO,
                message = "Markdown file opened as plain text; formatting is not rendered."
            )
        )
    }

    /** Fallback text path: runs the real parser so paragraphs/encoding behave like TXT imports. */
    private suspend fun parsePlainTextReport(bytes: ByteArray): ParseResult =
        PlainTextDocumentParser().parseWithReport(java.io.ByteArrayInputStream(bytes))
            .getOrElse {
                ParseResult(content = support.plainTextDocument(bytes.toString(Charsets.UTF_8)))
            }

    /** Writes the parsed document back to its SAF URI. */
    override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) {
        saveDocumentToUriReporting(uri, document)
    }

    /** Writes [document] to [uri] and reports whether the replace was atomic. */
    override suspend fun saveDocumentToUriReporting(
        uri: Uri,
        document: ParsedDocument
    ): AtomicWritePolicy.Report {
        try {
            val fileName = getFileName(uri)
            val mimeType = DocumentOutputFormatResolver.resolve(fileName, context.contentResolver.getType(uri))
            // Generate and validate entirely in memory: a writer/validation failure
            // must not truncate the user's existing file (WF-A27).
            val rendered = ByteArrayOutputStream()
            support.writeDocument(document, mimeType, rendered)
            val bytes = rendered.toByteArray()
            val stagedUri = stageForAtomicReplace(uri, fileName, mimeType, bytes)
            val strategy = AtomicWritePolicy.chooseStrategy(
                siblingStagingSupported = stagedUri != null,
                // Non-destructive probe: opening "rw" must not truncate. The
                // bytes were already rendered/validated in memory above.
                hasWritableStream = runCatching {
                    context.contentResolver.openFileDescriptor(uri, "rw")?.use { }
                }.getOrNull() != null
            )
            when (strategy) {
                AtomicWritePolicy.Strategy.SIBLING_STAGE_AND_SWAP -> {
                    val renamed = flowOps.renameDocument(stagedUri!!, fileName)
                    try {
                        if (!flowOps.deleteDocument(uri)) {
                            flowOps.deleteDocument(renamed)
                            throw IllegalStateException("Provider could not replace the original document")
                        }
                    } catch (failure: Exception) {
                        runCatching { flowOps.deleteDocument(renamed) }
                        throw failure
                    }
                }

                AtomicWritePolicy.Strategy.TRUNCATE_IN_PLACE -> {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { outputStream ->
                        outputStream.write(bytes)
                    } ?: throw IllegalStateException("Could not open output stream for URI: $uri")
                }

                AtomicWritePolicy.Strategy.REJECT ->
                    throw IllegalStateException("This location cannot be written to: $uri")
            }
            return AtomicWritePolicy.Report(strategy)
        } catch (failure: Exception) {
            support.recordExportFailure(failure)
            throw failure
        }
    }

    override suspend fun deleteDocument(uri: Uri): Boolean = flowOps.deleteDocument(uri)

    /** Writes beside the target and returns the completed temporary document. */
    private suspend fun stageForAtomicReplace(
        target: Uri,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): Uri? {
        val parent = runCatching { DocumentsContract.findDocumentPath(context.contentResolver, target) }
            .getOrNull() ?: return null
        val parentId = parent.path.dropLast(1).lastOrNull() ?: parent.rootId
        val parentUri = DocumentsContract.buildDocumentUri(target.authority, parentId)
        val tempName = ".${fileName}.${java.util.UUID.randomUUID()}.tmp"
        val tempUri = runCatching {
            DocumentsContract.createDocument(context.contentResolver, parentUri, mimeType, tempName)
        }.getOrNull() ?: return null
        try {
            context.contentResolver.openOutputStream(tempUri, "w")?.use { it.write(bytes) }
                ?: throw IllegalStateException("Could not write staged document")
            return tempUri
        } catch (failure: Exception) {
            runCatching { flowOps.deleteDocument(tempUri) }
            throw failure
        }
    }

    /** Best-effort display name for a SAF URI. */
    override suspend fun getFileName(uri: Uri): String {
        var name = ""
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1 && cursor.moveToFirst()) {
                    name = cursor.getString(nameIndex)
                }
            }
        }
        if (name.isBlank()) {
            name = uri.lastPathSegment?.substringAfterLast('/') ?: "Untitled"
        }
        return name
    }

    /** Best-effort byte size for a SAF URI. */
    override suspend fun getFileSize(uri: Uri): Long {
        val columnSize = runCatching {
            context.contentResolver.query(
                uri, arrayOf(OpenableColumns.SIZE), null, null, null
            )?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index != -1 && cursor.moveToFirst() && !cursor.isNull(index)) {
                    cursor.getLong(index)
                } else {
                    null
                }
            }
        }.getOrNull()
        if (columnSize != null && columnSize > 0) return columnSize
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull()?.takeIf { it > 0 } ?: 0L
    }

    /** Parses a local file into the legacy document model. */
    override suspend fun parseDocument(filePath: String): DocumentData = flowOps.parseDocument(filePath)

    /** Creates a blank document at a SAF destination URI. */
    override suspend fun createNewDocument(uri: Uri) = flowOps.createNewDocument(uri)

    /** Copies a packaged template into a SAF destination URI. */
    override suspend fun createDocumentFromTemplate(uri: Uri, template: DocumentTemplate) =
        flowOps.createDocumentFromTemplate(uri, template)

    /** Returns the provider-reported MIME type, or null when unavailable. */
    override suspend fun getMimeType(uri: Uri): String? = flowOps.getMimeType(uri)

    /** Renames a SAF document and returns the provider's updated URI. */
    override suspend fun renameDocument(uri: Uri, newName: String): Uri =
        flowOps.renameDocument(uri, newName)

    /** Moves a SAF document into a destination tree and returns its new URI. */
    override suspend fun moveDocument(uri: Uri, destinationTreeUri: Uri): Uri =
        flowOps.moveDocument(uri, destinationTreeUri)

    /** Creates a new document inside a SAF tree. */
    override suspend fun createDocumentInTree(
        treeUri: Uri,
        displayName: String,
        mimeType: String
    ): Uri? = flowOps.createDocumentInTree(treeUri, displayName, mimeType)

    /** Streams bytes between SAF documents and returns the byte count. */
    override suspend fun copyDocument(sourceUri: Uri, destUri: Uri): Long =
        flowOps.copyDocument(sourceUri, destUri)

    private companion object {
        const val MAGIC_PREFIX_LENGTH = 1024

        /** OOXML word-processing variant MIMEs that still parse as DOCX (lowercase). */
        private val OOXML_VARIANT_MIMES = setOf(
            MimeTypes.DOCM.lowercase(), MimeTypes.DOTX.lowercase(), MimeTypes.DOTM.lowercase(),
            "application/vnd.openxmlformats-officedocument.wordprocessingml.template.main+xml"
        )
        val TEXT_EXTENSIONS = setOf("txt", "md", "markdown", "csv", "log")
        val MARKDOWN_EXTENSIONS = setOf("md", "markdown")
    }
}
