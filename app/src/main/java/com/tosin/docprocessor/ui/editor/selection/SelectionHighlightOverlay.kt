package com.tosin.docprocessor.ui.editor.selection

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.DocumentSelection

/**
 * Paints edit-mode selection with one canvas layer instead of relying on each
 * `BasicTextField` to draw its own slice. This is the mobile counterpart of the
 * print canvas selection overlay and is the only painter of multi-block
 * highlights; `ThumbTextField` makes its own background transparent whenever a
 * document selection is active.
 */
@Composable
internal fun SelectionHighlightOverlay(
    registry: SelectionSurfaceRegistry,
    selection: DocumentSelection?,
    origin: Offset,
    modifier: Modifier = Modifier
) {
    val version by registry.version
    val colors = LocalTextSelectionColors.current
    val caretColor = MaterialTheme.colorScheme.primary
    val rects = remember(selection, version, origin) {
        selection?.let { selected ->
            registry.highlightRects(selected).map { it.translated(-origin.x, -origin.y) }
        }.orEmpty()
    }
    val caret = remember(selection, version, origin) {
        selection?.takeIf { it.collapsed }?.let { collapsed ->
            registry.caretRect(collapsed)?.translated(-origin.x, -origin.y)
        }
    }
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("selection-highlight-overlay")
            .semantics { contentDescription = "Selection highlight" }
    ) {
        val fill = colors.backgroundColor.copy(alpha = 0.35f)
        rects.forEach { rect ->
            drawRect(
                color = fill,
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width, rect.height)
            )
        }
        caret?.let { rect ->
            drawRect(
                color = caretColor,
                topLeft = Offset(rect.left, rect.top),
                size = Size(2.dp.toPx(), rect.height)
            )
        }
    }
}
