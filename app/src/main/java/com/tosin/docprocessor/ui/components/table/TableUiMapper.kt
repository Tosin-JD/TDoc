package com.tosin.docprocessor.ui.components.table

import androidx.compose.ui.graphics.Color
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.components.table.model.CellTextAlignment
import com.tosin.docprocessor.ui.components.table.model.TableUiModel

/**
 * Maps a [DocumentElement.Table] into a rectangular, presentation-ready
 * [TableUiModel].
 *
 * When the element carries a resolved
 * `TablePresentation` (produced by `TablePresentationResolver` from the rich
 * document model) the mapper is a faithful projection: shading, borders,
 * margins, spans and alignment are already resolved and are never augmented
 * with application styling.
 *
 * Otherwise it falls back to the legacy `richRows`/plain-text projection so
 * tables built without the rich model still render their content.
 */
class TableUiMapper {

    fun map(table: DocumentElement.Table): TableUiModel =
        table.presentation?.let { TablePresentationUiMapper.map(table, it) }
            ?: TableLegacyUiMapper.map(table)
}

/** Converts an authored hex shading colour into a Compose colour. */
internal fun parseColor(hex: String?): Color? =
    DocumentTextColorResolver.parseColorString(hex)?.let { Color(it) }

/** Maps document text alignment onto the UI table cell alignment. */
internal fun TextAlignment?.toCellAlignment(): CellTextAlignment = when (this) {
    TextAlignment.CENTER -> CellTextAlignment.CENTER
    TextAlignment.END -> CellTextAlignment.END
    else -> CellTextAlignment.START
}
