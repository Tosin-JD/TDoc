package com.tosin.docprocessor.core.rendering

import android.graphics.Bitmap
import com.tosin.docprocessor.domain.document.ParseDiagnostic

/** Bounds-only size of an image source, in pixels. */
data class ImageSourceDimensions(val width: Int, val height: Int)

/**
 * Result of a document image decode.
 *
 * [diagnostic] is returned (and optionally forwarded through the loader's
 * callback) when a decode failed or was downscaled, so callers can surface
 * degraded fidelity through the WF-U2 diagnostics seam without this class
 * owning parser state.
 */
data class ImageDecodeResult(
    val bitmap: Bitmap?,
    val sourceDimensions: ImageSourceDimensions? = null,
    val fromCache: Boolean = false,
    val diagnostic: ParseDiagnostic? = null
)

/** Fully specified cache identity: a normalised source plus its decode target. */
internal data class CacheKey(
    val source: String,
    val targetWidth: Int,
    val targetHeight: Int
)
