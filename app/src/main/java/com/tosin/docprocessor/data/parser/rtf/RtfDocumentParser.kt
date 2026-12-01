package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.data.parser.DocumentParser
import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.exception.ParseErrorContext
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/**
 * Pure-Kotlin RTF 1.x parser producing a
 * [com.tosin.docprocessor.domain.document.model.ParsedDocument].
 *
 * This class is the format adapter only: it validates the input, runs
 * [RtfParser] and projects the resulting [RtfModel] through [RtfModelMapper].
 * Parsing itself is split across the sink, destination, section and word
 * modules in this package.
 */
class RtfDocumentParser : DocumentParser {

    override suspend fun parse(inputStream: InputStream): Result<List<DocumentElement>> =
        parseWithReport(inputStream).map { it.content }

    override suspend fun parseWithReport(inputStream: InputStream): Result<ParseResult> =
        withContext(Dispatchers.IO) {
            runCatching { parseBytes(inputStream.readBytes()) }
        }

    fun parseBytes(bytes: ByteArray): ParseResult {
        if (bytes.size > MAX_RTF_BYTES) {
            throw ParseException(
                "RTF document exceeds the ${MAX_RTF_BYTES / (1024 * 1024)} MB size limit",
                ParseErrorContext(currentElement = "Signature")
            )
        }
        if (!hasRtfSignature(bytes)) {
            throw ParseException(
                "Not an RTF document (missing {\\rtf signature)",
                ParseErrorContext(currentElement = "Signature")
            )
        }
        val diagnostics = DiagnosticsCollector(MimeTypes.RTF)
        val model = RtfParser(bytes, diagnostics).parse()
        val parsed = RtfModelMapper.toParsedDocument(model, diagnostics.diagnostics)
        val result = parsed.copy(
            diagnostics = diagnostics.diagnostics,
            compatibility = diagnostics.compatibilityLevel()
        )
        return ParseResult(
            document = result,
            content = LegacyElementAdapter().adapt(result),
            diagnostics = diagnostics.diagnostics,
            compatibility = result.compatibility,
            sourceMimeType = MimeTypes.RTF
        )
    }

    companion object {
        /** Upper bound for RTF input; larger files are rejected before parsing. */
        const val MAX_RTF_BYTES = 64 * 1024 * 1024

        fun fromBytes(bytes: ByteArray): RtfDocumentParser = RtfDocumentParser()

        /** Cheap signature check: optional BOM/whitespace then `{"\rtf` (any case). */
        fun hasRtfSignature(bytes: ByteArray): Boolean {
            var i = 0
            val n = minOf(bytes.size, 256)
            if (n >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() &&
                bytes[2] == 0xBF.toByte()
            ) {
                i = 3
            }
            while (i < n && bytes[i] <= ' '.code.toByte()) i++
            if (i + 5 > n) return false
            if (bytes[i] != '{'.code.toByte() || bytes[i + 1] != '\\'.code.toByte()) return false
            return String(bytes, i + 2, 3, Charsets.US_ASCII).equals("rtf", ignoreCase = true)
        }
    }
}
