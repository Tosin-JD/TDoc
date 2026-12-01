package com.tosin.docprocessor.domain.typography

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure hanging-indent safety tests for mobile reflow (TODO3). */
class MobileIndentationPolicyTest {

    @Test
    fun `hanging indent with zero left indent never starts left of the margin`() {
        val result = MobileIndentationPolicy.resolve(
            leftTwips = 0,
            firstLineTwips = -720,
            hangingTwips = null
        )
        assertEquals(0f, result.startDp, 0.001f)
        assertEquals(0f, result.firstLineSp, 0.001f)
        assertEquals(36f, result.restLineSp, 0.001f)
    }

    @Test
    fun `hanging indent keeps marker left of wrapped text when left is larger`() {
        val result = MobileIndentationPolicy.resolve(
            leftTwips = 720,
            firstLineTwips = null,
            hangingTwips = 360
        )
        assertEquals(16.5f, result.startDp, 0.001f)
        assertEquals(0f, result.firstLineSp, 0.001f)
        assertEquals(19.5f, result.restLineSp, 0.001f)
    }

    @Test
    fun `negative first line indent is normalised as a hanging indent`() {
        val result = MobileIndentationPolicy.resolve(
            leftTwips = 720,
            firstLineTwips = -360,
            hangingTwips = null
        )
        assertEquals(16.5f, result.startDp, 0.001f)
        assertEquals(19.5f, result.restLineSp, 0.001f)
    }

    @Test
    fun `positive first line indent stays on the first line`() {
        val result = MobileIndentationPolicy.resolve(
            leftTwips = 360,
            firstLineTwips = 240,
            hangingTwips = null,
            rightTwips = 120
        )
        assertEquals(19.5f, result.startDp, 0.001f)
        assertEquals(15f, result.firstLineSp, 0.001f)
        assertEquals(0f, result.restLineSp, 0.001f)
        assertEquals(7.5f, result.endDp, 0.001f)
    }

    @Test
    fun `deep nesting is capped to keep paragraphs readable`() {
        val result = MobileIndentationPolicy.resolve(
            leftTwips = 2880,
            firstLineTwips = null,
            hangingTwips = null,
            rightTwips = 2880
        )
        assertEquals(MobileIndentationPolicy.MAX_INDENT_DP, result.startDp, 0.001f)
        assertEquals(MobileIndentationPolicy.MAX_INDENT_DP, result.endDp, 0.001f)
        assertEquals(0f, result.firstLineSp, 0.001f)
        assertEquals(0f, result.restLineSp, 0.001f)
    }

    @Test
    fun `combined start and hanging indent never exceed the mobile cap`() {
        val result = MobileIndentationPolicy.resolve(
            leftTwips = 2880,
            firstLineTwips = null,
            hangingTwips = 720
        )
        assertEquals(MobileIndentationPolicy.MAX_INDENT_DP,
            result.startDp + result.restLineSp, 0.001f)
    }
}
