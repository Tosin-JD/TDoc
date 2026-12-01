package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.style.BorderLineStyle
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterBorder

/**
 * Pure normalisation of authored header/footer separator borders (WF-K13).
 * Maps DOCX `w:pBdr` values (`single|double|dashed|dotted|none`) and ODF
 * `fo:border` values (`solid|double|dashed|dotted|none`) onto
 * [BorderLineStyle]; zero width disables the separator.
 */
object HeaderFooterBorderPolicy {

    /** Resolved draw spec in points, ready for renderers. */
    data class BorderDrawSpec(
        val lineStyle: BorderLineStyle,
        val widthPt: Float,
        val color: String?,
        val paddingPt: Float,
        val enabled: Boolean
    ) {
        companion object {
            val DISABLED = BorderDrawSpec(
                lineStyle = BorderLineStyle.NONE,
                widthPt = 0f,
                color = null,
                paddingPt = 0f,
                enabled = false
            )
        }
    }

    private const val TWIPS_PER_POINT = 20f

    /** DOCX `w:pBdr` border value → line style (`none` disables). */
    fun fromDocxValue(value: String?): BorderLineStyle = when (value?.trim()?.lowercase()) {
        "none" -> BorderLineStyle.NONE
        "double" -> BorderLineStyle.DOUBLE
        "dashed" -> BorderLineStyle.DASHED
        "dotted" -> BorderLineStyle.DOTTED
        "dashdot", "wave" -> BorderLineStyle.DASHED
        else -> BorderLineStyle.SINGLE
    }

    /** ODF `fo:border`/`style:border-line-width` style name → line style. */
    fun fromOdfValue(value: String?): BorderLineStyle = when (value?.trim()?.lowercase()) {
        "none" -> BorderLineStyle.NONE
        "double" -> BorderLineStyle.DOUBLE
        "dashed" -> BorderLineStyle.DASHED
        "dotted" -> BorderLineStyle.DOTTED
        else -> BorderLineStyle.SINGLE
    }

    /**
     * Normalises an authored border into a draw spec. A border with width 0,
     * style `NONE`, or `isEnabled = false` resolves to [BorderDrawSpec.DISABLED].
     * Padding is clamped to a sane non-negative range.
     */
    fun resolve(border: HeaderFooterBorder?): BorderDrawSpec {
        if (border == null) return BorderDrawSpec.DISABLED
        val widthPt = border.widthTwips / TWIPS_PER_POINT
        val paddingPt = (border.paddingTwips / TWIPS_PER_POINT).coerceIn(0f, 72f)
        val enabled = border.isEnabled &&
                border.style != BorderLineStyle.NONE &&
                border.widthTwips > 0
        if (!enabled) return BorderDrawSpec.DISABLED
        return BorderDrawSpec(
            lineStyle = border.style,
            widthPt = widthPt.coerceAtLeast(0.25f),
            color = border.color?.takeIf { it.isNotBlank() },
            paddingPt = paddingPt,
            enabled = true
        )
    }

    /** True when the spec should draw a separator line. */
    fun draws(spec: BorderDrawSpec): Boolean = spec.enabled && spec.widthPt > 0f
}
