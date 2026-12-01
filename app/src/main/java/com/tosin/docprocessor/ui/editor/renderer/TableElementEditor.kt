package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.components.TableWidget

/**
 * Editable/read-only view of one table. Cell edits select the cell and report
 * the new text; structural commands live in [TableElementContextMenu].
 */
@Composable
public fun TableElementEditor(
    table: DocumentElement.Table,
    isEditable: Boolean,
    showGridlines: Boolean,
    onSelectCell: (row: Int, col: Int) -> Unit,
    onCellEdit: (row: Int, col: Int, content: AnnotatedString) -> Unit,
    menuActions: TableContextMenuActions,
    modifier: Modifier = Modifier,
    typographyMode: TypographyMode = TypographyMode.MOBILE_REFLOW
) {
    Box(modifier = modifier) {
        TableWidget(
            table = table,
            showGridlines = showGridlines,
            isEditable = isEditable,
            typographyMode = typographyMode,
            onCellEdit = { row, col, content ->
                onSelectCell(row, col)
                onCellEdit(row, col, content)
            }
        )
        if (isEditable) {
            TableElementContextMenu(
                actions = menuActions,
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
    }
}
