package com.tosin.docprocessor.ui.print

import android.content.Context
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.tosin.docprocessor.core.rendering.ImageSourceDecoder
import com.tosin.docprocessor.core.rendering.PrintElementRenderer
import com.tosin.docprocessor.domain.export.pdf.PdfExportOptions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.pagination.UnitConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PdfExporter(
    private val context: Context,
    private val unitConverter: UnitConverter,
    @Suppress("UNUSED_PARAMETER") renderer: PrintElementRenderer
) {
    /**
     * Writes [pages] (already filtered/repaginated by the caller) to [uri].
     *
     * [options] controls render-time behaviour that does not require
     * re-pagination: header/footer suppression (WF-S11) and image quality
     * downsampling. Page size/margins/page ranges are applied upstream —
     * geometry changes go through [com.tosin.docprocessor.domain.export.pdf
     * .PdfExportOptionsResolver] + the layout engine, ranges through
     * [com.tosin.docprocessor.domain.export.PageSelectionPolicy].
     *
     * Exported pages are numbered sequentially from 1; original document page
     * numbers remain visible inside headers/footers via [PageModel.displayPageNumber].
     */
    suspend fun exportToUri(
        pages: List<PageModel>,
        uri: Uri,
        @Suppress("UNUSED_PARAMETER") documentName: String = "document",
        isDarkMode: Boolean = false,
        options: PdfExportOptions? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri, "w")?.use { out ->
                val pdfDocument = PdfDocument()
                val includeChrome = options?.includeHeadersFooters != false
                val pageRenderer = PdfPageRenderer(
                    unitConverter,
                    ImageSourceDecoder(context),
                    imageQuality = options?.imageQuality
                        ?: com.tosin.docprocessor.domain.export.pdf.PdfImageQuality.ORIGINAL
                )
                pages.forEachIndexed { index, page ->
                    val width = page.dimensions.width.toInt().coerceAtLeast(1)
                    val height = page.dimensions.height.toInt().coerceAtLeast(1)
                    val pageInfo = PdfDocument.PageInfo.Builder(width, height, index + 1).create()
                    val pdfPage = pdfDocument.startPage(pageInfo)
                    val renderPage = if (includeChrome) page else page.copy(
                        headerElements = emptyList(),
                        footerElements = emptyList()
                    )
                    pageRenderer.render(renderPage, pdfPage.canvas, isDarkMode)
                    pdfDocument.finishPage(pdfPage)
                }
                pdfDocument.writeTo(out)
                pdfDocument.close()
            } ?: return@withContext Result.failure(
                IllegalStateException("Could not open output stream for URI: $uri")
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
