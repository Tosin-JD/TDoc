package com.tosin.docprocessor.domain.editor

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Geometry-backed selection and caret navigation for the logical text flow.
 *
 * The UI layer converts Compose `Offset`/`Rect`/`TextLayoutResult` into the
 * plain DTOs in [TextFlowGeometry]; this object keeps all document-order
 * decisions in pure Kotlin and consumes the same content offsets as
 * [CrossSelectionPolicy].
 */
object TextFlowSelectionPolicy {

    /** Surfaces sorted into document order. */
    fun orderedSurfaces(surfaces: List<SelectableSurface>): List<SelectableSurface> =
        surfaces.sortedWith(compareBy<SelectableSurface> { it.elementIndex }
            .thenBy { it.contentStart }
            .thenBy { it.surfaceKey })

    /** Live surface for [surfaceKey], or the first surface of [elementId]. */
    fun surfaceFor(
        surfaces: List<SelectableSurface>,
        surfaceKey: String
    ): SelectableSurface? = surfaces.firstOrNull { it.surfaceKey == surfaceKey }

    /** Anchor for [elementId] at [offset], using the surface key when known. */
    fun anchorFrom(
        surfaces: List<SelectableSurface>,
        elementId: String,
        offset: Int,
        surfaceKey: String? = null
    ): SelectionAnchor? {
        val surface = surfaceKey?.let { key ->
            surfaces.firstOrNull { it.surfaceKey == key && it.elementId == elementId }
        } ?: surfaces.firstOrNull { it.elementId == elementId }
        ?: return null
        return SelectionAnchor(
            surfaceKey = surface.surfaceKey,
            elementId = elementId,
            offset = offset.coerceIn(surface.contentStart, surface.contentEnd)
        )
    }

    /**
     * Resolves a root-coordinate point to a surface. Prefers a surface whose
     * bounds contain the point; otherwise accepts the closest surface within
     * [maxDistance] so margin drags still extend toward a nearby block.
     */
    fun resolveSurface(
        surfaces: List<SelectableSurface>,
        point: SelectionPoint,
        maxDistance: Float = 160f
    ): SelectableSurface? {
        if (surfaces.isEmpty()) return null
        val containing = surfaces
            .filter { it.bounds.contains(point) }
            .minByOrNull { it.bounds.centerDistanceSquared(point) }
        return containing ?: surfaces
            .filter { it.bounds.distanceSquared(point) <= maxDistance * maxDistance }
            .minByOrNull { it.bounds.distanceSquared(point) }
    }

    /** Maps a point to a field offset using the nearest measured line box. */
    fun fieldOffsetAt(surface: SelectableSurface, point: SelectionPoint): Int {
        val localY = point.y - surface.bounds.top
        val localX = point.x - surface.bounds.left
        val line = surface.lines.minByOrNull { candidate ->
            abs((candidate.top + candidate.bottom) / 2f - localY)
        }
        return (line?.offsetAtX(localX) ?: 0).coerceIn(0, surface.fieldLength)
    }

    /**
     * Resolves a root-coordinate point to a text offset. The UI registry can
     * refine [fieldOffset] with `TextLayoutResult.getOffsetForPosition`; this
     * line-box fallback is used by legacy surfaces and by pure unit tests.
     */
    fun hitTest(
        surfaces: List<SelectableSurface>,
        point: SelectionPoint,
        maxDistance: Float = 160f
    ): TextHit? {
        val surface = resolveSurface(surfaces, point, maxDistance) ?: return null
        val fieldOffset = fieldOffsetAt(surface, point)
        return TextHit(
            surface = surface,
            fieldOffset = fieldOffset,
            contentOffset = surface.fieldToContent(fieldOffset)
        )
    }

