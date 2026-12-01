package com.tosin.docprocessor.data.parser.pdf

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * Instrumented coverage for [AndroidPdfPageRenderer] using a PDF generated
 * in-test via `android.graphics.pdf.PdfDocument` (which can *write* simple
 * PDFs, giving us a fixture for free).
 */
@RunWith(AndroidJUnit4::class)
class AndroidPdfPageRendererTest {

    private fun cacheDir() =
        InstrumentationRegistry.getInstrumentation().targetContext.cacheDir

    private fun generatePdf(pages: Int, pageWidth: Int = 300, pageHeight: Int = 400): ByteArray {
        val document = PdfDocument()
        val paint = Paint().apply {
            color = Color.BLACK
            textSize = 24f
            isAntiAlias = true
        }
        repeat(pages) { index ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
            val page = document.startPage(pageInfo)
            page.canvas.drawText("PDF page ${index + 1}", 40f, pageHeight / 2f, paint)
            document.finishPage(page)
        }
        return ByteArrayOutputStream().use { out ->
            document.writeTo(out)
            document.close()
            out.toByteArray()
        }
    }

    @Test
    fun rendersEachPageOfAGeneratedPdfToDecodablePng() {
        val realPdf = generatePdf(pages = 2)

        val renderer = AndroidPdfPageRenderer.create(realPdf, cacheDir())
        try {
            assertEquals(2, renderer.pageCount)

            val (widthPt, heightPt) = renderer.pageSizePoints(0)
            assertEquals(300.0, widthPt, 0.5)
            assertEquals(400.0, heightPt, 0.5)

            val png = renderer.renderPagePng(0, AndroidPdfPageRenderer.DEFAULT_MAX_DIMENSION_PX)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(png, 0, png.size, options)
            assertTrue(options.outWidth > 0)
            assertTrue(options.outHeight > 0)
            // ~144 DPI equivalent of a 300x400pt page, capped sensibly.
            assertTrue(options.outWidth <= AndroidPdfPageRenderer.DEFAULT_MAX_DIMENSION_PX)
            assertTrue(options.outHeight <= AndroidPdfPageRenderer.DEFAULT_MAX_DIMENSION_PX)
            assertEquals(
                options.outWidth.toDouble() / options.outHeight,
                300.0 / 400.0,
                0.01
            )
        } finally {
            renderer.close()
        }
    }

    @Test
    fun corruptBytesProduceATypedParseException() {
        assertThrows(PdfParseException::class.java) {
            AndroidPdfPageRenderer.create("this is not a pdf".toByteArray(), cacheDir())
        }
    }
}
