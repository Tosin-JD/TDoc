package com.tosin.docprocessor.ui.print

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.toColorInt
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.rendering.ImageSourceDecoder
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.style.RuleAnchor
import com.tosin.docprocessor.domain.export.pdf.PdfImageQuality
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter
import java.io.File

/** Draws body/header/footer elements at their positioned PDF-point bounds. */
internal class PdfElementRenderer(
    private val unitConverter: UnitConverter,
    private val imageDecoder: ImageSourceDecoder?,
    private val imageQuality: PdfImageQuality,
    private val pxPerPt: Float
) {
    private val tableRenderer = PdfTableRenderer(unitConverter, pxPerPt)

    fun drawPositioned(
        pe: PositionedElement, canvas: Canvas,
        tokens: DocumentColorTokens, isDarkMode: Boolean
    ) {
        val b = pe.bounds
        when (val layout = pe.layoutResult) {
            is LayoutResult.TextLayout -> drawStaticLayout(layout.layout, b.left, b.top, canvas)
            is LayoutResult.ImageLayout -> drawImage(pe.element, layout, b, canvas)
            is LayoutResult.TableLayout -> tableRenderer.drawTable(layout.layout, b, canvas)
            is LayoutResult.ObjectLayout -> {
                val box = objectBox(layout, b)
                layout.labelLayout?.let {
                    drawStaticLayout(it, box.left + 4f, box.top + 4f, canvas)
                }
            }

            else -> {
                if (pe.element is DocumentElement.HorizontalRule) {
                    drawHorizontalRule(pe.element, b, canvas, tokens)
                }
                // Header/footer separator line, matching the preview renderer.
                if (pe.element is DocumentElement.HeaderFooter) {
                    drawHeaderFooterSeparator(pe.element, b, canvas, tokens)
                }
                (pe.layoutResult as? LayoutResult.TextLayout)?.let {
                    drawStaticLayout(it.layout, b.left, b.top, canvas)
                }
            }
        }
    }

    /** Draws a px-space [android.text.StaticLayout] at a pt-space origin. */
    private fun drawStaticLayout(
        layout: android.text.StaticLayout, leftPt: Float, topPt: Float, canvas: Canvas
    ) {
        PdfRenderSupport.drawStaticLayout(layout, leftPt, topPt, pxPerPt, canvas)
    }

    private fun drawHorizontalRule(
        element: DocumentElement.HorizontalRule, b: RectF, canvas: Canvas,
        tokens: DocumentColorTokens
    ) {
        val ruleStyle = element.style
        val thickness = ruleStyle.thicknessPoints.coerceIn(0.25, 12.0).toFloat()
        val width = (b.width() * ruleStyle.widthFraction.coerceIn(0.05, 1.0).toFloat())
        val offsetX = when (ruleStyle.anchor) {
            RuleAnchor.CENTER -> b.left + (b.width() - width) / 2f
            RuleAnchor.RIGHT -> b.right - width
            RuleAnchor.LEFT -> b.left
        }
        val color = ruleStyle.color?.let {
            runCatching { it.toColorInt() }.getOrNull()
        } ?: tokens.contentText
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = thickness
            style = Paint.Style.STROKE
        }
        val y = b.top + b.height() / 2f
        canvas.drawLine(offsetX, y, offsetX + width, y, paint)
    }

    private fun drawHeaderFooterSeparator(
        element: DocumentElement.HeaderFooter, b: RectF, canvas: Canvas,
        tokens: DocumentColorTokens
    ) {
        val paint = Paint().apply {
            color = tokens.secondaryText
            alpha = 64
            strokeWidth = 0.5f
        }
        if (element.content.kind == HeaderFooterKind.HEADER) {
            canvas.drawLine(b.left, b.bottom, b.right, b.bottom, paint)
        } else {
            canvas.drawLine(b.left, b.top, b.right, b.top, paint)
        }
    }

    private fun drawImage(
        element: DocumentElement, layout: LayoutResult.ImageLayout,
        bounds: RectF, canvas: Canvas
    ) {
        val sourceUri = (element as? DocumentElement.Image)?.sourceUri ?: layout.sourceUri
        var bitmap = imageDecoder?.decode(sourceUri)
            ?: sourceUri.takeIf { File(it).isFile }
                ?.let { BitmapFactory.decodeFile(it) }
            ?: return
        bitmap = PdfRenderSupport.downscaleForQuality(bitmap, imageQuality)
        val destW = layout.displayWidthPt
        val destH = layout.displayHeightPt
        val left = bounds.left + (bounds.width() - destW).coerceAtLeast(0f) / 2f
        val top = bounds.top
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + destW, top + destH), null)
    }

    private fun objectBox(
        layout: LayoutResult.ObjectLayout, bounds: RectF
    ): RectF {
        val w = layout.widthPt.coerceAtMost(bounds.width())
        val h = layout.heightPt.coerceAtMost(bounds.height())
        val left = bounds.left + (bounds.width() - w).coerceAtLeast(0f) / 2f
        val top = bounds.top + (bounds.height() - h).coerceAtLeast(0f) / 2f
        return RectF(left, top, left + w, top + h)
    }
}
