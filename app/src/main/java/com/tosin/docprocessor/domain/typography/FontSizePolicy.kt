package com.tosin.docprocessor.domain.typography

/**
 * Canonical document font-size policy (WF-D7).
 *
 * `TextSpan.fontSize` and `TextStyle.fontSizePoints` are always points.
 * Compose uses `sp`; at the default Android density 1pt == 160/72sp before
 * the app/page scale is applied.
 */
object FontSizePolicy {
    const val MIN_POINTS = 1f
    const val MAX_POINTS = 400f
    const val DEFAULT_POINTS = 11f
    const val POINTS_TO_SP = 160f / 72f

    fun sanitizePoints(points: Float?): Float? {
        val value = points ?: return null
        if (!value.isFinite()) return null
        return value.coerceIn(MIN_POINTS, MAX_POINTS)
    }

    /** Points → Compose `sp` value (the numeric value used with `.sp`). */
    fun toComposeSpValue(points: Float, scale: Float = 1f): Float =
        (sanitizePoints(points) ?: DEFAULT_POINTS) * POINTS_TO_SP * scale.coerceAtLeast(0f)

    /** Compose `sp` value → document points for editor write-back. */
    fun toPoints(spValue: Float, scale: Float = 1f): Float? {
        if (!spValue.isFinite() || spValue <= 0f) return null
        val safeScale = scale.coerceAtLeast(0f).takeIf { it > 0f } ?: 1f
        return sanitizePoints((spValue / POINTS_TO_SP) / safeScale)
    }

    /** DOCX stores half-points; keep .5 precision where possible. */
    fun toDocxHalfPoints(points: Double): Int =
        (points.coerceIn(MIN_POINTS.toDouble(), MAX_POINTS.toDouble()) * 2.0).roundToInt()

    private fun Double.roundToInt(): Int = kotlin.math.round(this).toInt()
}
