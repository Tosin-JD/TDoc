package com.tosin.docprocessor.ui.print

import android.graphics.Canvas
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.core.rendering.ImageSourceDecoder
import com.tosin.docprocessor.domain.export.pdf.PdfImageQuality
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.pagination.UnitConverter
import com.tosin.docprocessor.domain.rendering.PageRenderer

/**
 * Renders a [PageModel] onto an [android.graphics.Canvas] whose units are
 * PDF points (1/72"). StaticLayout payloads live in device-pixel space, so
 * they are drawn under a uniform `1/pxPerPt` scale — the same trick the
 * Compose preview uses, inverted.
 *
 * Page chrome, elements, tables and pixel/colour support are delegated to
 * focused helpers in this package.
 */
class PdfPageRenderer(
    private val unitConverter: UnitConverter,
    private val imageDecoder: ImageSourceDecoder? = null,
    private val imageQuality: PdfImageQuality = PdfImageQuality.ORIGINAL
) : PageRenderer<Canvas> {
    private val pxPerPt: Float get() = unitConverter.ptToPx(1f)
    private val elementRenderer = PdfElementRenderer(unitConverter, imageDecoder, imageQuality, pxPerPt)

    override fun render(page: PageModel, canvas: Canvas, isDarkMode: Boolean) {
        val tokens = if (isDarkMode) DocumentColorTokens.Dark else DocumentColorTokens.Light
        val pageColor = DocumentTextColorResolver.resolveBackgroundColor(
            page.dimensions.pageBackground, tokens, isDarkMode, tokens.pageBackground
        ) ?: tokens.pageBackground
        canvas.drawColor(pageColor)

        PdfPageChromeRenderer.drawPageBorders(page, canvas, tokens, isDarkMode, pageColor)
        PdfPageChromeRenderer.drawLineNumbers(page, canvas, tokens)

        val body = page.dimensions.bodyRect
        canvas.save()
        canvas.clipRect(body.left, body.top, body.right, body.bottom)
        page.elements.forEach { elementRenderer.drawPositioned(it, canvas, tokens, isDarkMode) }
        canvas.restore()

        page.headerElements.forEach { elementRenderer.drawPositioned(it, canvas, tokens, isDarkMode) }
        page.footerElements.forEach { elementRenderer.drawPositioned(it, canvas, tokens, isDarkMode) }
    }
}
