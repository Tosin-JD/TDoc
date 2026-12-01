package com.tosin.docprocessor.ui.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.text.StaticLayout
import com.tosin.docprocessor.domain.export.pdf.PdfImageQuality
import kotlin.math.max
import kotlin.math.roundToInt

/** Shared pixel-space drawing and colour helpers for PDF rendering. */
internal object PdfRenderSupport {

    /** Draws a px-space [StaticLayout] at a pt-space origin. */
    fun drawStaticLayout(
        layout: StaticLayout, leftPt: Float, topPt: Float, pxPerPt: Float, canvas: Canvas
    ) {
        canvas.save()
        canvas.scale(1f / pxPerPt, 1f / pxPerPt)
        canvas.translate(leftPt * pxPerPt, topPt * pxPerPt)
        layout.draw(canvas)
        canvas.restore()
    }

    /** Downsamples [bitmap] to [PdfImageQuality.maxDimensionPx] on the long edge (WF-S11). */
    fun downscaleForQuality(bitmap: Bitmap, imageQuality: PdfImageQuality): Bitmap {
        val limit = imageQuality.maxDimensionPx
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= limit) return bitmap
        val scale = limit.toFloat() / longest
        val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    /** Parses authored hex/rgb colours, returning null for missing/invalid values. */
    fun parseColor(value: String?): Int? {
        val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val normalized = if (raw.startsWith("#") || raw.startsWith("rgb", true)) raw else "#$raw"
        return runCatching { Color.parseColor(normalized) }.getOrNull()
    }
}
