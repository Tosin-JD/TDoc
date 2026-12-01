package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.style.FrameStyle

/**
 * Computes the display box for framed objects that are not images (WF-I15–I24):
 * shapes, text boxes, WordArt, charts, SmartArt, icons, equations, media and
 * embedded objects.
 *
 * Authored [FrameStyle] width/height act as a bounding box: when only one
 * dimension is authored the other is derived from the editor's default object
 * aspect (144×96 pt). The result is scaled down uniformly so the object never
 * exceeds the column width or the supplied height cap, and is never upscaled.
 * Pure JVM — no Android/Compose types.
 */
object ObjectFrameLayoutPolicy {

    data class FrameSize(val widthPt: Float, val heightPt: Float)

    /** Matches `EditorViewModel.defaultFrame()` (144×96 pt). */
    const val DEFAULT_WIDTH_PT = 144f
    const val DEFAULT_HEIGHT_PT = 96f

    /** Height/width ratio implied when only one dimension is authored. */
    const val DEFAULT_ASPECT = DEFAULT_HEIGHT_PT / DEFAULT_WIDTH_PT

    /** Vertical padding reserved around the object box inside its bounds. */
    const val VERTICAL_PADDING_PT = 8f

    fun size(
        frameStyle: FrameStyle?,
        availableWidthPt: Float,
        maxHeightPt: Float = Float.MAX_VALUE
    ): FrameSize {
        val authoredWidth = frameStyle?.widthPoints?.toFloat()?.takeIf { it.isFinite() && it > 0f }
        val authoredHeight = frameStyle?.heightPoints?.toFloat()?.takeIf { it.isFinite() && it > 0f }

        var width: Float
        var height: Float
        when {
            authoredWidth != null && authoredHeight != null -> {
                width = authoredWidth
                height = authoredHeight
            }

            authoredWidth != null -> {
                width = authoredWidth
                height = authoredWidth * DEFAULT_ASPECT
            }

            authoredHeight != null -> {
                height = authoredHeight
                width = authoredHeight / DEFAULT_ASPECT
            }

            else -> {
                width = DEFAULT_WIDTH_PT
                height = DEFAULT_HEIGHT_PT
            }
        }

        val fit = minOf(
            1f,
            if (availableWidthPt > 0f && width > 0f) availableWidthPt / width else 1f,
            if (maxHeightPt > 0f && height > 0f && maxHeightPt.isFinite()) maxHeightPt / height else 1f
        ).coerceIn(0f, 1f)
        return FrameSize(width * fit, height * fit)
    }

    /** Reserved flow height for [element]'s frame inside [availableWidthPt]. */
    fun heightPt(
        frameStyle: FrameStyle?,
        availableWidthPt: Float,
        maxHeightPt: Float = Float.MAX_VALUE
    ): Float = size(frameStyle, availableWidthPt, maxHeightPt).heightPt
}
