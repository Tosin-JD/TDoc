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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.style.StyleLibraryPolicy
import com.tosin.docprocessor.domain.editor.FormatTriState
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.EditorViewModel

/**
 * Character-formatting sheet (WF-D21–D31): toggles, font/size/colour/
 * highlight/underline pickers, spacing presets, case transforms, clear
 * formatting, hidden-text reveal, character styles and the format painter.
 *
 * The `sheetState` argument is retained for call-site compatibility; the
 * stable [FormatSheetHost] owns presentation state.
 */
@Composable
fun CharacterFormatSheet(
    viewModel: EditorViewModel,
    uiState: EditorUiState,
    sheetState: Any,
    onDismiss: () -> Unit
) {
    val format = uiState.characterFormat
    val styles = StyleLibraryPolicy.characterEntries(uiState.styleCatalogue)
    val currentCharacterStyleId = format?.characterStyleId
    FormatSheetHost(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Format",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }
            HorizontalDivider()
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
                item { SectionLabel("Style") }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FormatChip("B", triActive(format?.bold)) {
                            viewModel.applyCharacterFormat(CharacterFormat(bold = toggleValue(format?.bold)))
                        }
                        FormatChip("I", triActive(format?.italic)) {
                            viewModel.applyCharacterFormat(CharacterFormat(italic = toggleValue(format?.italic)))
                        }
                        FormatChip("U", triActive(format?.underline)) {
                            viewModel.applyCharacterFormat(
                                CharacterFormat(
                                    underlineKind = if (format?.underline == FormatTriState.ON) {
                                        UnderlineKind.NONE
                                    } else UnderlineKind.SINGLE
                                )
                            )
                        }
                        FormatChip("S", triActive(format?.strikethrough)) {
                            viewModel.applyCharacterFormat(
                                CharacterFormat(isStrikethrough = toggleValue(format?.strikethrough))
                            )
                        }
                        FormatChip("x²", triActive(format?.superscript)) {
                            viewModel.applyCharacterFormat(
                                CharacterFormat(
                                    isSuperscript = toggleValue(format?.superscript),
                                    isSubscript = if (format?.superscript == FormatTriState.ON) true else null
                                )
                            )
                        }
                        FormatChip("x₂", triActive(format?.subscript)) {
                            viewModel.applyCharacterFormat(
                                CharacterFormat(
                                    isSubscript = toggleValue(format?.subscript),
                                    isSuperscript = if (format?.subscript == FormatTriState.ON) true else null
                                )
                            )
                        }
                    }
                }
                item { SectionLabel("Font") }
                item { FontSection(format) { viewModel.applyCharacterFormat(it) } }
                item { SectionLabel("Size") }
                item { SizeSection(format) { viewModel.applyCharacterFormat(it) } }
                item { SectionLabel("Color") }
                item { ColorSection(format) { viewModel.applyCharacterFormat(it) } }
                item { SectionLabel("Highlight") }
                item { HighlightSection(format) { viewModel.applyCharacterFormat(it) } }
                item { SectionLabel("Underline") }
                item { UnderlineSection(format) { viewModel.applyCharacterFormat(it) } }
                item { SectionLabel("Spacing") }
                item { SpacingSection(format) { viewModel.applyCharacterFormat(it) } }
                item { SectionLabel("Case") }
                item { CaseSection(viewModel::changeCase) }
                item { SectionLabel("Styles") }
                item {
                    StyleLibrarySection(
                        kind = StyleLibraryPolicy.Kind.CHARACTER,
                        entries = styles,
                        currentStyleId = currentCharacterStyleId,
                        canEdit = !uiState.isReadOnly && uiState.editorMode == EditorMode.EDIT,
                        onApply = { viewModel.applyCharacterStyleById(it) },
                        onCreateFromSelection = viewModel::createCharacterStyleFromSelection,
                        onUpdateFromSelection = viewModel::updateCharacterStyleFromSelection,
                        onRename = viewModel::renameCharacterStyle,
                        onDelete = viewModel::deleteCharacterStyle,
                        onValidateName = viewModel::validateCharacterStyleName
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActionButton("Clear formatting", Modifier.weight(1f)) {
                            viewModel.clearCharacterFormatting()
                        }
                        ActionButton(
                            if (uiState.formatPainterActive) "Painter ✓" else "Painter",
                            Modifier.weight(1f)
                        ) {
                            if (uiState.formatPainterActive) viewModel.applyFormatPainter()
                            else viewModel.activateFormatPainter()
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show hidden text", modifier = Modifier.weight(1f))
                        Switch(
                            checked = uiState.showHiddenText,
                            onCheckedChange = { viewModel.toggleShowHiddenText() }
                        )
                    }
                }
            }
        }
    }
}

private fun triActive(state: FormatTriState?): Boolean =
    state == FormatTriState.ON || state == FormatTriState.MIXED

private fun toggleValue(state: FormatTriState?): Boolean? = when (state) {
    FormatTriState.ON -> false
    else -> true
}
