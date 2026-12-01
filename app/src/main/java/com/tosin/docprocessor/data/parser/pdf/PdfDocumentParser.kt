package com.tosin.docprocessor.data.parser.pdf

import com.tosin.docprocessor.data.parser.DocumentFormatResolver
import com.tosin.docprocessor.data.parser.DocumentParser
import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.common.ResourceCollector
import com.tosin.docprocessor.data.parser.exception.ParseErrorContext
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/**
 * Opens a `.pdf` as a faithful, read-only document: every page is rasterized
 * to a PNG [com.tosin.docprocessor.domain.document.model.Resource] and emitted
 * as a [BlockNode.Figure] in page order. PDF content streams are not
 * re-editable source, so the result is always marked `readOnly` — the user can
 * view, annotate-on-top later, and Save As to DOCX/ODT (page images embed
 * like any other image).
 *
 * Rendering is eager but bounded: at most [maxPages] pages and
 * [maxTotalPngBytes] of PNG output; beyond either cap a WARNING diagnostic is
 * recorded and the remaining pages are skipped.
 */
class PdfDocumentParser(
    private val rendererFactory: (ByteArray) -> PdfPageRenderer,
    private val maxPages: Int = MAX_PDF_PAGES,
    private val maxTotalPngBytes: Long = MAX_TOTAL_PNG_BYTES
) : DocumentParser {

    override suspend fun parse(inputStream: InputStream): Result<List<DocumentElement>> =
        parseWithReport(inputStream).map { it.content }

    override suspend fun parseWithReport(inputStream: InputStream): Result<ParseResult> =
        withContext(Dispatchers.IO) {
            runCatching { parsePdf(inputStream.readBytes()) }
        }

    fun parsePdf(bytes: ByteArray): ParseResult {
        if (!DocumentFormatResolver.isPdfPackage(bytes)) {
            throw ParseException(
                "Not a PDF document: missing %PDF- header",
                ParseErrorContext(currentElement = "Signature")
            )
        }

        val diagnostics = DiagnosticsCollector("application/pdf")
        val renderer = rendererFactory(bytes)
        try {
            val pageCount = renderer.pageCount
            if (pageCount <= 0) {
                throw ParseException(
                    "PDF contains no pages",
                    ParseErrorContext(currentElement = "Pages")
                )
            }

            val renderedPages = minOf(pageCount, maxPages)
            if (pageCount > maxPages) {
                diagnostics.warning(
                    "Pdf",
                    "PDF has $pageCount pages; only the first $maxPages are shown."
                )
            }

            val resources = ResourceCollector()
            val blocks = mutableListOf<BlockNode>()
            var totalPngBytes = 0L
            var rendered = 0

            for (index in 0 until renderedPages) {
                val png = try {
                    renderer.renderPagePng(index, MAX_PAGE_DIMENSION_PX)
                } catch (e: Exception) {
                    diagnostics.warning(
                        "PdfPage",
                        "Page ${index + 1} could not be rendered: ${e.message ?: "unknown error"}"
                    )
                    continue
                }
                if (totalPngBytes + png.size > maxTotalPngBytes) {
                    diagnostics.warning(
                        "Pdf",
                        "Rendering stopped at page ${index + 1}: rendered output exceeded the size limit."
                    )
                    break
                }
                totalPngBytes += png.size

                val resourceId = "pdf-page-${index + 1}"
                resources.add(logicalUri = resourceId, mimeType = "image/png", bytes = png)
                val (widthPt, heightPt) = renderer.pageSizePoints(index)
                blocks += BlockNode.Figure(
                    frameStyle = FrameStyle(widthPoints = widthPt, heightPoints = heightPt),
                    resourceId = resourceId,
                    altText = "PDF page ${index + 1} of $pageCount"
                )
                rendered++
            }

            if (rendered == 0) {
                throw ParseException(
                    "No PDF pages could be rendered",
                    ParseErrorContext(currentElement = "Pages")
                )
            }

            val parsed = ParsedDocument(
                blocks = blocks,
                metadata = DocumentMetadata(pages = pageCount),
                resources = resources.resources(),
                sourceFormat = SourceFormat.PDF,
                diagnostics = diagnostics.diagnostics,
                compatibility = diagnostics.compatibilityLevel(),
                outline = emptyList()
            )
            return ParseResult(
                document = parsed,
                content = LegacyElementAdapter().adapt(parsed),
                diagnostics = diagnostics.diagnostics,
                compatibility = parsed.compatibility,
                readOnly = true
            )
        } finally {
            renderer.close()
        }
    }

    companion object {
        /** Maximum number of PDF pages rendered on open. */
        const val MAX_PDF_PAGES = 100

        /** Approximate ceiling (~256 MB) on cumulative rendered PNG bytes. */
        const val MAX_TOTAL_PNG_BYTES = 256L * 1024 * 1024

        /** Long-edge pixel cap for each rendered page (~2048 px ≈ 300 DPI letter). */
        const val MAX_PAGE_DIMENSION_PX = 2048
    }
}
