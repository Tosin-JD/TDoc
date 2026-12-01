package com.tosin.docprocessor.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.ui.components.table.model.TableCellUi
import com.tosin.docprocessor.ui.components.table.model.TableUiModel
import kotlin.math.max

/** Resolved border instructions for one side: width, contrast-safe colour, style. */
internal data class UiBorder(
    val widthPx: Float,
    val color: Color,
    val style: String?
)

/** Paints only document cell shading; absent shading stays transparent. */
internal fun DrawScope.drawCellBackground(
    cell: TableCellUi,
    model: TableUiModel,
    tokens: DocumentColorTokens,
    isDarkMode: Boolean
) {
    // Cell shading only — table/row/region shading is already resolved into
    // this value by the presentation mapper; nothing is added synthetically.
    DocumentTextColorResolver.resolveBackgroundColor(
        cell.backgroundColorSource, tokens, isDarkMode
    )?.let { drawRect(color = Color(it)) }
}

/** Paints authored borders and optional WF-B28 gridlines for one cell. */
internal fun DrawScope.drawCellBorders(
    placement: CellPlacement,
    model: TableUiModel,
    tokens: DocumentColorTokens,
    isDarkMode: Boolean,
    showGridlines: Boolean = true
) {
    val cell = placement.cell
    // Borders are contrast-resolved against the effective local background
    // (cell fill → table fill → page), not the page alone.
    val underCell = cell.backgroundColorSource
        ?.let { DocumentTextColorResolver.resolveBackgroundColor(it, tokens, isDarkMode) }
        ?: model.tableBackgroundSource
            ?.let { DocumentTextColorResolver.resolveBackgroundColor(it, tokens, isDarkMode) }
        ?: tokens.pageBackground
    val autoColor = Color(
        DocumentTextColorResolver.resolveBorderColor(null, tokens, isDarkMode, underCell)
    )

    val borders = if (cell.paintBordersResolved) {
        cell.borders ?: CellBorders()
    } else {
        // Legacy path: raw cell borders over the table-level fallback.
        val tableBorders = model.outerBorders ?: CellBorders()
        CellBorders(
            top = cell.borders?.top ?: tableBorders.top,
            right = cell.borders?.right ?: tableBorders.right,
            bottom = cell.borders?.bottom ?: tableBorders.bottom,
            left = cell.borders?.left ?: tableBorders.left
        )
    }

    drawBorderSide(
        borders.top,
        horizontal = true,
        atStart = true,
        autoColor = autoColor,
        tokens = tokens,
        isDarkMode = isDarkMode,
        backgroundArgb = underCell
    )
    drawBorderSide(
        borders.bottom,
        horizontal = true,
        atStart = false,
        autoColor = autoColor,
        tokens = tokens,
        isDarkMode = isDarkMode,
        backgroundArgb = underCell
    )
    drawBorderSide(
        borders.left,
        horizontal = false,
        atStart = true,
        autoColor = autoColor,
        tokens = tokens,
        isDarkMode = isDarkMode,
        backgroundArgb = underCell
    )
    drawBorderSide(
        borders.right,
        horizontal = false,
        atStart = false,
        autoColor = autoColor,
        tokens = tokens,
        isDarkMode = isDarkMode,
        backgroundArgb = underCell
    )

    // WF-B28: optional light gridlines for cells/sides with no authored border.
    if (showGridlines && !cell.paintBordersResolved) {
        val gridColor = Color(tokens.tableCellBorder).copy(alpha = 0f)
        if (borders.top == null) drawGridEdge(horizontal = true, atStart = true, color = gridColor)
        if (borders.bottom == null) drawGridEdge(horizontal = true, atStart = false, color = gridColor)
        if (borders.left == null) drawGridEdge(horizontal = false, atStart = true, color = gridColor)
        if (borders.right == null) drawGridEdge(horizontal = false, atStart = false, color = gridColor)
    }
}

private fun DrawScope.drawGridEdge(horizontal: Boolean, atStart: Boolean, color: Color) {
    val stroke = 1.dp.toPx()
    val center = stroke / 2f
    if (horizontal) {
        val y = if (atStart) center else size.height - center
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke)
    } else {
        val x = if (atStart) center else size.width - center
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = stroke)
    }
}

private fun DrawScope.drawBorderSide(
    border: Border?,
    horizontal: Boolean,
    atStart: Boolean,
    autoColor: Color,
    tokens: DocumentColorTokens,
    isDarkMode: Boolean,
    backgroundArgb: Int
) {
    val resolved = resolveUiBorder(border, autoColor, tokens, isDarkMode, backgroundArgb) ?: return
    val pathEffect = when (resolved.style?.lowercase()) {
        "dashed", "dashsmallgap", "dashdotstroke", "dotdash" ->
            PathEffect.dashPathEffect(floatArrayOf(resolved.widthPx * 4f, resolved.widthPx * 3f))

        "dotted", "dot" ->
            PathEffect.dashPathEffect(floatArrayOf(resolved.widthPx, resolved.widthPx * 2f))

        else -> null
    }
    drawEdge(resolved, horizontal, atStart, pathEffect)
}

private fun DrawScope.drawEdge(
    border: UiBorder,
    horizontal: Boolean,
    atStart: Boolean,
    pathEffect: PathEffect?
) {
    val center = border.widthPx / 2f
    val start: Offset
    val end: Offset
    if (horizontal) {
        val y = if (atStart) center else size.height - center
        start = Offset(0f, y)
        end = Offset(size.width, y)
    } else {
        val x = if (atStart) center else size.width - center
        start = Offset(x, 0f)
        end = Offset(x, size.height)
    }
    if (border.style?.lowercase() == "double") {
        val gap = border.widthPx * 1.5f
        val dx = if (horizontal) 0f else gap
        val dy = if (horizontal) gap else 0f
        drawLine(border.color, start, end, border.widthPx)
        drawLine(
            border.color,
            Offset(start.x + dx, start.y + dy),
            Offset(end.x + dx, end.y + dy),
            border.widthPx
        )
    } else {
        drawLine(
            color = border.color,
            start = start,
            end = end,
            strokeWidth = border.widthPx,
            pathEffect = pathEffect
        )
    }
}

/**
 * Resolves one border side to paint instructions. Returns null when the side
 * is unspecified or explicitly none — absent borders never become theme
 * grid lines.
 */
internal fun resolveUiBorder(
    border: Border?,
    autoColor: Color,
    tokens: DocumentColorTokens,
    isDarkMode: Boolean,
    backgroundArgb: Int
): UiBorder? {
    if (border == null) return null
    val style = border.style?.lowercase()
    if (style == "nil" || style == "none" || style == "zero") return null
    if (border.widthPoints != null && border.widthPoints <= 0.0) return null
    val widthPx = border.widthPoints?.toFloat()
        ?.let { max(it, 0.5f) * PT_TO_PX }
        ?: DEFAULT_BORDER_WIDTH_PX
    val parsed = DocumentTextColorResolver.parseColorString(border.color)
    val color = when {
        border.color.equals("auto", ignoreCase = true) -> autoColor
        border.color == null -> Color.Black
        parsed == null || ((parsed ushr 24) and 0xFF) == 0 ->
            Color(DocumentTextColorResolver.resolveBorderColor(border.color, tokens, isDarkMode, backgroundArgb))

        else ->
            Color(DocumentTextColorResolver.resolveBorderColorArgb(parsed, tokens, isDarkMode, backgroundArgb))
    }
    return UiBorder(
        widthPx = max(widthPx, 1f),
        color = color,
        style = style
    )
}
