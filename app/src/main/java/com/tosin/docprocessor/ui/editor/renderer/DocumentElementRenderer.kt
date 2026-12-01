package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.tosin.docprocessor.domain.editor.DocumentSelection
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
    index: Int,
    viewModel: EditorViewModel,
    isEditable: Boolean,
    showGridlines: Boolean = true,
    showHiddenText: Boolean = false,
    activeSelection: DocumentSelection? = null,
    pendingFocusElementId: String? = null,
    pendingFocusOffset: Int = 0,
    pendingSelectAllElementId: String? = null,
    styleCatalogue: StyleCatalogue? = null,
    textStyleMapper: DocumentTextStyleMapper = remember { DocumentTextStyleMapper() }
) {
    when (element) {
        is DocumentElement.Paragraph -> ParagraphElementEditor(
            element = element,
            index = index,
            isEditable = isEditable,
            showHiddenText = showHiddenText,
            activeSelection = activeSelection,
            pendingFocusElementId = pendingFocusElementId,
            pendingFocusOffset = pendingFocusOffset,
            pendingSelectAllElementId = pendingSelectAllElementId,
            callbacks = ParagraphEditorCallbacks(
                onSelectionChange = { viewModel.setActiveSelection(it) },
                onTextChange = { i, value ->
                    viewModel.updateParagraph(
                        i,
                        value.annotatedString,
                        caretOffset = value.selection.end,
                        isComposing = value.composition != null
                    )
                },
                onSplitAtCaret = { id, offset -> viewModel.splitBlockAtCaret(id, offset) },
                onMergeBackward = { id -> viewModel.mergeBlockBackward(id) },
                onMergeForward = { id -> viewModel.mergeBlockForward(id) },
                onConsumePendingFocus = { viewModel.consumePendingFocus() },
                onConsumeSelectAllRequest = { viewModel.consumeSelectAllRequest() },
                onSelectAll = { viewModel.requestSelectAll() },
                onFocusChanged = { focused ->
                    if (focused) viewModel.setFocusedElement(element.id)
                    else viewModel.clearFocusedElement(element.id)
                }
            ),
            catalogue = styleCatalogue,
            typographyMode = TypographyMode.MOBILE_REFLOW,
            textStyleMapper = textStyleMapper
        )

        is DocumentElement.Table -> TableElementEditor(
            table = element,
            isEditable = isEditable,
            showGridlines = showGridlines,
            onSelectCell = { row, col -> viewModel.setActiveTableCell(row, col) },
            onCellEdit = { row, col, content -> viewModel.updateTableCell(element.id, row, col, content) },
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
            index = index,
            isEditable = isEditable,
            showHiddenText = showHiddenText,
            activeSelection = activeSelection,
            pendingFocusElementId = pendingFocusElementId,
            pendingFocusOffset = pendingFocusOffset,
            pendingSelectAllElementId = pendingSelectAllElementId,
            callbacks = SectionHeaderEditorCallbacks(
                onSelectionChange = { viewModel.setActiveSelection(it) },
                onTextChange = { i, value ->
                    viewModel.updateSectionHeader(
                        i,
                        value.annotatedString,
                        caretOffset = value.selection.end,
                        isComposing = value.composition != null
                    )
                },
                onSplitAtCaret = { id, offset -> viewModel.splitBlockAtCaret(id, offset) },
                onMergeBackward = { id -> viewModel.mergeBlockBackward(id) },
                onMergeForward = { id -> viewModel.mergeBlockForward(id) },
                onConsumePendingFocus = { viewModel.consumePendingFocus() },
                onConsumeSelectAllRequest = { viewModel.consumeSelectAllRequest() },
                onSelectAll = { viewModel.requestSelectAll() },
                onFocusChanged = { focused ->
                    if (focused) viewModel.setFocusedElement(element.id)
                    else viewModel.clearFocusedElement(element.id)
                }
            ),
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
