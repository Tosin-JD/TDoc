package com.tosin.docprocessor.core.rendering

import android.content.Context
import com.tosin.docprocessor.domain.pagination.ImageDimensions
import com.tosin.docprocessor.domain.pagination.ImageDimensionsProvider

/**
 * Decodes image *bounds* only (inJustDecodeBounds) and converts pixels to points.
 *
 * A document pixel is treated as 0.75 pt (1 px @ 96 dpi = 72/96 pt), which is the
 * same 0.75 factor Units.parseOdfLength("px") applies — one consistent convention.
 *
 * The no-argument constructor is retained for existing callers/tests. Supply a
 * Context to resolve `content://` and package resource URIs through the resolver;
 * plain paths and `file://` URIs work without one.
 */
class BitmapImageDimensionsProvider(private val context: Context? = null) : ImageDimensionsProvider {

    override fun intrinsicPoints(sourceUri: String): ImageDimensions? {
        val bounds = ImageBoundsReader.read(context, sourceUri) ?: return null
        return ImageDimensions(
            widthPt = bounds.width * PX_TO_PT,
            heightPt = bounds.height * PX_TO_PT
        )
    }

    private companion object {
        const val PX_TO_PT = 0.75f
    }
}
