package com.tosin.docprocessor.data.parser.pdf

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tosin.docprocessor.data.parser.exception.EncryptedDocumentException
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * [PdfPageRenderer] backed by the framework `android.graphics.pdf.PdfRenderer`
 * (API 21+, no extra dependency). The PDF bytes are staged to a cache file
 * first because `PdfRenderer` needs a seekable file descriptor, not a stream.
 *
 * Pages render at ~144 DPI equivalent (2× the 72 DPI page units), capped so the
 * long edge never exceeds [DEFAULT_MAX_DIMENSION_PX].
 */
class AndroidPdfPageRenderer private constructor(
    private val pdfRenderer: PdfRenderer,
    private val parcelFileDescriptor: ParcelFileDescriptor,
    private val tempFile: File?
) : PdfPageRenderer {

    override val pageCount: Int get() = pdfRenderer.pageCount

    override fun pageSizePoints(index: Int): Pair<Double, Double> =
        pdfRenderer.openPage(index).use { page ->
            page.width.toDouble() to page.height.toDouble()
        }

    override fun renderPagePng(index: Int, maxDimensionPx: Int): ByteArray =
        pdfRenderer.openPage(index).use { page ->
            val pageWidth = page.width
            val pageHeight = page.height
            require(pageWidth > 0 && pageHeight > 0) { "PDF page $index has invalid dimensions" }

            // ~144 DPI equivalent, then shrink to honour the caller's pixel cap.
            var scale = TARGET_DPI / PDF_BASE_DPI
            val capped = maxDimensionPx.toDouble() / maxOf(pageWidth, pageHeight)
            if (scale > capped) scale = capped

            val bitmapWidth = (pageWidth * scale).toInt().coerceAtLeast(1)
            val bitmapHeight = (pageHeight * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
            try {
                val matrix = Matrix().apply { postScale(scale.toFloat(), scale.toFloat()) }
                page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                java.io.ByteArrayOutputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.toByteArray()
                }
            } finally {
                bitmap.recycle()
            }
        }

    override fun close() {
        runCatching { pdfRenderer.close() }
        runCatching { parcelFileDescriptor.close() }
        tempFile?.delete()
    }

    companion object {
        /** Long-edge pixel cap applied when the caller does not pass one. */
        const val DEFAULT_MAX_DIMENSION_PX = 2048

        /** Render scale: 144 DPI / 72 DPI = 2× page units. */
        private const val TARGET_DPI = 144.0
        private const val PDF_BASE_DPI = 72.0

        private val ENCRYPT_MARKER = "/Encrypt".toByteArray(Charsets.US_ASCII)

        /**
         * Writes [bytes] to a cache file and opens a [PdfRenderer] on it.
         *
         * @throws EncryptedDocumentException when the PDF is password-protected
         * @throws PdfParseException when the file cannot be opened as a PDF
         */
        fun create(bytes: ByteArray, cacheDir: File): AndroidPdfPageRenderer {
            val dir = File(cacheDir, "pdf_render").apply { mkdirs() }
            val file = File(dir, "source-${UUID.randomUUID()}.pdf")
            file.writeBytes(bytes)

            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                val renderer = PdfRenderer(pfd)
                return AndroidPdfPageRenderer(renderer, pfd, file)
            } catch (e: Exception) {
                runCatching { pfd.close() }
                file.delete()
                throw mapOpenFailure(e, bytes)
            }
        }

        private fun mapOpenFailure(error: Exception, bytes: ByteArray): Exception = when {
            error is SecurityException ->
                EncryptedDocumentException(
                    "This PDF is password-protected and cannot be opened",
                    error
                )
            error is IOException && containsEncryptMarker(bytes) ->
                EncryptedDocumentException(
                    "This PDF is password-protected and cannot be opened",
                    error
                )
            else -> PdfParseException(
                "Unable to open PDF: ${error.message ?: "not a readable PDF document"}",
                error
            )
        }

        /**
         * Cheap trailer heuristic: encrypted PDFs carry an `/Encrypt` name in
         * their trailer/xref area. Scans raw bytes; false positives only affect
         * the error message chosen, never correctness.
         */
        private fun containsEncryptMarker(bytes: ByteArray): Boolean {
            if (bytes.size < ENCRYPT_MARKER.size) return false
            outer@ for (i in 0..bytes.size - ENCRYPT_MARKER.size) {
                for (j in ENCRYPT_MARKER.indices) {
                    if (bytes[i + j] != ENCRYPT_MARKER[j]) continue@outer
                }
                return true
            }
            return false
        }
    }
}
