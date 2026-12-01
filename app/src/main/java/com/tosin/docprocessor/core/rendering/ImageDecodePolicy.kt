package com.tosin.docprocessor.core.rendering

import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Result of sizing an image decode before any pixels are allocated.
 *
 * [sampleSize] is always a power of two, as required by `BitmapFactory`.
 * [decodedWidth]/[decodedHeight] are the dimensions `BitmapFactory` is expected
 * to return for that sample size; they are zero when the source size is unknown.
 */
data class ImageDecodePlan(
    val sampleSize: Int,
    val decodedWidth: Int,
    val decodedHeight: Int,
    val downscaled: Boolean
)

/**
 * Pure sizing math shared by document image decoding and bounds inspection.
 *
 * Two independent constraints are applied:
 *  - the requested target size (largest power of two that still meets or exceeds
 *    the target, so quality is never worse than requested); and
 *  - the decoded-pixel budget (smallest power of two that fits the budget).
 *
 * Small and medium images below [FULL_RESOLUTION_MAX_PIXELS] ignore the render
 * target so common half-size DOCX layouts stay crisp. An explicit tighter
 * [maxDecodedPixels] still forces downscaling.
 *
 * All arithmetic uses [Long]/[Double] intermediates so very large sources
 * cannot overflow when calculating area or sample size.
 */
object ImageDecodePolicy {

    /** ~16 MB for ARGB_8888; generous for a single page image, safe for huge media. */
    const val DEFAULT_MAX_DECODED_PIXELS = 4_000_000

    /**
     * Images at or below ~1.6M pixels (~6.25 MB ARGB_8888) decode at sample 1
     * even when a smaller render target was supplied. Covers 1280x1280.
     */
    const val FULL_RESOLUTION_MAX_PIXELS = 1280 * 1280

    /** Upper bound keeps `inSampleSize` finite even for adversarial dimensions. */
    const val MAX_SAMPLE_SIZE = 1 shl 30

    /**
     * Computes the decode plan. Zero/negative source dimensions yield a no-op
     * plan (sample size 1, zero decoded dimensions) instead of throwing.
     */
    fun plan(
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int = 0,
        targetHeight: Int = 0,
        maxDecodedPixels: Int = DEFAULT_MAX_DECODED_PIXELS
    ): ImageDecodePlan {
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            return ImageDecodePlan(
                sampleSize = 1,
                decodedWidth = sourceWidth.coerceAtLeast(0),
                decodedHeight = sourceHeight.coerceAtLeast(0),
                downscaled = false
            )
        }

        val pixelBudget = maxDecodedPixels.takeIf { it > 0 } ?: DEFAULT_MAX_DECODED_PIXELS
        val targetScale = when {
            targetWidth > 0 && targetHeight > 0 ->
                minOf(sourceWidth.toDouble() / targetWidth.toDouble(), sourceHeight.toDouble() / targetHeight.toDouble())
            targetWidth > 0 -> sourceWidth.toDouble() / targetWidth.toDouble()
            targetHeight > 0 -> sourceHeight.toDouble() / targetHeight.toDouble()
            else -> 1.0 // no display constraint; only the pixel budget applies
        }
        val area = sourceWidth.toLong() * sourceHeight.toLong()
        val effectiveTargetScale = if (area <= FULL_RESOLUTION_MAX_PIXELS.toLong()) 1.0 else targetScale
        val pixelScale = sqrt(area.toDouble() / pixelBudget.toDouble())

        var sample = maxOf(largestPowerOfTwoAtMost(effectiveTargetScale), smallestPowerOfTwoAtLeast(pixelScale))
            .coerceIn(1, MAX_SAMPLE_SIZE)
        var width = decodedDimension(sourceWidth, sample)
        var height = decodedDimension(sourceHeight, sample)

        // Rounding each axis up can exceed the budget by a few pixels; step up
        // until the actual decoded area fits rather than trusting the estimate.
        while (sample < MAX_SAMPLE_SIZE && width.toLong() * height.toLong() > pixelBudget.toLong()) {
            sample = (sample shl 1).coerceAtMost(MAX_SAMPLE_SIZE)
            width = decodedDimension(sourceWidth, sample)
            height = decodedDimension(sourceHeight, sample)
        }

        return ImageDecodePlan(
            sampleSize = sample,
            decodedWidth = width,
            decodedHeight = height,
            downscaled = sample > 1
        )
    }

    /** Convenience for callers that only need the `BitmapFactory` option value. */
    fun sampleSizeFor(
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int = 0,
        targetHeight: Int = 0,
        maxDecodedPixels: Int = DEFAULT_MAX_DECODED_PIXELS
    ): Int = plan(sourceWidth, sourceHeight, targetWidth, targetHeight, maxDecodedPixels).sampleSize

    private fun decodedDimension(source: Int, sampleSize: Int): Int =
        ((source.toLong() + sampleSize - 1L) / sampleSize.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    /** Largest power of two <= value; keeps decoded output >= requested target. */
    private fun largestPowerOfTwoAtMost(value: Double): Int {
        if (!value.isFinite() || value <= 1.0) return 1
        var result = 1
        while (result < MAX_SAMPLE_SIZE && result.toDouble() * 2.0 <= value) result = result shl 1
        return result
    }

    /** Smallest power of two >= value; guarantees the pixel budget is respected. */
    private fun smallestPowerOfTwoAtLeast(value: Double): Int {
        if (!value.isFinite() || value <= 1.0) return 1
        var result = 1
        while (result < MAX_SAMPLE_SIZE && result.toDouble() < value) result = result shl 1
        return result
    }
}
