package com.tosin.docprocessor.domain.formatting

import com.tosin.docprocessor.domain.typography.FontSizePolicy

/**
 * Kerning policy (WF-D15).
 *
 * `TextStyle.kerningPoints`/`TextSpan.kerningPoints` store Word's "kern pairs
 * above X points" threshold losslessly for export. Android/Compose cannot
 * express a per-pair size threshold: the platform either applies the font's
 * `kern` OpenType feature or not. The renderer policy therefore maps any
 * authored threshold to "enable `kern`" — the best deterministic
 * approximation — while the domain value round-trips untouched.
 */
object KerningPolicy {

    /** OpenType feature settings enabling pair kerning, or null. */
    fun fontFeatureSettings(hasKerning: Boolean): String? =
        if (hasKerning) "kern" else null

    /** Whether a span carries an authored kerning threshold. */
    fun isEnabled(kerningPoints: Float?): Boolean = kerningPoints != null

    /** Sanitizes an authored threshold (points) for storage/render decisions. */
    fun sanitizePoints(points: Float?): Float? {
        val value = points ?: return null
        if (!value.isFinite()) return null
        return value.coerceIn(0f, 200f)
    }

    /** DOCX `w:kern` stores half-points. */
    fun toDocxHalfPoints(points: Double): Int =
        FontSizePolicy.toDocxHalfPoints(points.coerceIn(0.0, 200.0))
}
