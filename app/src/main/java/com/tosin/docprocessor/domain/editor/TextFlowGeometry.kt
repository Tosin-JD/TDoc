package com.tosin.docprocessor.domain.editor

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Plain geometry DTOs shared by cross-block caret/selection policies.
 *
 * These types deliberately have no Android or Compose dependency: the UI
 * layer converts `Offset`/`Rect`/`TextLayoutResult` into these values before
 * calling the pure policies in [CrossSelectionPolicy].
 */

data class SelectionPoint(val x: Float, val y: Float)

data class SelectionRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun contains(point: SelectionPoint): Boolean =
        point.x >= left && point.x <= right && point.y >= top && point.y <= bottom

    fun distanceSquared(point: SelectionPoint): Float {
        val dx = when {
            point.x < left -> left - point.x
            point.x > right -> point.x - right
            else -> 0f
        }
        val dy = when {
            point.y < top -> top - point.y
            point.y > bottom -> point.y - bottom
            else -> 0f
        }
        return dx * dx + dy * dy
    }

    /** Converts a root-coordinate rectangle into this container's local space. */
    fun translated(dx: Float, dy: Float): SelectionRect =
        copy(left = left - dx, top = top - dy, right = right - dx, bottom = bottom - dy)

    /**
     * Signed scroll distance for a drag point near this viewport. Positive
     * values scroll toward later content. Returns zero in the safe middle band.
     */
    fun autoScrollDelta(y: Float, edge: Float, maxSpeed: Float): Float = when {
        edge <= 0f -> 0f
        y < top + edge -> -((top + edge - y) / edge).coerceIn(0f, 1f) * maxSpeed
        y > bottom - edge -> ((y - (bottom - edge)) / edge).coerceIn(0f, 1f) * maxSpeed
        else -> 0f
    }
}

/** One measured text line of an editable surface. Offsets are field offsets. */
data class LineBox(
    val start: Int,
    val end: Int,
    val top: Float,
    val bottom: Float,
    val left: Float,
    val right: Float
)

/**
 * One editable Compose field projected into document selection space.
 *
 * [surfaceKey] is unique among all live fields (print fragments of one logical
 * element share [elementId] but have different keys). [contentStart] and
 * [contentEnd] are content offsets in the logical element; list labels and
 * field-local prefixes are excluded via [fieldOffsetStart].
 */
data class SelectableSurface(
    val surfaceKey: String,
    val elementId: String,
    val elementIndex: Int,
    val kind: DocumentSelection.Kind,
    val bounds: SelectionRect,
    val lines: List<LineBox>,
    val fieldLength: Int,
    val fieldOffsetStart: Int,
    val contentStart: Int,
    val contentEnd: Int,
    val offsetBase: Int
) {
    /** Converts a field-local offset into a logical content offset. */
    fun fieldToContent(fieldOffset: Int): Int =
        (offsetBase + fieldOffset - fieldOffsetStart).coerceIn(contentStart, contentEnd)

    /** Converts a logical content offset into a field-local offset. */
    fun contentToField(contentOffset: Int): Int =
        (contentOffset - offsetBase + fieldOffsetStart).coerceIn(0, fieldLength)
}

enum class CaretDirection { LEFT, RIGHT, UP, DOWN }

/** Caret/selection endpoint in both surface and document coordinates. */
data class SelectionAnchor(
    val surfaceKey: String,
    val elementId: String,
    val offset: Int
)

/** Result of resolving a pointer position against a registered surface. */
data class TextHit(
    val surface: SelectableSurface,
    val fieldOffset: Int,
    val contentOffset: Int
)

internal fun LineBox.offsetAtX(x: Float): Int {
    if (end <= start) return start.coerceIn(start, end)
    val fraction = if (right > left) {
        ((x - left) / (right - left)).coerceIn(0f, 1f)
    } else {
        0f
    }
    return (start + (fraction * (end - start)).roundToInt()).coerceIn(start, end)
}

internal fun LineBox.xAt(offset: Int): Float {
    if (end <= start) return left
    val fraction = ((offset - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
    return left + fraction * (right - left)
}

/**
 * Line owning a caret offset. Compose line ends are exclusive, so an offset at
 * a wrap boundary belongs to the following line until the end of the field.
 */
internal fun List<LineBox>.lineAt(fieldOffset: Int): LineBox? =
    firstOrNull { fieldOffset >= it.start && fieldOffset < it.end }
        ?: lastOrNull { fieldOffset == it.end }
        ?: firstOrNull { it.start <= fieldOffset && it.end >= fieldOffset }
        ?: firstOrNull()

internal fun SelectionRect.centerDistanceSquared(point: SelectionPoint): Float {
    val dx = point.x - (left + right) / 2f
    val dy = point.y - (top + bottom) / 2f
    return dx * dx + dy * dy
}

internal fun Int.clampTo(from: Int, to: Int): Int = max(from, min(this, to)).let {
    if (from <= to) it.coerceIn(from, to) else it
}

internal fun Float.clampToRange(lo: Float, hi: Float): Float =
    if (hi >= lo) coerceIn(lo, hi) else lo

internal fun hypot(a: Float, b: Float): Float = sqrt(a * a + b * b)
