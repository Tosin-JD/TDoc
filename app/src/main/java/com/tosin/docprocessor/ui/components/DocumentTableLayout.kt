package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.components.table.TableColumnSizer
import com.tosin.docprocessor.ui.components.table.TableLayoutConfig
import com.tosin.docprocessor.ui.components.table.model.CellTextAlignment
import com.tosin.docprocessor.ui.components.table.model.TableUiModel
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme
import kotlin.math.max

/**
 * Responsive document table that paints only document-authored formatting.
 *
 * - Fills the available width when it fits; becomes horizontally scrollable
 *   when columns overflow (small screens).
 * - No rounded clipping, theme fill, synthetic borders, zebra rows or header
 *   typography: an unstyled document table renders transparent, square and
 *   borderless.
 * - Honours merged cells (`colSpan`/`rowSpan`), resolved cell/row/table
 *   shading, per-side borders, cell margins and rich styled spans.
 *
 * The composable is a dumb view over an immutable [TableUiModel]; all layout
 * math lives in [TableColumnSizer] and the custom [Layout] in [TableGrid].
 */
@Composable
public fun DocumentTable(
    model: TableUiModel,
    modifier: Modifier = Modifier,
    config: TableLayoutConfig = TableLayoutConfig.Default,
    showGridlines: Boolean = true,
    isEditable: Boolean = false,
    onCellEdit: ((row: Int, col: Int, content: AnnotatedString) -> Unit)? = null,
    typographyMode: TypographyMode = TypographyMode.PRINT,
    /** Grid coordinates of the cell currently being edited in place. */
    activeCell: Pair<Int, Int>? = null,
    /** Composes the editor shown inside the active cell. */
    cellEditor: (@Composable (row: Int, column: Int) -> Unit)? = null,
    /** Owning table element id for cell selection-surface registration (TODO10D). */
    tableId: String? = null,
    /** Index of the table in `documentElements` for surface document order. */
    elementIndex: Int? = null
) {
    if (model.isEmpty) return

    val isDarkMode = LocalAppIsDarkTheme.current
    val tokens = if (isDarkMode) DocumentColorTokens.Dark else DocumentColorTokens.Light
    val scrollState = rememberScrollState()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = com.tosin.docprocessor.domain.editor.DocumentAccessibilityPolicy
                    .tableDescription(
                        rowCount = model.rows.size,
                        columnCount = model.columnCount
                    )
            }
    ) {
        // Bootstrap `.table-responsive` semantics: keep natural column widths
        // inside a horizontally scrollable wrapper. The readability floor is
        // viewport-aware so phones get narrower minimum columns (a layout
        // affordance, not document styling).
        val effectiveConfig = remember(config, maxWidth) {
            val minWidthDp = when {
                maxWidth < 360.dp -> minOf(config.minColumnWidthDp, 36f)
                maxWidth < 600.dp -> minOf(config.minColumnWidthDp, 44f)
                else -> config.minColumnWidthDp
            }
            if (minWidthDp == config.minColumnWidthDp) config
            else config.copy(minColumnWidthDp = minWidthDp)
        }
        val layout = remember(model, maxWidth, effectiveConfig) {
            TableColumnSizer.compute(
                columnWeights = model.columnWeights,
                availableWidthDp = maxWidth.value,
                config = effectiveConfig,
                preferredWidthsDp = model.sourceWidthsPt
                    .takeIf { it.size == model.columnCount }
                    ?.map { pointsToDp(it.toDouble()) }
            )
        }
        // A document-authored width narrower than the viewport sizes the table
        // to that width (aligned per `w:jc`/ODF align) instead of stretching.
        val authoredWidthDp = model.preferredWidthPt
            ?.let { pointsToDp(it.toDouble()) }
            ?.takeIf { it in 1f..maxWidth.value }
        val tableWidth = when {
            layout.requiresScroll -> layout.totalWidthDp.dp
            authoredWidthDp != null -> authoredWidthDp.dp
            else -> maxWidth
        }
        val tableAlignment = when (model.tableAlignment) {
            CellTextAlignment.CENTER -> Alignment.TopCenter
            CellTextAlignment.END -> Alignment.TopEnd
            else -> Alignment.TopStart
        }

        Box(
            modifier = Modifier
                .align(tableAlignment)
                .horizontalScroll(scrollState)
                .testTag("table-scroll")
        ) {
            Box(
                modifier = Modifier
                    .width(tableWidth)
                    // Table-level document shading only; absent shading stays transparent.
                    .background(
                        DocumentTextColorResolver.resolveBackgroundColor(
                            model.tableBackgroundSource, tokens, isDarkMode
                        )?.let { Color(it) } ?: Color.Transparent
                    )
            ) {
                TableGrid(
                    model = model,
                    columnWidthsDp = layout.columnWidthsDp,
                    config = config,
                    tokens = tokens,
                    isDarkMode = isDarkMode,
                    showGridlines = showGridlines,
                    isEditable = isEditable,
                    onCellEdit = onCellEdit,
                    typographyMode = typographyMode,
                    activeCell = activeCell,
                    cellEditor = cellEditor,
                    tableId = tableId,
                    elementIndex = elementIndex
                )
            }
        }
    }
}

