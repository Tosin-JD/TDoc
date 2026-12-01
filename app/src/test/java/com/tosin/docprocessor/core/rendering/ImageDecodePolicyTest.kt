package com.tosin.docprocessor.core.rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageDecodePolicyTest {

    @Test
    fun sampleSizeRoundsDownToPowerOfTwo() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 4000,
            sourceHeight = 4000,
            targetWidth = 300,
            targetHeight = 300,
            maxDecodedPixels = 10_000_000
        )

        // Raw scale is 13.33; rounding down to 8 keeps the image above target.
        assertEquals(8, plan.sampleSize)
        assertEquals(500, plan.decodedWidth)
        assertEquals(500, plan.decodedHeight)
        assertTrue(plan.downscaled)
    }

    @Test
    fun reported492x408ImageDecodesAtFullResolution() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 492,
            sourceHeight = 408,
            targetWidth = 246,
            targetHeight = 204
        )

        assertEquals(1, plan.sampleSize)
        assertEquals(492, plan.decodedWidth)
        assertEquals(408, plan.decodedHeight)
        assertFalse(plan.downscaled)
    }

    @Test
    fun mediumImagesIgnoreSmallRenderTargets() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 1280,
            sourceHeight = 1280,
            targetWidth = 400,
            targetHeight = 400
        )

        assertEquals(1, plan.sampleSize)
        assertEquals(1280, plan.decodedWidth)
        assertEquals(1280, plan.decodedHeight)
        assertFalse(plan.downscaled)
    }

    @Test
    fun explicitTightBudgetStillDownscales1280Image() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 1280,
            sourceHeight = 1280,
            maxDecodedPixels = 1_000_000
        )

        assertEquals(2, plan.sampleSize)
        assertEquals(640, plan.decodedWidth)
        assertEquals(640, plan.decodedHeight)
        assertTrue(plan.downscaled)
    }

    @Test
    fun sourceJustAboveCeilingStillUsesRenderTarget() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 1281,
            sourceHeight = 1280,
            targetWidth = 400,
            targetHeight = 400
        )

        assertEquals(2, plan.sampleSize)
        assertEquals(641, plan.decodedWidth)
        assertEquals(640, plan.decodedHeight)
        assertTrue(plan.downscaled)
    }

    @Test
    fun panoramaUnderCeilingIgnoresSmallRenderTarget() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 4000,
            sourceHeight = 400,
            targetWidth = 200,
            targetHeight = 20
        )

        assertEquals(1, plan.sampleSize)
        assertEquals(4000, plan.decodedWidth)
        assertEquals(400, plan.decodedHeight)
        assertFalse(plan.downscaled)
    }

    @Test
    fun maxPixelCapIsEnforced() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 4000,
            sourceHeight = 4000,
            maxDecodedPixels = 1_000_000
        )

        assertEquals(4, plan.sampleSize)
        assertEquals(1000, plan.decodedWidth)
        assertEquals(1000, plan.decodedHeight)
        assertTrue(plan.decodedWidth.toLong() * plan.decodedHeight.toLong() <= 1_000_000L)
    }

    @Test
    fun roundedDimensionsNeverExceedPixelCap() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 2001,
            sourceHeight = 1999,
            maxDecodedPixels = 1_000_000
        )

        assertTrue(plan.decodedWidth.toLong() * plan.decodedHeight.toLong() <= 1_000_000L)
    }

    @Test
    fun unknownAndZeroDimensionsAreSafe() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 0,
            sourceHeight = 240,
            targetWidth = 100,
            targetHeight = 100
        )

        assertEquals(1, plan.sampleSize)
        assertEquals(0, plan.decodedWidth)
        assertEquals(240, plan.decodedHeight)
        assertFalse(plan.downscaled)

        val negative = ImageDecodePolicy.plan(-10, -20)
        assertEquals(1, negative.sampleSize)
        assertEquals(0, negative.decodedWidth)
        assertEquals(0, negative.decodedHeight)
    }

    @Test
    fun aspectRatioIsPreserved() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 4000,
            sourceHeight = 2000,
            targetWidth = 500,
            targetHeight = 500,
            maxDecodedPixels = 100_000_000
        )

        assertEquals(4, plan.sampleSize)
        assertEquals(1000, plan.decodedWidth)
        assertEquals(500, plan.decodedHeight)
        assertEquals(2.0, plan.decodedWidth.toDouble() / plan.decodedHeight.toDouble(), 0.001)
    }

    @Test
    fun targetLargerThanSourceUsesSampleSizeOne() {
        val plan = ImageDecodePolicy.plan(
            sourceWidth = 100,
            sourceHeight = 50,
            targetWidth = 1000,
            targetHeight = 1000,
            maxDecodedPixels = 10_000_000
        )

        assertEquals(1, plan.sampleSize)
        assertEquals(100, plan.decodedWidth)
        assertEquals(50, plan.decodedHeight)
        assertFalse(plan.downscaled)
    }

    @Test
    fun extremeSourceDoesNotOverflow() {
        val tight = ImageDecodePolicy.plan(
            sourceWidth = Int.MAX_VALUE,
            sourceHeight = Int.MAX_VALUE,
            maxDecodedPixels = 1_000_000
        )

        assertTrue(tight.sampleSize > 1)
        assertTrue(tight.decodedWidth > 0)
        assertTrue(tight.decodedHeight > 0)
        assertTrue(tight.decodedWidth.toLong() * tight.decodedHeight.toLong() <= 1_000_000L)

        val default = ImageDecodePolicy.plan(Int.MAX_VALUE, Int.MAX_VALUE)
        assertTrue(default.sampleSize > 1)
        assertTrue(default.decodedWidth.toLong() * default.decodedHeight.toLong() <=
            ImageDecodePolicy.DEFAULT_MAX_DECODED_PIXELS.toLong())
    }
}
