package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.editor.ParagraphFormatState
import com.tosin.docprocessor.domain.style.StyleLibraryPolicy
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.EditorViewModel

/**
 * Paragraph-formatting sheet (WF-E15–E18).
 *
 * The `sheetState` argument is retained for call-site compatibility; the
 * stable [FormatSheetHost] owns presentation state.
 */
@Composable
fun ParagraphFormatSheet(
    viewModel: EditorViewModel,
    uiState: EditorUiState,
    sheetState: Any,
    onDismiss: () -> Unit
) {
    val state = uiState.paragraphFormat ?: ParagraphFormatState()
    val styles = StyleLibraryPolicy.paragraphEntries(uiState.styleCatalogue).ifEmpty {
        StyleLibraryPolicy.defaultParagraphEntries()
    }
    FormatSheetHost(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Paragraph",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }
            HorizontalDivider()
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 620.dp)) {
                item { SectionLabel("Style") }
                item {
                    StyleLibrarySection(
                        kind = StyleLibraryPolicy.Kind.PARAGRAPH,
                        entries = styles,
                        currentStyleId = state.styleId,
                        canEdit = !uiState.isReadOnly && uiState.editorMode == EditorMode.EDIT,
                        onApply = { viewModel.applyParagraphStyleById(it) },
                        onCreateFromSelection = viewModel::createParagraphStyleFromSelection,
                        onUpdateFromSelection = viewModel::updateParagraphStyleFromSelection,
                        onRename = viewModel::renameParagraphStyle,
                        onDelete = viewModel::deleteParagraphStyle,
                        onValidateName = viewModel::validateParagraphStyleName
                    )
                }
                item { SectionLabel("Alignment") }
                item { AlignmentSection(state) { viewModel.applyParagraphFormat(it) } }
                item { SectionLabel("Indentation") }
                item { IndentationSection(state) { viewModel.applyParagraphFormat(it) } }
                item { SectionLabel("Spacing") }
                item { SpacingSection(state) { viewModel.applyParagraphFormat(it) } }
                item { SectionLabel("Line spacing") }
                item { LineSpacingSection(state) { viewModel.applyParagraphFormat(it) } }
                item { SectionLabel("Pagination") }
                item { PaginationSection(state) { viewModel.applyParagraphFormat(it) } }
                item { SectionLabel("Direction") }
                item { DirectionSection(state) { viewModel.applyParagraphFormat(it) } }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActionButton("Clear formatting", Modifier.weight(1f)) {
                            viewModel.clearParagraphFormatting()
                        }
                        ActionButton("Default style", Modifier.weight(1f)) {
                            viewModel.clearParagraphStyle()
                        }
                    }
                }
            }
        }
    }
}
