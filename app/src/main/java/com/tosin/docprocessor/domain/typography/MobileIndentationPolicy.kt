package com.tosin.docprocessor.domain.typography

/**
 * Pure mobile indentation maths.
 *
 * Word paragraphs store hanging indents as `(left, -hanging)` or `(left, hanging)`
 * depending on the producer. Both forms are normalised here so the first line
 * (the bullet/number) never starts left of the container's content box: if the
 * left indent is smaller than the hanging indent, the start is clamped to zero
 * and the hanging distance moves to wrapped lines instead.
 */
object MobileIndentationPolicy {

    const val TWIPS_PER_POINT = 20f

    /** ~35% of a 360 dp phone; deeply nested paragraphs stay readable. */
    const val MAX_INDENT_DP = 120f

    data class Indentation(
        val startDp: Float,
        val firstLineSp: Float,
        val restLineSp: Float,
        val endDp: Float
    )

    fun resolve(
        leftTwips: Int?,
        firstLineTwips: Int?,
        hangingTwips: Int?,
        rightTwips: Int? = null,
        scale: Float = 1f
    ): Indentation {
        val left = MobileTypographyPolicy.pointsToDpValue(twipsToPoints(leftTwips), scale)
            .coerceAtLeast(0f)
        val end = MobileTypographyPolicy.pointsToDpValue(twipsToPoints(rightTwips), scale)
            .coerceAtLeast(0f)
            .coerceAtMost(MAX_INDENT_DP)

        val authoredHanging = MobileTypographyPolicy.pointsToDpValue(
            twipsToPoints(hangingTwips), scale
        )
        val authoredFirstLine = MobileTypographyPolicy.pointsToDpValue(
            twipsToPoints(firstLineTwips), scale
        )
        // A negative first-line indent is the OOXML spelling of a hanging indent.
        val negativeFirstLine = firstLineTwips
            ?.takeIf { it < 0 }
            ?.let { MobileTypographyPolicy.pointsToDpValue(-twipsToPoints(it), scale) }
            ?: 0f
        val hanging = maxOf(authoredHanging, negativeFirstLine)

        return if (hanging > 0f) {
            val cappedHanging = hanging.coerceAtMost(MAX_INDENT_DP)
            val rawStart = (left - cappedHanging).coerceAtLeast(0f)
            val start = rawStart.coerceAtMost(MAX_INDENT_DP)
            val rest = cappedHanging.coerceAtMost((MAX_INDENT_DP - start).coerceAtLeast(0f))
            Indentation(
                startDp = start,
                firstLineSp = 0f,
                restLineSp = rest,
                endDp = end
            )
        } else {
            val start = left.coerceAtMost(MAX_INDENT_DP)
            val first = authoredFirstLine.coerceAtMost((MAX_INDENT_DP - start).coerceAtLeast(0f))
            Indentation(
                startDp = start,
                firstLineSp = first,
                restLineSp = 0f,
                endDp = end
            )
        }
    }

    private fun twipsToPoints(twips: Int?): Float = (twips ?: 0) / TWIPS_PER_POINT
}
