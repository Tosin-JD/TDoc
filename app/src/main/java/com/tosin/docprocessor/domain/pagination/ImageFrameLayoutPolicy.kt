package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.style.FrameStyle

/**
 * Applies authored picture geometry on top of the intrinsic image size (WF-I10/I11).
 *
 * The base [ImageScaleCalculator] rule (never upscale, never distort, never
 * overflow) is preserved: explicit width/height act as a *bounding box*, so a
 * picture with both values still keeps its aspect ratio and is fitted inside
 * the requested box. Wrap mode is intentionally not used to shrink the
 * reserved flow height — overlapping text would be a fidelity regression; the
 * authoritative wrap value is exported for Word/ODF to lay out.
 */
object ImageFrameLayoutPolicy {

    fun scale(
        intrinsicWidth: Float?,
        intrinsicHeight: Float?,
        availableWidth: Float,
        maxHeight: Float,
        frameStyle: FrameStyle?,
        fallbackHeight: Float = ImageLayoutConfig.Default.fallbackHeightPt
    ): ImageScaleResult {
        if (frameStyle == null || frameStyle.widthPoints == null && frameStyle.heightPoints == null) {
            return ImageScaleCalculator.scale(
                intrinsicWidth = intrinsicWidth,
                intrinsicHeight = intrinsicHeight,
                availableWidth = availableWidth,
                maxHeight = maxHeight,
                fallbackHeight = fallbackHeight
            )
        }

        val authoredWidth = frameStyle.widthPoints?.toFloat()?.takeIf { it > 0f }
        val authoredHeight = frameStyle.heightPoints?.toFloat()?.takeIf { it > 0f }
        val aspect = intrinsicWidth?.takeIf { it > 0f }?.let { w ->
            intrinsicHeight?.takeIf { it > 0f }?.let { h -> h / w }
        }

        val (targetWidth, targetHeight) = when {
            authoredWidth != null && authoredHeight != null && aspect != null -> {
                val widthByHeight = authoredHeight / aspect
                val heightByWidth = authoredWidth * aspect
                if (authoredWidth <= widthByHeight) {
                    authoredWidth to heightByWidth
                } else {
                    widthByHeight to authoredHeight
                }
            }

            authoredWidth != null && aspect != null -> authoredWidth to (authoredWidth * aspect)
            authoredWidth != null -> authoredWidth to fallbackHeight.coerceAtLeast(1f)
            authoredHeight != null && aspect != null -> (authoredHeight / aspect) to authoredHeight
            authoredHeight != null -> fallbackHeight.coerceAtLeast(1f) to authoredHeight
            else -> availableWidth to fallbackHeight.coerceAtLeast(1f)
        }

        // Scale the requested box down uniformly so it always fits the column
        // and height cap without distorting the image.
        val fit = minOf(
            1f,
            if (targetWidth > 0f) availableWidth / targetWidth else 0f,
            if (targetHeight > 0f) maxHeight / targetHeight else 0f
        )
        val width = targetWidth * fit
        val height = targetHeight * fit
        return ImageScaleResult(
            displayWidth = width,
            displayHeight = height,
            intrinsicWidth = intrinsicWidth,
            intrinsicHeight = intrinsicHeight,
            isFallback = intrinsicWidth == null || intrinsicHeight == null
        )
    }
}
