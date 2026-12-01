package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.ReferenceSheetKind

/**
 * WF-L references sheet: one dialog hosting the field-code editor plus the
 * TOC/index, cross-reference, note, citation, caption and mail-merge pickers.
 * All mutations go through [EditorViewModel]; the sheet only collects input.
 * Each section receives explicit state and callbacks.
 */
@Composable
fun ReferencesSheet(
    viewModel: EditorViewModel,
    uiState: EditorUiState,
    onDismiss: () -> Unit
) {
    val documentKey = uiState.documentData
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val title = when {
                    uiState.editingFieldOrdinal != null -> "Field code"
                    else -> when (uiState.activeReferenceSheet) {
                        ReferenceSheetKind.FIELD_CODE -> "Fields"
                        ReferenceSheetKind.CROSS_REFERENCE -> "Cross-reference"
                        ReferenceSheetKind.CITATION -> "Citation"
                        ReferenceSheetKind.CAPTION -> "Caption"
                        ReferenceSheetKind.NOTE -> "Footnote / endnote"
                        ReferenceSheetKind.COMMENTS -> "Comments"
                        ReferenceSheetKind.MERGE_FIELD -> "Mail merge field"
                        ReferenceSheetKind.INDEXES,
                        null -> "Tables & index"
                    }
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
                )

                val ordinal = uiState.editingFieldOrdinal
                if (ordinal != null) {
                    FieldCodeEditor(
                        documentKey = documentKey,
                        ordinal = ordinal,
                        draft = uiState.fieldCodeDraft,
                        message = uiState.fieldCodeMessage,
                        onDraftChange = viewModel::updateFieldCodeDraft,
                        onDescribeFields = { viewModel.fieldDescriptors() },
                        onApply = viewModel::applyFieldCodeEdit,
                        onCancel = viewModel::cancelFieldCodeEdit,
                        onSetShading = viewModel::setFieldShading,
                        onSetLocked = viewModel::setFieldLocked
                    )
                } else {
                    when (uiState.activeReferenceSheet) {
                        ReferenceSheetKind.FIELD_CODE -> FieldList(
                            documentKey = documentKey,
                            onDescribeFields = { viewModel.fieldDescriptors() },
                            onOpenEditor = viewModel::openFieldCodeEditor,
                            onSetLocked = viewModel::setFieldLocked,
                            onUpdateAll = viewModel::updateAllFields
                        )

                        ReferenceSheetKind.INDEXES,
                        null -> IndexesSection(
                            documentKey = documentKey,
                            onDescribeIndexEntries = { viewModel.indexEntries() },
                            onInsertTableOfContents = viewModel::insertTableOfContents,
                            onUpdateTableOfContents = viewModel::updateTableOfContents,
                            onInsertTableOf = viewModel::insertTableOf,
                            onToggleIndexMark = viewModel::toggleIndexMark,
                            onUpdateIndex = viewModel::updateIndex,
                            onUpdateBibliography = viewModel::updateBibliography
                        )

                        ReferenceSheetKind.CROSS_REFERENCE -> CrossReferencePicker(
                            documentKey = documentKey,
                            onDescribeTargets = { viewModel.crossReferenceTargets() },
                            onInsert = { target, page, link ->
                                viewModel.insertCrossReference(
                                    target = target,
                                    includesPageNumber = page,
                                    includeHyperlink = link
                                )
                            }
                        )

                        ReferenceSheetKind.CITATION -> CitationSection(
                            onInsertCitation = viewModel::insertCitation,
                            onUpdateBibliography = viewModel::updateBibliography
                        )

                        ReferenceSheetKind.CAPTION -> CaptionSection(
                            documentKey = documentKey,
                            onDescribeTargets = { viewModel.captionTargets() },
                            onSetCaption = viewModel::setCaption
                        )

                        ReferenceSheetKind.NOTE -> NoteSection(
                            documentKey = documentKey,
                            onDescribeNotes = viewModel::noteDescriptors,
                            onInsertNote = viewModel::insertNote,
                            onUpdateNote = viewModel::updateNote,
                            onDeleteNote = viewModel::deleteNote
                        )

                        ReferenceSheetKind.COMMENTS -> CommentSection(
                            documentKey = documentKey,
                            comments = viewModel.commentDescriptors(),
                            onUpdate = viewModel::updateComment,
                            onDelete = viewModel::deleteComment
                        )

                        ReferenceSheetKind.MERGE_FIELD -> MergeFieldSection(
                            documentKey = documentKey,
                            dataSource = uiState.mailMerge.dataSource,
                            selectedRecordIndex = uiState.mailMerge.selectedRecordIndex,
                            onDescribeDocumentNames = viewModel::documentMergeFieldNames,
                            onDescribeDataSourceNames = viewModel::mergeFieldNames,
                            onInsertMergeField = viewModel::insertMailMergeField,
                            onApplyMergePreview = viewModel::applyMergePreview,
                            onClearMergePreview = viewModel::clearMergePreview
                        )
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Done")
                }
            }
        }
    }
}
