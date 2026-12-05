package com.tosin.docprocessor.ui.editor.selection

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.tosin.docprocessor.domain.editor.DocumentSelection

/**
 * TODO10B B.5/B.6 — decides which selection authority paints the visible
 * selection. Pure function, unit-testable.
 *
 * | activeSelection shape                              | Owner          |
 * |----------------------------------------------------|----------------|
 * | null / collapsed                                  | native field   |
 * | single Range on the IME-owning element            | native field   |
 * | Parts (≥2 parts) or Range on another element      | overlay (all)  |
 * | degenerate single-part Parts                      | treated as Range |
 */
enum class SelectionRenderAuthority { NATIVE_FIELD, OVERLAY_ALL }

object SelectionRenderAuthorityPolicy {

    fun forSelection(
        selection: DocumentSelection?,
        activeEditingElementId: String?,
        activeElementHasField: Boolean = true
    ): SelectionRenderAuthority {
        if (selection == null || selection.collapsed) return SelectionRenderAuthority.NATIVE_FIELD
        val ranges = when (selection) {
            is DocumentSelection.Range -> listOf(selection)
            is DocumentSelection.Parts -> selection.parts
        }
        if (ranges.size != 1) return SelectionRenderAuthority.OVERLAY_ALL
        val only = ranges.single()
        // A single-element selection is native only when the IME-owning
        // field actually exists (paragraphs). Headings and other read-only
        // surfaces have no field, so the overlay must paint them.
        return if (only.elementId == activeEditingElementId && activeElementHasField) {
            SelectionRenderAuthority.NATIVE_FIELD
        } else {
            SelectionRenderAuthority.OVERLAY_ALL
        }
    }
}

/**
 * Draw-only overlay that paints per-line selection rects for every surface
 * covered by [selection], including surfaces with no mounted text field.
 *
 * Mounted as a sibling *after* the LazyColumn inside a Box so it draws
 * above item content. It has no pointer input — touches pass through.
 * Recompose triggers: [registry]'s version state (geometry changes),
 * [selection] changes, and scroll (bounds re-register via
 * `onGloballyPositioned`).
 *
 * @param origin root-space origin of this canvas; rects are converted from
 *   root space into local draw space.
 */
@Composable
fun DocumentSelectionHighlightLayer(
    registry: SelectionSurfaceRegistry,
    selection: DocumentSelection?,
    origin: Offset,
    color: Color,
    modifier: Modifier = Modifier
) {
    // Read the version state so geometry changes recompose this layer.
    @Suppress("UNUSED_EXPRESSION")
    registry.version.value
    if (selection == null || selection.collapsed) return
    Canvas(modifier = modifier) {
        registry.highlightRects(selection).forEach { rect ->
            drawSelectionRect(rect, origin, color)
        }
    }
}

private fun DrawScope.drawSelectionRect(
    rect: androidx.compose.ui.geometry.Rect,
    origin: Offset,
    color: Color
) {
    drawRect(
        color = color,
        topLeft = Offset(rect.left - origin.x, rect.top - origin.y),
        size = androidx.compose.ui.geometry.Size(
            (rect.right - rect.left).coerceAtLeast(0f),
            (rect.bottom - rect.top).coerceAtLeast(0f)
        )
    )
}
