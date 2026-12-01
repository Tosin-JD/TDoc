package com.tosin.docprocessor.ui.editor.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import com.tosin.docprocessor.domain.editor.DocumentBreakPolicy
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.model.ThemeMode
import com.tosin.docprocessor.domain.model.ViewMode
import com.tosin.docprocessor.ui.components.EditorMoreMenu
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.PreviewSaveAction
import com.tosin.docprocessor.ui.theme.ThemeViewModel
@Composable
internal fun EditorOverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    uiState: EditorUiState,
    actions: EditorMenuActions,
    themeMode: ThemeMode
) {
    EditorMoreMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        uiState = uiState,
        onViewModeChange = actions.onViewModeChange,
        onToggleSuggestChanges = actions.onToggleSuggestChanges,
        themeMode = themeMode,
        onSetThemeMode = actions.onSetThemeMode,
        onToggleStarred = actions.onToggleStarred,
        onSaveClick = actions.onSaveClick,
        onSaveAsClick = actions.onSaveAsClick,
        onRenameClick = actions.onRenameClick,
        onMakeCopyClick = actions.onMakeCopyClick,
        onMoveClick = actions.onMoveClick,
        onExportClick = actions.onExportClick,
        onToggleFocusMode = actions.onToggleFocusMode,
        onToggleFormattingMarks = actions.onToggleFormattingMarks,
        onToggleGridlines = actions.onToggleGridlines,
        onToggleObjectHandles = actions.onToggleObjectHandles,
        onToggleRuler = actions.onToggleRuler,
        onToggleNavigationPane = actions.onToggleNavigationPane,
        onInsertBreak = actions.onInsertBreak,
        onHorizontalLineClick = actions.onHorizontalLineClick,
        onInsertSectionBreak = actions.onInsertSectionBreak,
        canInsertColumnBreak = actions.canInsertColumnBreak,
        onCompareClick = actions.onCompareClick,
        onCopySelectionClick = actions.onCopySelectionClick,
        onCutSelectionClick = actions.onCutSelectionClick,
        onHeadersFootersClick = actions.onHeadersFootersClick,
        onPageSetupClick = actions.onPageSetupClick,
        onPrintClick = actions.onPrintClick,
        onExportPdfClick = actions.onExportPdfClick,
        onUpdateAllFields = actions.onUpdateAllFields,
        onOpenReferencesSheet = actions.onOpenReferencesSheet,
        onToggleFieldCodes = actions.onToggleFieldCodes
    )
}
@Composable
internal fun EditorTopBar(
    uiState: EditorUiState,
    state: EditorScreenState,
    fileLaunchers: EditorFileLaunchers,
    viewModel: EditorViewModel,
    themeViewModel: ThemeViewModel,
    currentName: String,
    hasDocumentUri: Boolean,
    themeMode: ThemeMode,
    onSaveRequested: () -> Unit,
    onCloseRequest: () -> Unit
) {
    val actions = EditorMenuActions(
        onViewModeChange = viewModel::setViewMode,
        onToggleSuggestChanges = viewModel::toggleSuggestChanges,
        onSetThemeMode = themeViewModel::setMode,
        onToggleStarred = viewModel::toggleStarred,
        onSaveClick = onSaveRequested,
        onSaveAsClick = { state.showSaveAsSheet = true },
        onRenameClick = { state.showRenameDialog = true },
        onMakeCopyClick = { fileLaunchers.launchCopyDestination(currentName) },
        onMoveClick = { fileLaunchers.launchMoveDestination() },
        onExportClick = { state.showExportSheet = true },
        onToggleFocusMode = viewModel::toggleFocusMode,
        onToggleFormattingMarks = viewModel::toggleFormattingMarks,
        onToggleGridlines = viewModel::toggleTableGridlines,
        onToggleObjectHandles = viewModel::toggleObjectHandles,
        onToggleRuler = viewModel::toggleRuler,
        onToggleNavigationPane = { state.showNavigationPane = !state.showNavigationPane },
        onInsertBreak = viewModel::insertBreak,
        onHorizontalLineClick = viewModel::insertHorizontalRule,
        onInsertSectionBreak = { type ->
            viewModel.insertBreak(DocumentBreakPolicy.BreakKind.SECTION, type)
        },
        canInsertColumnBreak = DocumentBreakPolicy.hasColumnLayout(viewModel.documentElements),
        onCompareClick = { fileLaunchers.launchCompare() },
        onCopySelectionClick = viewModel::copySelection,
        onCutSelectionClick = viewModel::cutSelection,
        // Source only wires this callback in the preview bar; keep edit a no-op.
        onHeadersFootersClick = if (uiState.editorMode == EditorMode.PREVIEW) { { state.showHeadersFootersSheet = true } } else { {} },
        onPageSetupClick = { state.showPageSetupSheet = true },
        onPrintClick = { state.showPrintSheet = true },
        onExportPdfClick = { state.showPdfSheet = true },
        onUpdateAllFields = viewModel::updateAllFields,
        onOpenReferencesSheet = viewModel::openReferenceSheet,
        onToggleFieldCodes = viewModel::toggleShowFieldCodes
    )

    if (uiState.editorMode == EditorMode.PREVIEW) {
        PreviewTopBar(
            uiState = uiState,
            state = state,
            viewModel = viewModel,
            hasDocumentUri = hasDocumentUri,
            actions = actions,
            themeMode = themeMode,
            onSaveRequested = onSaveRequested,
            onCloseRequest = onCloseRequest
        )
    } else {
        EditTopBar(
            uiState = uiState,
            state = state,
            viewModel = viewModel,
            actions = actions,
            themeMode = themeMode
        )
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviewTopBar(
    uiState: EditorUiState,
    state: EditorScreenState,
    viewModel: EditorViewModel,
    hasDocumentUri: Boolean,
    actions: EditorMenuActions,
    themeMode: ThemeMode,
    onSaveRequested: () -> Unit,
    onCloseRequest: () -> Unit
) {
    TopAppBar(
        title = {
            val name = uiState.documentData?.filename ?: "Untitled"
            Text(
                text = if (uiState.hasUnsavedChanges) "$name •" else name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium
            )
        },
        navigationIcon = {
            IconButton(onClick = {
                viewModel.closeDocument()
                onCloseRequest()
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = {
            if (uiState.viewMode == ViewMode.PRINT) {
                PageCounterPill(
                    currentPage = uiState.pageLayout.currentPage,
                    pageCount = uiState.pageLayout.pageCount
                )
            }
            // Explicit save from preview mode (WF-A25); falls back
            // to Save As when the document has no URI yet.
            PreviewSaveAction(
                isSaving = uiState.isSaving,
                isReadOnly = uiState.isReadOnly,
                hasDocumentUri = hasDocumentUri,
                onClick = onSaveRequested
            )
            // Unimplemented actions stay visible but disabled so
            // they never imply functionality that does not exist.
            IconButton(onClick = { /* TODO */ }, enabled = false) {
                Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = "Comments")
            }
            Box {
                IconButton(onClick = { state.showMoreMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More options")
                }
                EditorOverflowMenu(
                    expanded = state.showMoreMenu,
                    onDismissRequest = { state.showMoreMenu = false },
                    uiState = uiState,
                    actions = actions,
                    themeMode = themeMode
                )
            }
        }
    )
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTopBar(
    uiState: EditorUiState,
    state: EditorScreenState,
    viewModel: EditorViewModel,
    actions: EditorMenuActions,
    themeMode: ThemeMode
) {
    TopAppBar(
        title = { /* Empty title in edit mode or as needed */ },
        navigationIcon = {
            IconButton(onClick = { viewModel.saveEditsAndExitEditMode() }, enabled = !uiState.isSaving) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Finish Editing",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        },
        actions = {
            if (uiState.viewMode == ViewMode.PRINT) {
                PageCounterPill(
                    currentPage = uiState.pageLayout.currentPage,
                    pageCount = uiState.pageLayout.pageCount
                )
            }
            IconButton(onClick = { viewModel.undo() }, enabled = uiState.canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
            }
            IconButton(onClick = { viewModel.redo() }, enabled = uiState.canRedo) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
            }
            IconButton(
                onClick = { state.showInsertTableDialog = true },
                enabled = !uiState.isReadOnly
            ) {
                Icon(Icons.Default.Add, contentDescription = "Insert table")
            }
            IconButton(onClick = { /* TODO */ }, enabled = false) {
                Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = "Comments")
            }
            Box {
                IconButton(onClick = { state.showMoreMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More options")
                }
                EditorOverflowMenu(
                    expanded = state.showMoreMenu,
                    onDismissRequest = { state.showMoreMenu = false },
                    uiState = uiState,
                    actions = actions,
                    themeMode = themeMode
                )
            }
        }
    )
}
@Composable
internal fun EditorFab(uiState: EditorUiState, viewModel: EditorViewModel) {
    // WF-B22: focus mode hides the edit FAB along with other chrome.
    if (uiState.editorMode == EditorMode.PREVIEW && !uiState.isFocusMode) {
        FloatingActionButton(
            onClick = { viewModel.enterEditMode() },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Icon(
                Icons.Default.Edit,
                contentDescription = if (uiState.isReadOnly) {
                    "Editing unavailable: read-only document"
                } else {
                    "Edit document"
                }
            )
        }
    }
}
