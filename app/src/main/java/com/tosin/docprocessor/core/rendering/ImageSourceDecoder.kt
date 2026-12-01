package com.tosin.docprocessor.core.rendering

import android.content.Context
import android.graphics.Bitmap
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import kotlin.math.min

/**
 * Decodes image sources used by the editor: app files, SAF `content://` URIs
 * returned by the gallery picker, and SVG documents (WF-I5, WF-I25).
 *
 * Raster sources are delegated to [DocumentImageLoader] so they are bounded by
 * the shared pixel/cache budgets instead of being read at full resolution.
 * SVG still needs its complete XML bytes for the custom rasteriser, but those
 * are only read after a small leading header identifies the format.
 */
class ImageSourceDecoder(
    private val context: Context,
    private val loader: DocumentImageLoader = DocumentImageLoaders.forContext(context)
) {

    /** Kept for existing callers; decodes with no explicit display target. */
    fun decode(sourceUri: String?): Bitmap? = decode(sourceUri, 0, 0, null)

    /**
     * Bounded decode with an optional display target and per-call diagnostic
     * sink. The loader also exposes its own callback for global forwarding.
     */
    fun decode(
        sourceUri: String?,
        targetWidth: Int,
        targetHeight: Int,
        onDiagnostic: ((ParseDiagnostic) -> Unit)? = null
    ): Bitmap? {
        val raw = sourceUri?.trim().takeUnless { it.isNullOrEmpty() } ?: return null
        val header = ImageSources.readHead(context, raw)
        if (header == null) {
            val failed = loader.decodeBlocking(raw, targetWidth, targetHeight)
            failed.diagnostic?.let { onDiagnostic?.invoke(it) }
            return null
        }
        if (isSvg(header)) {
            val bytes = ImageSources.readAll(context, raw) ?: return null
            return SvgRasterizer.decode(bytes)
        }

        val result = loader.decodeBlocking(raw, targetWidth, targetHeight)
        result.diagnostic?.let { onDiagnostic?.invoke(it) }
        return result.bitmap
    }

    private fun isSvg(header: ByteArray): Boolean {
        val head = header.copyOf(min(header.size, 4096)).toString(Charsets.UTF_8)
        return head.contains("<svg", ignoreCase = true)
    }
}
