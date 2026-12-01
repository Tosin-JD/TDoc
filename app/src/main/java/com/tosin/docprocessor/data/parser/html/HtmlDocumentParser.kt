package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.data.parser.DocumentParser
import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.exception.ParseErrorContext
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.InputStream

/**
 * HTML5 → [ParsedDocument] importer (WF-A7).
 *
 * Uses jsoup's HTML5 parser (pure Java, no network) to build a DOM, then maps
 * the common document subset — headings, paragraphs, inline formatting, lists,
 * links, images, tables, rules — into the rich model via [HtmlDomMapper] and
 * [HtmlInlineMapper]. jsoup handles malformed markup and character-encoding
 * detection (`<meta charset>`, BOM, UTF-16); this parser never throws on bad
 * HTML — anything dropped is reported through diagnostics.
 *
 * The parser is pure: it parses strings only and never calls `Jsoup.connect()`.
 * Remote images are never fetched; `data:` URIs are decoded into resources.
 */
class HtmlDocumentParser : DocumentParser {

    override suspend fun parse(inputStream: InputStream): Result<List<DocumentElement>> =
        parseWithReport(inputStream).map { it.content }

    override suspend fun parseWithReport(inputStream: InputStream): Result<ParseResult> =
        withContext(Dispatchers.IO) {
            runCatching { parseBytes(inputStream.readBytes()) }
        }

    fun parseBytes(bytes: ByteArray): ParseResult {
        if (bytes.size > MAX_HTML_BYTES) {
            throw ParseException(
                "HTML document exceeds the ${MAX_HTML_BYTES / (1024 * 1024)} MB size limit",
                ParseErrorContext(currentElement = "Signature")
            )
        }

        val diagnostics = DiagnosticsCollector(MimeTypes.HTML)
        // charsetName = null → jsoup detects the encoding from BOM /
        // <meta charset> / content sniffing. baseUri = "" keeps relative
        // links and image srcs unresolved (no accidental network).
        val document = Jsoup.parse(java.io.ByteArrayInputStream(bytes), null, "")

        val ctx = HtmlParseContext(diagnostics)
        val body = document.body() ?: document
        val blocks = HtmlDomMapper(ctx).mapBlocks(body)
        ctx.finish()

        val parsed = ParsedDocument(
            blocks = blocks,
            metadata = extractMetadata(document),
            resources = ctx.resources,
            sourceFormat = SourceFormat.HTML,
            diagnostics = diagnostics.diagnostics,
            compatibility = diagnostics.compatibilityLevel()
        )
        return ParseResult(
            document = parsed,
            content = LegacyElementAdapter().adapt(parsed),
            diagnostics = diagnostics.diagnostics,
            compatibility = parsed.compatibility,
            sourceMimeType = MimeTypes.HTML
        )
    }

    // -----------------------------------------------------------------------------------------
    // Metadata
    // -----------------------------------------------------------------------------------------

    private fun extractMetadata(document: org.jsoup.nodes.Document): DocumentMetadata {
        val head = document.head()
        val meta = mutableMapOf<String, String>()
        var creator: String? = null
        var description: String? = null
        var subject: String? = null
        head?.select("meta")?.forEach { el ->
            val key = el.attr("name").ifEmpty { el.attr("property") }.trim()
            val content = el.attr("content").trim()
            if (key.isEmpty() || content.isEmpty()) return@forEach
            when (key.lowercase()) {
                "author" -> creator = content
                "description" -> description = content
                "subject" -> subject = content
                else -> meta[key] = content
            }
        }
        return DocumentMetadata(
            title = document.title().trim().ifEmpty { null },
            subject = subject,
            creator = creator,
            description = description,
            raw = meta
        )
    }

    companion object {
        /** Upper bound for HTML input; larger files are rejected before parsing. */
        const val MAX_HTML_BYTES = 32 * 1024 * 1024

        fun fromBytes(bytes: ByteArray): HtmlDocumentParser = HtmlDocumentParser()
    }
}
