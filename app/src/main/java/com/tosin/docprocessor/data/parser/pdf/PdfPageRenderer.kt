package com.tosin.docprocessor.data.parser.pdf

/**
 * Renders one page of a PDF to image bytes. Abstracted behind an interface so
 * [PdfDocumentParser] stays pure-JVM testable; the Android implementation is
 * [AndroidPdfPageRenderer] (framework `android.graphics.pdf.PdfRenderer`).
 *
 * Page dimensions are reported in points (1/72″), matching
 * `PdfRenderer.Page.width/height`.
 */
interface PdfPageRenderer {

    val pageCount: Int

    /** Page size in points (width, height) at index [index]. */
    fun pageSizePoints(index: Int): Pair<Double, Double>

    /**
     * Renders page [index] to PNG bytes. The rendered bitmap's long edge is
     * scaled so it does not exceed [maxDimensionPx] pixels while preserving
     * aspect ratio.
     */
    fun renderPagePng(index: Int, maxDimensionPx: Int): ByteArray

    fun close()
}
