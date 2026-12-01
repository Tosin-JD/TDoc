package com.tosin.docprocessor.ui.components

import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import com.tosin.docprocessor.domain.document.model.style.TableBorderSide
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.ui.components.table.model.CellTextAlignment
import com.tosin.docprocessor.ui.components.table.model.TableCellUi

/** Document cell padding in dp: resolved margins in points, else renderer default. */
internal fun TableCellUi.paddingFor(side: TableBorderSide): Float =
    margins?.side(side)?.widthPoints?.toFloat()?.takeIf { it >= 0f }
        ?.let { pointsToDp(it.toDouble()) }
        ?: DEFAULT_CELL_PADDING_DP

/** Maps a document vertical cell alignment to a Compose box alignment. */
internal fun VerticalCellAlign.toAlignment(): Alignment = when (this) {
    VerticalCellAlign.TOP -> Alignment.TopStart
    VerticalCellAlign.CENTER -> Alignment.CenterStart
    VerticalCellAlign.BOTTOM -> Alignment.BottomStart
}

/** Maps a document cell/table alignment to Compose text alignment. */
internal fun CellTextAlignment.toTextAlign(): TextAlign = when (this) {
    CellTextAlignment.START -> TextAlign.Start
    CellTextAlignment.CENTER -> TextAlign.Center
    CellTextAlignment.END -> TextAlign.End
}

internal const val PT_TO_PX = 96f / 72f
internal const val DEFAULT_BORDER_WIDTH_PX = 1f
internal const val DEFAULT_CELL_PADDING_DP = 8f
internal const val DEFAULT_CELL_PADDING_PX = 16f
