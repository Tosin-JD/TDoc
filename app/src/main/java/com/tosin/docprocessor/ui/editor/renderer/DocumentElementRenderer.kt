package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.editor.EditorViewModel

/**
 * Maps one body [DocumentElement] to Compose for the mobile reading surface.
 *
 * Which elements reach this composable is decided by `MobileContentPolicy`;
 * section setup, page breaks, header/footer stories and metadata records are
 * never body text here. Colours come from the one resolved app theme.
 */
@Composable
public fun DocumentElementRenderer(
    element: DocumentElement,
    viewModel: EditorViewModel,
    isEditable: Boolean,
    showGridlines: Boolean = true,
    showHiddenText: Boolean = false,
    styleCatalogue: StyleCatalogue? = null,
    textStyleMapper: DocumentTextStyleMapper = remember { DocumentTextStyleMapper() },
    /** Index of [element] in `documentElements` (selection-surface order, TODO10D). */
    elementIndex: Int? = null
) {
    when (element) {
        is DocumentElement.Paragraph -> ParagraphElementEditor(
            element = element,
            showHiddenText = showHiddenText,
            catalogue = styleCatalogue,
            typographyMode = TypographyMode.MOBILE_REFLOW,
            textStyleMapper = textStyleMapper
        )

        is DocumentElement.Table -> TableElementEditor(
            table = element,
            isEditable = isEditable,
            showGridlines = showGridlines,
            onSelectCell = { row, col -> viewModel.setActiveTableCell(row, col, element.id) },
            activeCell = viewModel.activeTableCell,
            onActivateCell = { row, col -> viewModel.setActiveTableCell(row, col, element.id) },
            onMoveCell = { rowDelta, columnDelta ->
                viewModel.moveActiveTableCell(rowDelta, columnDelta)
            },
            onExitTable = { backward -> viewModel.exitTableCell(backward) },
            onCellTextChange = { row, col, value ->
                viewModel.updateTableCellValue(element.id, row, col, value)
            },
            onCellSelectionChange = { row, col, value ->
                viewModel.setTableCellSelection(
                    element.id, row, col,
                    value.selection.start, value.selection.end
                )
            },
            onCellEdit = { row, col, content -> viewModel.updateTableCell(element.id, row, col, content) },
            elementIndex = elementIndex,
            menuActions = TableContextMenuActions(
                onInsertRow = { atBeginning -> viewModel.insertTableRow(atBeginning = atBeginning) },
                onInsertColumn = { atBeginning -> viewModel.insertTableColumn(atBeginning = atBeginning) },
                onDeleteRow = { viewModel.deleteTableRow() },
                onDeleteColumn = { viewModel.deleteTableColumn() },
                onMergeHorizontally = { viewModel.mergeCellsHorizontally() },
                onMergeVertically = { viewModel.mergeCellsVertically() },
                onSplitCell = { viewModel.splitCell() },
                onSortRows = { ascending ->
                    viewModel.sortTable(viewModel.activeTableCell?.second ?: 0, ascending = ascending)
                },
                onSetCellAlignment = { viewModel.setTableCellAlignment(it) },
                onSetCellTextWrap = { nowrap -> viewModel.setTableCellTextWrap(nowrap = nowrap) },
                onSetTableAlignment = { viewModel.setTableAlignment(it) },
                onSetTableAnchorKind = { viewModel.setTableAnchorKind(it) }
            ),
            typographyMode = TypographyMode.MOBILE_REFLOW
        )

        is DocumentElement.Image -> ImageElementEditor(
            element = element,
            isEditable = isEditable,
            onClick = {
                viewModel.setActiveEditingElement(element.id)
                viewModel.setEditingImage(element.id)
            },
            onResize = { width, height -> viewModel.resizePicture(element.id, width, height) }
        )

        is DocumentElement.SectionHeader -> SectionHeaderElementEditor(
            element = element,
            showHiddenText = showHiddenText,
            catalogue = styleCatalogue,
            typographyMode = TypographyMode.MOBILE_REFLOW,
            textStyleMapper = textStyleMapper
        )

        is DocumentElement.HorizontalRule -> HorizontalRuleElement(element)

        // Control data and metadata records: deliberately not rendered as text.
        is DocumentElement.Section,
        is DocumentElement.HeaderFooter,
        is DocumentElement.Comment,
        is DocumentElement.Bookmark,
        is DocumentElement.Field,
        is DocumentElement.Metadata,
        is DocumentElement.Note,
        is DocumentElement.PageBreak -> MetadataElementPlaceholder()

        is DocumentElement.Shape,
        is DocumentElement.TextBox,
        is DocumentElement.WordArt,
        is DocumentElement.Chart,
        is DocumentElement.SmartArt,
        is DocumentElement.Icon,
        is DocumentElement.Equation,
        is DocumentElement.Media -> ObjectElementEditor(
            element = element,
            isEditable = isEditable,
            viewModel = viewModel,
            onTextChange = { text -> viewModel.updateObjectText(element.id, text) },
            onFormatClick = {
                viewModel.setActiveEditingElement(element.id)
                viewModel.setEditingImage(element.id)
            }
        )

        is DocumentElement.Drawing -> UnsupportedPlaceholder(
            kind = element.info.kind,
            description = "This drawing is preserved but cannot be displayed in mobile view."
        )

        is DocumentElement.EmbeddedObject -> UnsupportedPlaceholder(
            kind = element.info.programId ?: element.info.kind,
            description = element.info.description
        )
    }
}
