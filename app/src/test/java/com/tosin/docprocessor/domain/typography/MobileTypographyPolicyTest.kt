package com.tosin.docprocessor.domain.typography

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure mobile reflow typography tests (TODO3). */
class MobileTypographyPolicyTest {

    @Test
    fun `body points map to readable sp without print scale`() {
        assertEquals(13.75f, MobileTypographyPolicy.toComposeSpValue(11f), 0.001f)
        assertEquals(15f, MobileTypographyPolicy.toComposeSpValue(12f), 0.001f)
    }

    @Test
    fun `large headings stay near their authored point size`() {
        assertEquals(24f, MobileTypographyPolicy.toComposeSpValue(24f), 0.001f)
        assertEquals(28f, MobileTypographyPolicy.toComposeSpValue(28f), 0.001f)
    }

    @Test
    fun `font sizes have a readable floor and a viewport ceiling`() {
        assertEquals(MobileTypographyPolicy.MIN_SP, MobileTypographyPolicy.toComposeSpValue(1f), 0.001f)
        assertEquals(MobileTypographyPolicy.MAX_SP, MobileTypographyPolicy.toComposeSpValue(400f), 0.001f)
    }

    @Test
    fun `sp to points inverse supports fallback base styles`() {
        assertEquals(11f, MobileTypographyPolicy.toPoints(13.75f) ?: 0f, 0.01f)
        assertEquals(12f, MobileTypographyPolicy.toPoints(15f) ?: 0f, 0.01f)
        assertEquals(24f, MobileTypographyPolicy.toPoints(24f) ?: 0f, 0.01f)
        assertEquals(
            12f + (16f - MobileTypographyPolicy.BODY_CUTOFF_SP) / 0.75f,
            MobileTypographyPolicy.toPoints(16f) ?: 0f,
            0.01f
        )
        assertNull(MobileTypographyPolicy.toPoints(0f))
    }

    @Test
    fun `line height is clamped to comfortable mobile bounds`() {
        val reference = 12f
        val lower = MobileTypographyPolicy.clampLineHeightPt(3f, reference)
        val upper = MobileTypographyPolicy.clampLineHeightPt(60f, reference)
        assertEquals(reference * MobileTypographyPolicy.MIN_LINE_HEIGHT_MULTIPLIER, lower, 0.001f)
        assertEquals(reference * MobileTypographyPolicy.MAX_LINE_HEIGHT_MULTIPLIER, upper, 0.001f)
    }
}
