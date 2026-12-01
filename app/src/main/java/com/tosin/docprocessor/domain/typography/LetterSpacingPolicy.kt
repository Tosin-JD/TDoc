package com.tosin.docprocessor.domain.typography

/**
 * Letter/character spacing policy (WF-D14).
 *
 * `TextSpan.characterSpacing` is stored as twips (OOXML `w:spacing` units,
 * 20 twips = 1 point). Renderers need an em value so spacing scales with the
 * run's font size:
 *
 * ```text
 * em = (twips / 20) / fontSizePt
 * ```
 *
 * Both Android `TextPaint.letterSpacing` and Compose `SpanStyle.letterSpacing`
 * consume em units, so one conversion feeds both targets. Negative tracking
 * (condensed text) is preserved.
 */
object LetterSpacingPolicy {

    const val TWIPS_PER_POINT = 20f

    /** Sensible clamp for authored/document spacing in points. */
    const val MIN_POINTS = -720f
    const val MAX_POINTS = 720f

    /** Twips → points, clamped. Null/invalid → null. */
    fun pointsFromTwips(twips: Int?): Float? {
        val value = twips ?: return null
        val points = value / TWIPS_PER_POINT
        if (!points.isFinite()) return null
        return points.coerceIn(MIN_POINTS, MAX_POINTS)
    }

    /** Points → twips for writers/adapter round-trips. */
    fun twipsFromPoints(points: Float): Int =
        (points * TWIPS_PER_POINT).toInt()

    /**
     * Twips → em for a run at [fontSizePt]. Returns null for zero/invalid
     * spacing so callers can omit the span entirely.
     */
    fun emFromTwips(twips: Int?, fontSizePt: Float): Float? {
        val points = pointsFromTwips(twips)?.takeIf { it != 0f } ?: return null
        val size = fontSizePt.takeIf { it.isFinite() && it > 0f } ?: return null
        return points / size
    }

    /** Points → em (used when a patch carries points directly). */
    fun emFromPoints(points: Float, fontSizePt: Float): Float? {
        val sanitized = points.takeIf { it.isFinite() && it != 0f }
            ?.coerceIn(MIN_POINTS, MAX_POINTS) ?: return null
        val size = fontSizePt.takeIf { it.isFinite() && it > 0f } ?: return null
        return sanitized / size
    }

    /** Em → points (inverse of [emFromPoints], for diagnostics/export). */
    fun pointsFromEm(em: Float, fontSizePt: Float): Float? {
        if (!em.isFinite() || em == 0f) return null
        val size = fontSizePt.takeIf { it.isFinite() && it > 0f } ?: return null
        return (em * size).coerceIn(MIN_POINTS, MAX_POINTS)
    }
}
