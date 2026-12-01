package com.tosin.docprocessor.data.parser.text

import com.tosin.docprocessor.data.parser.DocumentParser
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.exception.ParseErrorContext
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.data.writer.common.DocumentTemplateFactory
import com.tosin.docprocessor.domain.document.CompatibilityLevel
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/**
 * Plain-text document parser (`.txt`, `.md`, `.log`, `.csv`, and other
 * text MIME payloads). Produces a real [ParsedDocument]: one
 * [BlockNode.Paragraph] per line, default Normal styles, and an A4 section so
 * the document is editable and saveable like any other import.
 *
 * Line splitting happens here (not in [PlainTextDecoder], which returns raw
 * newlines). CRLF, LF, and lone CR are all treated as line breaks. A single
 * trailing newline is a paragraph mark, not an extra empty paragraph:
 * `"a\n"` → one paragraph, `"a\n\n"` → two.
 */
class PlainTextDocumentParser(
    private val decoder: PlainTextDecoder = PlainTextDecoder
) : DocumentParser {

    override suspend fun parse(inputStream: InputStream): Result<List<DocumentElement>> =
        parseWithReport(inputStream).map { it.content }

    override suspend fun parseWithReport(inputStream: InputStream): Result<ParseResult> =
        withContext(Dispatchers.IO) {
            runCatching { parseBytes(inputStream.readBytes()) }
        }

    fun parseBytes(bytes: ByteArray): ParseResult {
        if (bytes.size > MAX_TXT_BYTES) {
            throw ParseException(
                "Text document exceeds the ${MAX_TXT_BYTES / (1024 * 1024)} MB size limit",
                ParseErrorContext(currentElement = "Signature")
            )
        }

        val decoded = decoder.decode(bytes)
        val diagnostics = decoded.warnings.map { warning ->
            ParseDiagnostic(
                severity = ParseDiagnostic.Severity.INFO,
                message = warning,
                construct = "Encoding"
            )
        }.toMutableList()

        if (decoded.looksBinary) {
            diagnostics += ParseDiagnostic(
                severity = ParseDiagnostic.Severity.ERROR,
                message = "This doesn't look like a text file.",
                construct = "Encoding"
            )
            val document = ParsedDocument(
                sourceFormat = SourceFormat.TXT,
                diagnostics = diagnostics.toList()
            )
            return ParseResult(
                document = document,
                content = emptyList(),
                diagnostics = diagnostics.toList(),
                compatibility = CompatibilityLevel.UNSUPPORTED_WITH_WARNING,
                sourceMimeType = MimeTypes.PLAIN_TEXT
            )
        }

        val lines = splitLines(decoded.text)
        var lineTruncated = false
        val styles = DocumentTemplateFactory.defaultStyles()
        val blocks = lines.map { raw ->
            val line = if (raw.length > MAX_LINE_CHARS) {
                lineTruncated = true
                raw.substring(0, MAX_LINE_CHARS)
            } else {
                raw
            }
            BlockNode.Paragraph(
                inlines = listOf(InlineNode.Text(line)),
                style = styles.defaultParagraphStyle
            )
        }
        if (lineTruncated) {
            diagnostics += ParseDiagnostic(
                severity = ParseDiagnostic.Severity.WARNING,
                message = "Some lines longer than $MAX_LINE_CHARS characters were truncated.",
                construct = "Content"
            )
        }

        val document = ParsedDocument(
            blocks = blocks,
            styles = styles,
            sections = listOf(DocumentTemplateFactory.defaultSection()),
            sourceFormat = SourceFormat.TXT,
            diagnostics = diagnostics.toList()
        )
        return ParseResult(
            document = document,
            content = LegacyElementAdapter().adapt(document),
            diagnostics = diagnostics.toList(),
            compatibility = document.compatibility,
            sourceMimeType = MimeTypes.PLAIN_TEXT
        )
    }

    companion object {
        /** Upper bound for plain-text input; larger files are rejected before decoding. */
        const val MAX_TXT_BYTES = 64 * 1024 * 1024

        /** Lines longer than this are truncated with a warning. */
        const val MAX_LINE_CHARS = 100_000

        private val LINE_BREAK = Regex("\\r\\n|\\r|\\n")

        /**
         * Splits on CRLF/LF/CR. A single trailing line break is a paragraph
         * mark and does not create a phantom empty paragraph; additional
         * trailing breaks do (each is an empty paragraph, matching Word).
         */
        internal fun splitLines(text: String): List<String> {
            val parts = text.split(LINE_BREAK)
            return if (parts.size > 1 && parts.last().isEmpty()) parts.dropLast(1) else parts
        }
    }
}
