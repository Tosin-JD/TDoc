package com.tosin.docprocessor.ui.components

import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import com.tosin.docprocessor.domain.document.model.style.SectionBreakType
import com.tosin.docprocessor.domain.editor.DocumentBreakPolicy
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.model.ThemeMode
import com.tosin.docprocessor.domain.model.ViewMode
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.ReferenceSheetKind

/**
 * Editor overflow menu.
 *
 * Display state comes from [uiState]; theme rows report the selected
 * [ThemeMode] through [onSetThemeMode] instead of mutating editor state.
 * Menu groups are stateless and receive explicit state plus callbacks.
 */
@Composable
fun EditorMoreMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    uiState: EditorUiState,
    onViewModeChange: (ViewMode) -> Unit,
    onToggleSuggestChanges: () -> Unit,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onSetThemeMode: (ThemeMode) -> Unit = {},
    onToggleStarred: () -> Unit,
    onDocumentOutlineClick: () -> Unit = {},
    onFindReplaceClick: () -> Unit = {},
    onWordCountClick: () -> Unit = {},
    onHorizontalLineClick: () -> Unit = {},
    onMakeCopyClick: () -> Unit = {},
    /** Legacy share/export hook; also invoked by the print and PDF rows. */
    onShareExportClick: () -> Unit = {},
    onMoveClick: () -> Unit = {},
    onRenameClick: () -> Unit = {},
    onSaveClick: () -> Unit = {},
    onSaveAsClick: () -> Unit = {},
    onExportClick: () -> Unit = {},
    onToggleFocusMode: () -> Unit = {},
    onToggleFormattingMarks: () -> Unit = {},
    onToggleGridlines: () -> Unit = {},
    onToggleObjectHandles: () -> Unit = {},
    onToggleRuler: () -> Unit = {},
    onToggleNavigationPane: () -> Unit = {},
    onInsertBreak: (DocumentBreakPolicy.BreakKind) -> Unit = {},
    onInsertSectionBreak: (SectionBreakType) -> Unit = {},
    canInsertColumnBreak: Boolean = false,
    onCompareClick: () -> Unit = {},
    onCopySelectionClick: () -> Unit = {},
    onCutSelectionClick: () -> Unit = {},
    onHeadersFootersClick: () -> Unit = {},
    onPageSetupClick: () -> Unit = {},
    onPrintClick: () -> Unit = {},
    onExportPdfClick: () -> Unit = {},
    onUpdateAllFields: () -> Unit = {},
    onOpenReferencesSheet: (ReferenceSheetKind) -> Unit = {},
    onToggleFieldCodes: () -> Unit = {}
) {
    val hasSelection = uiState.activeSelection?.collapsed == false
    val canEdit = uiState.editorMode == EditorMode.EDIT && !uiState.isReadOnly
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest) {
        ClipboardAndViewMenuItems(
            hasSelection = hasSelection,
            canEdit = canEdit,
            isReadOnly = uiState.isReadOnly,
            currentViewMode = uiState.viewMode,
            onDismissRequest = onDismissRequest,
            onCopySelectionClick = onCopySelectionClick,
            onCutSelectionClick = onCutSelectionClick,
            onViewModeChange = onViewModeChange
        )
        AppearanceMenuItems(
            themeMode = themeMode,
            onSetThemeMode = onSetThemeMode,
            onDismissRequest = onDismissRequest
        )
        NavigationMenuItems(
            canEdit = canEdit,
            isReadOnly = uiState.isReadOnly,
            isFocusMode = uiState.isFocusMode,
            canInsertColumnBreak = canInsertColumnBreak,
            onDismissRequest = onDismissRequest,
            onToggleFocusMode = onToggleFocusMode,
            onToggleNavigationPane = onToggleNavigationPane,
            onInsertBreak = onInsertBreak,
            onInsertSectionBreak = onInsertSectionBreak,
            onCompareClick = onCompareClick,
            onPageSetupClick = onPageSetupClick,
            onHeadersFootersClick = onHeadersFootersClick,
            onDocumentOutlineClick = onDocumentOutlineClick,
            onFindReplaceClick = onFindReplaceClick,
            onWordCountClick = onWordCountClick
        )
        VisibilityMenuItems(
            showFormattingMarks = uiState.showFormattingMarks,
            showTableGridlines = uiState.showTableGridlines,
            showObjectHandles = uiState.showObjectHandles,
            showRuler = uiState.showRuler,
            isSuggestChangesEnabled = uiState.isSuggestChangesEnabled,
            onDismissRequest = onDismissRequest,
            onToggleFormattingMarks = onToggleFormattingMarks,
            onToggleGridlines = onToggleGridlines,
            onToggleObjectHandles = onToggleObjectHandles,
            onToggleRuler = onToggleRuler,
            onToggleSuggestChanges = onToggleSuggestChanges
        )
        ReferenceMenuItems(
            canEdit = canEdit,
            showFieldCodes = uiState.showFieldCodes,
            onDismissRequest = onDismissRequest,
            onHorizontalLineClick = onHorizontalLineClick,
            onUpdateAllFields = onUpdateAllFields,
            onOpenReferencesSheet = onOpenReferencesSheet,
            onToggleFieldCodes = onToggleFieldCodes
        )
        FileMenuItems(
            isSaving = uiState.isSaving,
            isReadOnly = uiState.isReadOnly,
            isStarred = uiState.isStarred,
            onDismissRequest = onDismissRequest,
            onSaveClick = onSaveClick,
            onSaveAsClick = onSaveAsClick,
            onRenameClick = onRenameClick,
            onMakeCopyClick = onMakeCopyClick,
            onExportPdfClick = onExportPdfClick,
            onPrintClick = onPrintClick,
            onShareExportClick = onShareExportClick,
            onExportClick = onExportClick,
            onMoveClick = onMoveClick,
            onToggleStarred = onToggleStarred
        )
    }
}