/**
 * Custom layout for the table grid: measures text at fixed column widths,
 * derives row heights (including spans), then places three layers per cell —
 * background, borders, text — so a later cell's shading never overdraws a
 * neighbour's border stroke.
 */
@Composable
internal fun TableGrid(
    model: TableUiModel,
    columnWidthsDp: List<Float>,
    config: TableLayoutConfig,
    tokens: DocumentColorTokens,
    isDarkMode: Boolean,
    showGridlines: Boolean = true,
    isEditable: Boolean = false,
    onCellEdit: ((row: Int, col: Int, content: AnnotatedString) -> Unit)? = null,
    typographyMode: TypographyMode = TypographyMode.PRINT,
    activeCell: Pair<Int, Int>? = null,
    cellEditor: (@Composable (row: Int, column: Int) -> Unit)? = null,
    tableId: String? = null,
    elementIndex: Int? = null
) {
    val placements = remember(model, columnWidthsDp.size) {
        buildList {
            model.rows.forEachIndexed { rowIndex, row ->
                row.cells.forEachIndexed { columnIndex, cell ->
                    if (cell.isCovered || columnIndex >= model.columnCount) return@forEachIndexed
                    add(CellPlacement(rowIndex, columnIndex, cell))
                }
            }
        }
    }

    Layout(
        content = {
            placements.forEach { placement ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            drawCellBackground(placement.cell, model, tokens, isDarkMode)
                        }
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            drawCellBorders(placement, model, tokens, isDarkMode, showGridlines)
                        }
                )
                CellText(
                    placement = placement,
                    tokens = tokens,
                    isDarkMode = isDarkMode,
                    isEditable = isEditable && placement.cell.isCellEditable && onCellEdit != null,
                    onCellEdit = onCellEdit,
                    typographyMode = typographyMode,
                    editor = if (
                        isEditable &&
                        cellEditor != null &&
                        placement.rowIndex == activeCell?.first &&
                        placement.columnIndex == activeCell?.second
                    ) {
                        { cellEditor(placement.rowIndex, placement.columnIndex) }
                    } else {
                        null
                    },
                    tableId = tableId,
                    elementIndex = elementIndex
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val columnCount = model.columnCount.coerceAtLeast(1)
        val columnWidthsPx = FloatArray(columnCount) { index ->
            columnWidthsDp.getOrElse(index) { config.minColumnWidthDp }.dp.toPx()
        }
        val reportedWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
        if (reportedWidth > 0) {
            val drift = reportedWidth - columnWidthsPx.sum()
            val last = columnWidthsPx.lastIndex
            columnWidthsPx[last] = (columnWidthsPx[last] + drift).coerceAtLeast(1f)
        }
        val columnOffsets = FloatArray(columnCount + 1)
        for (column in 0 until columnCount) {
            columnOffsets[column + 1] = columnOffsets[column] + columnWidthsPx[column]
        }
        val tableWidthPx = columnOffsets.last().toInt().coerceAtLeast(1)
        val rowCount = model.rows.size.coerceAtLeast(1)
        val minRowHeightPx = DEFAULT_CELL_PADDING_PX * 2f

        // Measure text first (fixed width, free height) to derive row heights.
        val contentPlaceables = placements.mapIndexed { index, placement ->
            val span = placement.cell.colSpan.coerceIn(1, columnCount - placement.columnIndex)
            val cellWidthPx = (columnOffsets[placement.columnIndex + span] -
                    columnOffsets[placement.columnIndex]).toInt().coerceAtLeast(1)
            measurables[index * 3 + 2].measure(Constraints.fixedWidth(cellWidthPx))
        }

        val rowHeights = FloatArray(rowCount) { minRowHeightPx }
        placements.forEachIndexed { index, placement ->
            val span = placement.cell.rowSpan.coerceIn(1, rowCount - placement.rowIndex)
            if (span == 1) {
                rowHeights[placement.rowIndex] = max(
                    rowHeights[placement.rowIndex],
                    contentPlaceables[index].height.toFloat()
                )
            }
        }
        placements
            .withIndex()
            .filter { (_, placement) -> placement.cell.rowSpan > 1 }
            .sortedBy { (_, placement) -> placement.cell.rowSpan }
            .forEach { (index, placement) ->
                val span = placement.cell.rowSpan.coerceIn(1, rowCount - placement.rowIndex)
                val endRow = (placement.rowIndex + span).coerceAtMost(rowCount)
                if (endRow <= placement.rowIndex) return@forEach
                val required = contentPlaceables[index].height.toFloat()
                val current = (placement.rowIndex until endRow).sumOf { rowHeights[it].toDouble() }.toFloat()
                if (required > current) {
                    val extra = (required - current) / (endRow - placement.rowIndex)
                    for (row in placement.rowIndex until endRow) rowHeights[row] += extra
                }
            }

        val rowOffsets = FloatArray(rowCount + 1)
        for (row in 0 until rowCount) {
            rowOffsets[row + 1] = rowOffsets[row] + rowHeights[row].coerceAtLeast(minRowHeightPx)
        }
        val tableHeightPx = rowOffsets.last().toInt().coerceAtLeast(1)

        // Measure the background and border layers for every placement.
        val backgroundPlaceables = placements.mapIndexed { index, placement ->
            val colSpan = placement.cell.colSpan.coerceIn(1, columnCount - placement.columnIndex)
            val rowSpan = placement.cell.rowSpan.coerceIn(1, rowCount - placement.rowIndex)
            val widthPx = (columnOffsets[placement.columnIndex + colSpan] -
                    columnOffsets[placement.columnIndex]).toInt().coerceAtLeast(1)
            val heightPx = (rowOffsets[placement.rowIndex + rowSpan] -
                    rowOffsets[placement.rowIndex]).toInt().coerceAtLeast(1)
            measurables[index * 3].measure(Constraints.fixed(widthPx, heightPx)) to
                    measurables[index * 3 + 1].measure(Constraints.fixed(widthPx, heightPx))
        }

        layout(tableWidthPx, tableHeightPx) {
            placements.forEachIndexed { index, placement ->
                val colSpan = placement.cell.colSpan.coerceIn(1, columnCount - placement.columnIndex)
                val rowSpan = placement.cell.rowSpan.coerceIn(1, rowCount - placement.rowIndex)
                val x = columnOffsets[placement.columnIndex].toInt()
                val y = rowOffsets[placement.rowIndex].toInt()
                val heightPx = (rowOffsets[placement.rowIndex + rowSpan] -
                        rowOffsets[placement.rowIndex]).toInt()

                backgroundPlaceables[index].first.place(x, y)
                backgroundPlaceables[index].second.place(x, y)

                val content = contentPlaceables[index]
                val verticalOffset = when (placement.cell.verticalAlignment) {
                    VerticalCellAlign.CENTER -> ((heightPx - content.height) / 2).coerceAtLeast(0)
                    VerticalCellAlign.BOTTOM -> (heightPx - content.height).coerceAtLeast(0)
                    VerticalCellAlign.TOP -> 0
                }
                content.place(x, y + verticalOffset)
            }
        }
    }
}
