package com.tosin.docprocessor.ui.print

import android.graphics.Canvas
import android.graphics.Paint
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.model.layout.PageModel

/** Draws page borders and line numbers outside the clipped body area. */
internal object PdfPageChromeRenderer {

    fun drawPageBorders(
        page: PageModel, canvas: Canvas,
        tokens: DocumentColorTokens, isDarkMode: Boolean, pageColor: Int
    ) {
        val borders = page.dimensions.pageBorders ?: return
        val dims = page.dimensions
        val fromPage = dims.pageBorderOffset == "page"
        val left = if (fromPage) 0f else dims.marginLeft
        val top = if (fromPage) 0f else dims.marginTop
        val right = if (fromPage) dims.width else dims.marginLeft + dims.printableWidth
        val bottom = if (fromPage) dims.height else dims.height - dims.marginBottom
        val color = DocumentTextColorResolver.resolveBorderColor(
            borders.top?.color ?: borders.left?.color, tokens, isDarkMode, pageColor
        )
        drawBorderSide(canvas, borders.top, left, top, right, top, color)
        drawBorderSide(canvas, borders.bottom, left, bottom, right, bottom, color)
        drawBorderSide(canvas, borders.left, left, top, left, bottom, color)
        drawBorderSide(canvas, borders.right, right, top, right, bottom, color)
    }

    fun drawLineNumbers(page: PageModel, canvas: Canvas, tokens: DocumentColorTokens) {
        if (page.lineNumbers.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tokens.secondaryText
            textSize = 9f
            textAlign = Paint.Align.RIGHT
        }
        val distance = page.dimensions.lineNumberingDistancePt.takeIf { it > 0f } ?: 144f
        val numberX = page.dimensions.marginLeft - distance
        page.lineNumbers.forEach { mark ->
            canvas.drawText(mark.number.toString(), numberX, mark.yPt + paint.textSize, paint)
        }
    }

    private fun drawBorderSide(
        canvas: Canvas, border: Border?, x1: Float, y1: Float, x2: Float, y2: Float, color: Int
    ) {
        if (border == null || border.style.equals("none", true)) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (border.widthPoints ?: 0.5).toFloat().coerceAtLeast(0.25f)
            this.color = PdfRenderSupport.parseColor(border.color) ?: color
        }
        canvas.drawLine(x1, y1, x2, y2, paint)
    }
}
