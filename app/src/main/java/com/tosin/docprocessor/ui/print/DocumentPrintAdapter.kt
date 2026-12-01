package com.tosin.docprocessor.ui.print

import android.content.Context
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import com.tosin.docprocessor.core.rendering.ImageSourceDecoder
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.pagination.UnitConverter
import java.io.FileOutputStream

/**
 * Writes each [PageModel] to a PDF page sized to the model's own dimensions
 * (mixed paper sizes/orientations survive). Content is drawn in PDF points;
 * [printScalePercent] scales the whole page about its centre (WF-J16).
 *
 * [pageIndices] optionally restricts output to a subset of [pages] (WF-S14);
 * system [PageRange]s then index into that subset. Attribute changes reported
 * by the print framework are detected in [onLayout] — when paper size or
 * margins change, the caller should re-paginate and recreate the adapter
 * (see [attributesSignature]).
 */
class DocumentPrintAdapter(
    private val context: Context,
    private val pages: List<PageModel>,
    private val printScalePercent: Int? = null,
    private val isDarkMode: Boolean = false,
    pageIndices: List<Int>? = null
) : PrintDocumentAdapter() {

    private val unitConverter = UnitConverter(context)
    private val renderer = PdfPageRenderer(unitConverter, ImageSourceDecoder(context))

    /** Pages actually written, in order; defaults to all of [pages]. */
    private val outputPages: List<PageModel> = pageIndices
        ?.mapNotNull { pages.getOrNull(it) }
        ?: pages

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }

        if (outputPages.isEmpty()) {
            callback.onLayoutFailed("No pages to print")
            return
        }

        val changed = attributesSignature(oldAttributes) != attributesSignature(newAttributes)
        val info = PrintDocumentInfo.Builder("document.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(outputPages.size)
            .build()

        callback.onLayoutFinished(info, changed)
    }

    override fun onWrite(
        pageRanges: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }

        try {
            val document = PdfDocument()
            val writtenRanges = mutableListOf<PageRange>()

            val indices = requestedIndices(pageRanges)
            indices.forEach { index ->
                if (cancellationSignal?.isCanceled == true) {
                    document.close()
                    callback.onWriteCancelled()
                    return
                }
                val page = outputPages[index]
                val pdfPage = document.startPage(
                    PdfDocument.PageInfo.Builder(
                        page.dimensions.width.toInt().coerceAtLeast(1),
                        page.dimensions.height.toInt().coerceAtLeast(1),
                        index + 1
                    ).create()
                )
                val canvas = pdfPage.canvas
                val scale = (printScalePercent ?: 100) / 100f
                if (scale != 1f) {
                    canvas.save()
                    canvas.translate(
                        page.dimensions.width / 2f,
                        page.dimensions.height / 2f
                    )
                    canvas.scale(scale, scale)
                    canvas.translate(
                        -page.dimensions.width / 2f,
                        -page.dimensions.height / 2f
                    )
                }
                renderer.render(page, canvas, isDarkMode)
                if (scale != 1f) canvas.restore()
                document.finishPage(pdfPage)
            }
            writtenRanges += mergeRanges(indices)

            val out = FileOutputStream(destination.fileDescriptor)
            document.writeTo(out)
            out.close()
            document.close()

            callback.onWriteFinished(writtenRanges.toTypedArray())
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        }
    }

    /** Expands [pageRanges] (1-based, inclusive) into 0-based indices into [outputPages]. */
    private fun requestedIndices(pageRanges: Array<out PageRange>?): List<Int> {
        if (pageRanges.isNullOrEmpty()) return outputPages.indices.toList()
        return pageRanges.flatMap { range ->
            val start = (range.start - 1).coerceIn(0, outputPages.size - 1)
            val end = (range.end - 1).coerceIn(0, outputPages.size - 1)
            if (start <= end) (start..end).toList() else emptyList()
        }.distinct().sorted()
    }

    private fun mergeRanges(indices: List<Int>): List<PageRange> {
        if (indices.isEmpty()) return listOf(PageRange.ALL_PAGES)
        val ranges = mutableListOf<PageRange>()
        var start = indices.first()
        var prev = start
        indices.drop(1).forEach { index ->
            if (index == prev + 1) {
                prev = index
            } else {
                ranges += PageRange(start + 1, prev + 1)
                start = index
                prev = index
            }
        }
        ranges += PageRange(start + 1, prev + 1)
        return ranges
    }

    companion object {
        /**
         * Signature of the print-relevant attributes. When the framework
         * reports different attributes in [onLayout], pagination may need to
         * be redone — the VM compares signatures to decide whether to
         * re-paginate and restart the print job (WF-S10).
         */
        fun attributesSignature(attributes: PrintAttributes?): String {
            if (attributes == null) return ""
            val media = attributes.mediaSize
            val margins = attributes.minMargins
            val resolution = attributes.resolution
            return listOf(
                media?.id, media?.widthMils, media?.heightMils,
                margins?.leftMils, margins?.topMils, margins?.rightMils, margins?.bottomMils,
                resolution?.horizontalDpi, resolution?.verticalDpi
            ).joinToString("|") { it?.toString() ?: "-" }
        }
    }
}
