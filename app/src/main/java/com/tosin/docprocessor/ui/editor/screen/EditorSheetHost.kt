package com.tosin.docprocessor.ui.editor.screen

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import com.tosin.docprocessor.domain.document.DocumentDiffPolicy
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.ui.components.CharacterFormatSheet
import com.tosin.docprocessor.ui.components.CompareSheet
import com.tosin.docprocessor.ui.components.ExportFormatSheet
import com.tosin.docprocessor.ui.components.HeadersFootersSheet
import com.tosin.docprocessor.ui.components.InsertObjectSheet
import com.tosin.docprocessor.ui.components.InsertTableDialog
import com.tosin.docprocessor.ui.components.ListFormatSheet
import com.tosin.docprocessor.ui.components.MoveConfirmDialog
import com.tosin.docprocessor.ui.components.PageSetupSheet
import com.tosin.docprocessor.ui.components.ParagraphFormatSheet
import com.tosin.docprocessor.ui.components.PasteOptionsSheet
import com.tosin.docprocessor.ui.components.PdfExportOptionsSheet
import com.tosin.docprocessor.ui.components.PictureFormatSheet
import com.tosin.docprocessor.ui.components.PrintSettingsSheet
import com.tosin.docprocessor.ui.components.ReferencesSheet
import com.tosin.docprocessor.ui.components.RenameDocumentDialog
import com.tosin.docprocessor.ui.components.SaveAsFormatSheet
import com.tosin.docprocessor.ui.editor.DiagnosticsSheet
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.EditorViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorSheetHost(
    uiState: EditorUiState,
    state: EditorScreenState,
    viewModel: EditorViewModel,
    fileLaunchers: EditorFileLaunchers,
    showPasteOptions: Boolean,
    comparison: DocumentDiffPolicy.ComparisonResult?,
    comparisonName: String?,
    diagnostics: List<ParseDiagnostic>,
    currentName: String
) {
    val fontSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val paragraphSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val diagnosticsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pdfBaseName = uiState.documentData?.filename ?: "document"

    if (state.showFontSheet) {
        CharacterFormatSheet(
            viewModel = viewModel,
            uiState = uiState,
            sheetState = fontSheetState,
            onDismiss = { state.showFontSheet = false }
        )
    }

    if (state.showParagraphSheet && uiState.editorMode == EditorMode.EDIT) {
        ParagraphFormatSheet(
            viewModel = viewModel,
            uiState = uiState,
            sheetState = paragraphSheetState,
            onDismiss = { state.showParagraphSheet = false }
        )
    }

    if (state.showListSheet && uiState.editorMode == EditorMode.EDIT) {
        ListFormatSheet(
            viewModel = viewModel,
            uiState = uiState,
            onDismiss = { state.showListSheet = false }
        )
    }

    if (showPasteOptions) {
        PasteOptionsSheet(
            content = null,
            onSelect = viewModel::pasteOptionSelected,
            onDismiss = viewModel::dismissPasteOptions
        )
    }

    if (state.showPageSetupSheet && uiState.editorMode == EditorMode.EDIT) {
        PageSetupSheet(
            properties = viewModel.pageSetupProperties(),
            printScalePercent = viewModel.printScalePercent,
            onApply = { transform -> viewModel.updatePageSetup(transform) },
            onPrintScale = viewModel::updatePrintScale,
            onDismiss = { state.showPageSetupSheet = false }
        )
    }

    if (state.showHeadersFootersSheet && uiState.editorMode == EditorMode.EDIT) {
        HeadersFootersSheet(
            stories = viewModel.headerFooterStories(),
            onEdit = { key, annotated ->
                viewModel.updateHeaderFooterSpans(key, annotated)
            },
            onInsertField = { key, field, offset ->
                viewModel.insertHeaderFooterField(key, field, offset)
            },
            onAddStory = { key -> viewModel.addHeaderFooterStory(key) },
            onRemoveStory = { key -> viewModel.removeHeaderFooterStory(key) },
            onLink = { key -> viewModel.linkHeaderFooterToPrevious(key) },
            onUnlink = { key -> viewModel.unlinkHeaderFooter(key) },
            onDismiss = { state.showHeadersFootersSheet = false }
        )
    }

    if (state.showInsertSheet && uiState.editorMode == EditorMode.EDIT) {
        val selectedId = uiState.activeSelection?.elementId ?: uiState.activeEditingElementId
        val hasPictureSelected = selectedId?.let { id ->
            viewModel.documentElements.any { element ->
                element.id == id && element is DocumentElement.Image
            }
        } == true
        InsertObjectSheet(
            onPickImage = {
                state.showInsertSheet = false
                fileLaunchers.launchImagePicker(null)
            },
            onTakePhoto = {
                state.showInsertSheet = false
                fileLaunchers.launchCamera(null)
            },
            onInsertObject = { kind ->
                state.showInsertSheet = false
                if (kind.name.startsWith("SHAPE_")) {
                    viewModel.prepareObjectInsertion(kind)
                } else {
                    viewModel.insertObject(kind)
                }
            },
            onPictureFormat = if (hasPictureSelected) {
                {
                    state.showInsertSheet = false
                    viewModel.setEditingImage(selectedId)
                }
            } else null,
            onDismiss = { state.showInsertSheet = false }
        )
    }

    // WF-R10: macro-enabled / active-content open gate.
    uiState.pendingMacroGate?.let { gate ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelOpenMacroDocument() },
            title = { Text(gate.title) },
            text = { Text(gate.message) },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmOpenMacroDocument(asReadOnly = false) }) {
                    Text("Open without macros")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelOpenMacroDocument() }) {
                    Text("Cancel")
                }
            }
        )
    }

    val editingPictureId = uiState.editingImageId
    val editingPictureFormat = editingPictureId?.let(viewModel::pictureFormatFor)
    if (editingPictureId != null && editingPictureFormat != null) {
        PictureFormatSheet(
            initial = editingPictureFormat,
            onSave = { format -> viewModel.updatePictureFormat(editingPictureId, format) },
            onDismiss = { viewModel.setEditingImage(null) },
            onReplaceImage = {
                fileLaunchers.launchImagePicker(editingPictureId)
            }
        )
    }

    // WF-L: fields, TOC/indexes, cross-references, notes, citations, captions, merge fields.
    if ((uiState.activeReferenceSheet != null || uiState.editingFieldOrdinal != null) &&
        uiState.editorMode == EditorMode.EDIT
    ) {
        ReferencesSheet(
            viewModel = viewModel,
            uiState = uiState,
            onDismiss = viewModel::closeReferenceSheet
        )
    }

    if (state.showDiagnostics) {
        DiagnosticsSheet(
            diagnostics = diagnostics,
            sheetState = diagnosticsSheetState,
            onDismiss = { state.showDiagnostics = false }
        )
    }

    if (state.showInsertTableDialog && uiState.editorMode == EditorMode.EDIT) {
        InsertTableDialog(
            onConfirm = { rows, columns, headerRow ->
                state.showInsertTableDialog = false
                viewModel.insertTable(rows, columns, headerRow)
            },
            onDismiss = { state.showInsertTableDialog = false }
        )
    }

    if (state.showRenameDialog) {
        RenameDocumentDialog(
            currentName = currentName,
            onConfirm = { newName ->
                state.showRenameDialog = false
                viewModel.renameCurrentDocument(newName)
            },
            onDismiss = { state.showRenameDialog = false }
        )
    }

    if (state.showSaveAsSheet) {
        SaveAsFormatSheet(
            onSelect = { target ->
                state.showSaveAsSheet = false
                fileLaunchers.launchSaveAs(currentName, target)
            },
            onDismiss = { state.showSaveAsSheet = false }
        )
    }

    if (state.showCompareSheet) {
        CompareSheet(
            result = comparison,
            otherName = comparisonName ?: "document",
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            onDismiss = {
                state.showCompareSheet = false
                viewModel.clearComparison()
            }
        )
    }

    if (state.showExportSheet) {
        ExportFormatSheet(
            onSelect = { choice ->
                state.showExportSheet = false
                fileLaunchers.launchExportDestination(choice)
            },
            onDismiss = { state.showExportSheet = false }
        )
    }

    if (state.showPrintSheet) {
        PrintSettingsSheet(
            settings = viewModel.printSettings,
            onSettingsChange = viewModel::updatePrintSettings,
            onPrint = {
                state.showPrintSheet = false
                viewModel.printCurrentDocument()
            },
            onDismiss = { state.showPrintSheet = false }
        )
    }

    if (state.showPdfSheet) {
        PdfExportOptionsSheet(
            options = viewModel.pdfExportOptions,
            onOptionsChange = viewModel::updatePdfExportOptions,
            onExport = {
                state.showPdfSheet = false
                fileLaunchers.launchPdfExport(pdfBaseName)
            },
            onDismiss = { state.showPdfSheet = false }
        )
    }

    state.pendingMoveTreeUri?.let { treeUri ->
        MoveConfirmDialog(
            documentName = currentName,
            onConfirm = {
                state.pendingMoveTreeUri = null
                viewModel.moveCurrentDocument(treeUri)
            },
            onDismiss = { state.pendingMoveTreeUri = null }
        )
    }
}
