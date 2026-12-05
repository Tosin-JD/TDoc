package com.tosin.docprocessor.ui.editor.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.SelectionGranularityPolicy
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.model.ViewMode
import com.tosin.docprocessor.ui.components.SelectionToolbar
import com.tosin.docprocessor.ui.editor.DiagnosticsSummaryChip
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.selection.DocumentSelectionController
import com.tosin.docprocessor.ui.editor.layouts.MobileLayout
import com.tosin.docprocessor.ui.editor.layouts.NavigationPane
import com.tosin.docprocessor.ui.editor.layouts.print.PrintLayout

@Composable
internal fun EditorContent(
    uiState: EditorUiState,
    state: EditorScreenState,
    viewModel: EditorViewModel,
    focusRequester: androidx.compose.ui.focus.FocusRequester,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        val editable = uiState.editorMode == EditorMode.EDIT
        // TODO10C C.5: one document selection controller serves both view
        // modes; each layout supplies its own platform geometry adapter.
        // Gesture state is transient, so a view-mode switch simply starts a
        // fresh gesture — document selection itself lives in uiState and
        // follows the existing setViewMode reset rules.
        val selectionController = remember { DocumentSelectionController() }
        when (uiState.viewMode) {
            ViewMode.MOBILE -> MobileLayout(
                viewModel = viewModel,
                focusRequester = focusRequester,
                isEditable = editable,
                showFormattingMarks = uiState.showFormattingMarks,
                showGridlines = uiState.showTableGridlines,
                selectionController = selectionController
            )

            ViewMode.PRINT -> PrintLayout(
                viewModel = viewModel,
                focusRequester = focusRequester,
                isEditable = editable,
                isDarkMode = isDarkTheme,
                showObjectHandles = uiState.showObjectHandles,
                showRuler = uiState.showRuler,
                selectionController = selectionController
            )
        }

        // WF-C4/C11–C15: floating selection actions while text is selected.
        // Copy/Cut go through the rich clipboard path.
        // TODO10D D.3: a live non-collapsed cell selection shows the same
        // toolbar — Copy/Cut route through TableCellSelectionPolicy; the
        // granularity buttons remain document-scoped (Phase-3 limitation).
        val activeSelection = uiState.activeSelection
        val cellSelectionLive = uiState.tableCellSelection
            ?.let { !com.tosin.docprocessor.domain.editor.TableCellSelectionPolicy.isCollapsed(it) }
            ?: false
        if (uiState.editorMode == EditorMode.EDIT &&
            ((activeSelection != null && !activeSelection.collapsed) || cellSelectionLive)
        ) {
            SelectionToolbar(
                onCopy = viewModel::copySelection,
                onCut = viewModel::cutSelection,
                onPaste = viewModel::paste,
                onSelectAll = viewModel::requestSelectAll,
                onSelectWord = {
                    viewModel.expandSelectionTo(SelectionGranularityPolicy.Granularity.WORD)
                },
                onSelectSentence = {
                    viewModel.expandSelectionTo(SelectionGranularityPolicy.Granularity.SENTENCE)
                },
                onSelectParagraph = {
                    viewModel.expandSelectionTo(SelectionGranularityPolicy.Granularity.PARAGRAPH)
                },
                onSelectPage = if (uiState.viewMode == ViewMode.PRINT) {
                    {
                        viewModel.expandSelectionTo(SelectionGranularityPolicy.Granularity.PAGE)
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
                    )
                    .padding(bottom = 72.dp)
            )
        }

        // WF-B21/B25: navigation pane overlay (outline + pages).
        if (state.showNavigationPane) {
            NavigationPane(
                outline = uiState.outline,
                elements = viewModel.documentElements,
                pageCount = uiState.pageLayout.pageCount,
                currentPage = uiState.pageLayout.currentPage,
                onDismiss = { state.showNavigationPane = false },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        if (uiState.isLoading || uiState.isSaving) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        if (!uiState.isLoading && !uiState.isSaving) {
            val error = uiState.errorMessage
            when {
                error != null && viewModel.documentElements.isEmpty() -> DocumentStateMessage(
                    title = "This file could not be opened",
                    message = error,
                    modifier = Modifier.align(Alignment.Center)
                )

                uiState.documentData != null && viewModel.documentElements.isEmpty() -> DocumentStateMessage(
                    title = "Nothing to display",
                    message = "This document has no readable text content.",
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        if (uiState.editorMode == EditorMode.PREVIEW) {
            AutosaveStatusChip(
                status = uiState.autosaveStatus,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            )
            DiagnosticsSummaryChip(
                summary = uiState.diagnostics,
                onClick = { state.showDiagnostics = true },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            )
        }

        // WF-C22: autosave status is also visible while editing.
        if (uiState.editorMode == EditorMode.EDIT) {
            AutosaveStatusChip(
                status = uiState.autosaveStatus,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            )
            // WF-C31: visible badge while suggesting mode is on.
            if (uiState.isSuggestChangesEnabled) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = androidx.compose.foundation.shape.CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Text(
                        "Suggesting",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
