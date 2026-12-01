package com.tosin.docprocessor.domain.typography

/**
 * Pure typography math for the reflowing mobile editor.
 *
 * Print layout converts document points with `160/72` because a physical page
 * is being fit to the screen. Mobile reflow instead keeps body text readable
 * (~14–15 sp for 11–12 pt) while preventing large headings from consuming the
 * viewport. The curve is:
 *
 * - 0–12 pt → `1.25 sp` per point;
 * - 12–24 pt → interpolate 15–24 sp (`0.75 sp` per point);
 * - 24 pt+ → `1 sp` per point, capped at [MAX_SP].
 */
object MobileTypographyPolicy {

    const val DEFAULT_POINTS = 11f
    const val MIN_POINTS = FontSizePolicy.MIN_POINTS
    const val MAX_POINTS = FontSizePolicy.MAX_POINTS

    const val BODY_POINTS_TO_SP = 1.25f
    const val BODY_CUTOFF_POINTS = 12f
    const val HEADING_START_POINTS = 24f

    const val MIN_SP = 11f
    const val MAX_SP = 48f

    /** Comfortable mobile line-height bounds as a multiple of the largest run. */
    const val MIN_LINE_HEIGHT_MULTIPLIER = 1.15f
    const val MAX_LINE_HEIGHT_MULTIPLIER = 1.45f

    const val BODY_CUTOFF_SP = BODY_CUTOFF_POINTS * BODY_POINTS_TO_SP
    const val HEADING_START_SP = 24f

    private const val HEADING_INTERPOLATED_SP_PER_POINT =
        (HEADING_START_SP - BODY_CUTOFF_SP) /
            (HEADING_START_POINTS - BODY_CUTOFF_POINTS)

    /** Document points → Compose `sp` value (the numeric value used with `.sp`). */
    fun toComposeSpValue(points: Float, scale: Float = 1f): Float {
        val safeScale = scale.coerceAtLeast(0f)
        val value = unboundedSp(sanitizeFontPoints(points)) * safeScale
        return if (value.isFinite()) value.coerceIn(MIN_SP, MAX_SP) else MIN_SP
    }

    /**
     * Compose `sp` value → effective document points. Used for the fallback
     * paragraph size so line-height maths stays in the same metric space as
     * authored run sizes.
     */
    fun toPoints(spValue: Float, scale: Float = 1f): Float? {
        if (!spValue.isFinite() || spValue <= 0f) return null
        val safeScale = scale.coerceAtLeast(0f).takeIf { it > 0f } ?: 1f
        val normalized = spValue / safeScale
        val points = when {
            normalized <= BODY_CUTOFF_SP -> normalized / BODY_POINTS_TO_SP
            normalized <= HEADING_START_SP -> BODY_CUTOFF_POINTS +
                (normalized - BODY_CUTOFF_SP) / HEADING_INTERPOLATED_SP_PER_POINT

            else -> HEADING_START_POINTS +
                (normalized - HEADING_START_SP) / 1f
        }
        return FontSizePolicy.sanitizePoints(points)
    }

    /**
     * Document points → Compose `dp` numeric value. Indentation and spacing use
     * the same readable curve as font sizes, but without the font-size floor.
     */
    fun pointsToDpValue(points: Float?, scale: Float = 1f): Float {
        val safePoints = points
            ?.takeIf { it.isFinite() }
            ?.coerceIn(0f, MAX_POINTS)
            ?: 0f
        val value = unboundedSp(safePoints) * scale.coerceAtLeast(0f)
        return if (value.isFinite()) value else 0f
    }

    /** Clamps a resolved line height into the mobile reading-comfort range. */
    fun clampLineHeightPt(rawPoints: Float, referenceFontSizePt: Float): Float {
        val reference = sanitizeFontPoints(referenceFontSizePt)
        val lower = reference * MIN_LINE_HEIGHT_MULTIPLIER
        val upper = reference * MAX_LINE_HEIGHT_MULTIPLIER
        return when {
            !rawPoints.isFinite() -> lower
            else -> rawPoints.coerceIn(lower, upper)
        }
    }

    private fun unboundedSp(points: Float): Float = when {
        points <= BODY_CUTOFF_POINTS -> points * BODY_POINTS_TO_SP
        points <= HEADING_START_POINTS -> BODY_CUTOFF_SP +
            (points - BODY_CUTOFF_POINTS) * HEADING_INTERPOLATED_SP_PER_POINT

        else -> HEADING_START_SP + (points - HEADING_START_POINTS)
    }

    private fun sanitizeFontPoints(points: Float): Float =
        points.takeIf { it.isFinite() }?.coerceIn(MIN_POINTS, MAX_POINTS) ?: DEFAULT_POINTS
}