    /** Per-line highlight rectangles in the root coordinate space. */
    fun highlightRects(
        surfaces: List<SelectableSurface>,
        selection: DocumentSelection
    ): List<SelectionRect> {
        val slices = CrossSelectionPolicy.slices(selection.normalized())
        if (slices.isEmpty()) return emptyList()
        val rects = mutableListOf<SelectionRect>()
        orderedSurfaces(surfaces).forEach { surface ->
            val slice = slices[surface.elementId] ?: return@forEach
            val from = max(slice.min, surface.contentStart)
            val to = min(slice.max, surface.contentEnd)
            if (from >= to) return@forEach
            val fieldFrom = surface.contentToField(from)
            val fieldTo = surface.contentToField(to)
            surface.lines.forEach { line ->
                val start = max(fieldFrom, line.start)
                val end = min(fieldTo, line.end)
                if (start >= end) return@forEach
                val x1 = line.xAt(start)
                val x2 = line.xAt(end)
                val left = surface.bounds.left + min(x1, x2)
                val right = surface.bounds.left + max(x1, x2)
                val top = surface.bounds.top + line.top
                val bottom = surface.bounds.top + line.bottom
                if (right > left && bottom > top) {
                    rects += SelectionRect(left, top, right, bottom)
                }
            }
        }
        return rects
    }

    /** Caret rectangle for a collapsed selection, in root coordinates. */
    fun caretRect(
        surfaces: List<SelectableSurface>,
        selection: DocumentSelection
    ): SelectionRect? {
        if (!selection.collapsed) return null
        val surface = surfaces.firstOrNull { it.elementId == selection.elementId } ?: return null
        val fieldOffset = surface.contentToField(selection.min)
        val line = surface.lines.lineAt(fieldOffset) ?: surface.lines.firstOrNull() ?: return null
        val x = surface.bounds.left + line.xAt(fieldOffset)
        return SelectionRect(
            left = x - 1f,
            top = surface.bounds.top + line.top,
            right = x + 1f,
            bottom = surface.bounds.top + line.bottom
        )
    }

    /**
     * Moves a collapsed caret one step in [direction], crossing block
     * boundaries when the caret is on the leading/trailing edge or the
     * first/last visual line. Returns null when no neighbour exists so the
     * caller can leave the event to the field.
     */
    fun caretStep(
        surfaces: List<SelectableSurface>,
        current: SelectionAnchor,
        direction: CaretDirection
    ): SelectionAnchor? {
        val ordered = orderedSurfaces(surfaces).filter { it.contentEnd > it.contentStart }
        if (ordered.isEmpty()) return null
        val surface = surfaces.firstOrNull { it.surfaceKey == current.surfaceKey }
            ?: ordered.firstOrNull { it.elementId == current.elementId }
            ?: return null
        val index = ordered.indexOf(surface)
        if (index < 0) return null
        val offset = current.offset.coerceIn(surface.contentStart, surface.contentEnd)
        val fieldOffset = surface.contentToField(offset)

        fun target(surface: SelectableSurface, contentOffset: Int) =
            SelectionAnchor(surface.surfaceKey, surface.elementId, contentOffset)

        return when (direction) {
            CaretDirection.LEFT -> when {
                offset > surface.contentStart -> target(surface, offset - 1)
                index > 0 -> target(ordered[index - 1], ordered[index - 1].contentEnd)
                else -> null
            }

            CaretDirection.RIGHT -> when {
                offset < surface.contentEnd -> target(surface, offset + 1)
                index < ordered.lastIndex -> target(ordered[index + 1], ordered[index + 1].contentStart)
                else -> null
            }

            CaretDirection.UP, CaretDirection.DOWN -> {
                val line = surface.lines.lineAt(fieldOffset)
                val lineIndex = if (line == null) -1 else surface.lines.indexOf(line)
                val upward = direction == CaretDirection.UP
                val targetSurface: SelectableSurface
                val targetLine: LineBox?

                if (lineIndex >= 0 && (if (upward) lineIndex > 0 else lineIndex < surface.lines.lastIndex)) {
                    targetSurface = surface
                    targetLine = surface.lines[lineIndex + if (upward) -1 else 1]
                } else {
                    val neighbourIndex = index + if (upward) -1 else 1
                    if (neighbourIndex !in ordered.indices) return null
                    targetSurface = ordered[neighbourIndex]
                    targetLine = if (upward) targetSurface.lines.lastOrNull()
                    else targetSurface.lines.firstOrNull()
                }
                val x = line?.xAt(fieldOffset) ?: 0f
                val targetField = targetLine?.offsetAtX(x)
                    ?: if (upward) targetSurface.fieldLength else 0
                target(targetSurface, targetSurface.fieldToContent(targetField))
            }
        }
    }
}
