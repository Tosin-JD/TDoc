package com.tosin.docprocessor.domain.editor

/**
 * Geometry-only caret/selection-handle math kept independent of Compose and
 * Android so boundary behaviour is unit-testable.
 */
object CaretHandleMath {

    fun coerceOffset(offset: Int, textLength: Int): Int =
        offset.coerceIn(0, textLength.coerceAtLeast(0))

    fun selectionAfterDrag(
        rawOffset: Int,
        textLength: Int,
        anchor: Int,
        movingStart: Boolean
    ): IntRange {
        val target = coerceOffset(rawOffset, textLength)
        val fixed = coerceOffset(anchor, textLength)
        return if (movingStart) {
            target..fixed.coerceAtLeast(target)
        } else {
            fixed.coerceAtMost(target)..target
        }
    }

    fun isAtTextStart(offset: Int): Boolean = offset <= 0

    fun isAtTextEnd(offset: Int, textLength: Int): Boolean =
        offset >= textLength.coerceAtLeast(0)
}
