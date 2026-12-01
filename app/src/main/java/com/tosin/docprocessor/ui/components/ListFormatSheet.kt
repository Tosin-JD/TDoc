package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ListFormatPatch
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.formatting.ListTemplate
import com.tosin.docprocessor.ui.editor.EditorUiState
import com.tosin.docprocessor.ui.editor.EditorViewModel

/**
 * List-formatting dialog covering WF-F6–F17: list kind, bullet symbol/font/
 * size, numbering format, multilevel templates, start value, restart/continue,
 * checkbox state, indentation, promote/demote and remove.
 *
 * Uses only stable Material3 components (no experimental/opt-in APIs). Every
 * action is routed through [EditorViewModel]; no document state is mutated
 * from this composable.
 */
@Composable
fun ListFormatSheet(
    viewModel: EditorViewModel,
    uiState: EditorUiState,
    onDismiss: () -> Unit
) {
    val state = uiState.listFormat
    var startValue by remember { mutableStateOf((state?.startValue ?: 1).toString()) }
    var customName by remember { mutableStateOf("Custom list") }
    var customLevelCount by remember { mutableStateOf(3) }
    var customLevel by remember { mutableStateOf(0) }
    var customIsLegal by remember { mutableStateOf(false) }
    val customFormats = remember { mutableStateListOf(*defaultCustomFormats()) }
    val customLevelTexts = remember { mutableStateListOf(*defaultCustomLevelTexts()) }
    val customBullets = remember { mutableStateListOf<String>(*Array(ListTemplate.MAX_LEVELS) { "" }) }
    val customStarts = remember { mutableStateListOf<String>(*Array(ListTemplate.MAX_LEVELS) { "1" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("List format", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                ListSectionLabel("List style")
                ButtonRow {
                    OptionButton("Bullets", state?.kind == ListFormatKind.BULLET) {
                        viewModel.createList(ListFormatKind.BULLET)
                    }
                    OptionButton("Numbers", state?.kind == ListFormatKind.NUMBERED) {
                        viewModel.createList(ListFormatKind.NUMBERED)
                    }
                    OptionButton("Legal", state?.kind == ListFormatKind.LEGAL) {
                        viewModel.createList(ListFormatKind.LEGAL)
                    }
                    OptionButton("Checks", state?.kind == ListFormatKind.CHECKBOX) {
                        viewModel.createList(ListFormatKind.CHECKBOX)
                    }
                }

                ListSectionLabel("Number format")
                ButtonRow {
                    listOf(
                        "1." to ListNumberFormat.DECIMAL,
                        "01." to ListNumberFormat.DECIMAL_ZERO,
                        "a." to ListNumberFormat.LOWER_LETTER,
                        "A." to ListNumberFormat.UPPER_LETTER,
                        "i." to ListNumberFormat.LOWER_ROMAN,
                        "I." to ListNumberFormat.UPPER_ROMAN,
                        "1st." to ListNumberFormat.ORDINAL_TEXT
                    ).forEach { (label, format) ->
                        OptionButton(label, state?.numberFormat == format) {
                            viewModel.applyListFormat(
                                ListFormatPatch(kind = ListFormatKind.NUMBERED, numberFormat = format)
                            )
                        }
                    }
                }

                ListSectionLabel("Bullet symbol")
                ButtonRow {
                    listOf("•", "◦", "▪", "–").forEach { glyph ->
                        OptionButton(glyph, state?.bulletChar == glyph) {
                            viewModel.applyListFormat(
                                ListFormatPatch(kind = ListFormatKind.BULLET, bulletChar = glyph)
                            )
                        }
                    }
                }

                ListSectionLabel("Bullet font / size")
                ButtonRow {
                    listOf("Arial", "Symbol", "Wingdings").forEach { font ->
                        OptionButton(font, state?.bulletFont == font) {
                            viewModel.applyListFormat(ListFormatPatch(bulletFont = font))
                        }
                    }
                }
                ButtonRow {
                    listOf(8f, 10f, 12f, 14f).forEach { size ->
                        OptionButton("${size.toInt()}pt", state?.bulletSizePoints == size) {
                            viewModel.applyListFormat(ListFormatPatch(bulletSizePoints = size))
                        }
                    }
                }

                ListSectionLabel("Multilevel template")
                ButtonRow {
                    listOf(
                        "Bullets" to ListTemplate.BULLETS,
                        "Numbers" to ListTemplate.NUMBERS,
                        "Legal" to ListTemplate.LEGAL,
                        "Checks" to ListTemplate.CHECKBOXES
                    ).forEach { (label, template) ->
                        OptionButton(label, state?.templateId == template.id) {
                            viewModel.setListTemplate(template)
                        }
                    }
                }

                CustomListEditor(
                    name = customName,
                    onNameChange = { customName = it },
                    isLegal = customIsLegal,
                    onToggleLegal = { customIsLegal = !customIsLegal },
                    levelCount = customLevelCount,
                    level = customLevel,
                    onLevelCountChange = { customLevelCount = it },
                    onLevelChange = { customLevel = it },
                    formats = customFormats,
                    onFormatChange = { index, format -> customFormats[index] = format },
                    levelTexts = customLevelTexts,
                    onLevelTextChange = { index, text -> customLevelTexts[index] = text },
                    bullets = customBullets,
                    onBulletChange = { index, bullet -> customBullets[index] = bullet },
                    starts = customStarts,
                    onStartChange = { index, start -> customStarts[index] = start },
                    onApplyTemplate = viewModel::setListTemplate
                )

                ListSectionLabel("Numbering")
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    OutlinedTextField(
                        value = startValue,
                        onValueChange = { startValue = it.filter(Char::isDigit).take(4) },
                        label = { Text("Start at") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        startValue.toIntOrNull()?.let(viewModel::setListStartValue)
                    }) {
                        Text("Apply")
                    }
                }
                ButtonRow {
                    OptionButton("Restart here", false) { viewModel.restartListNumbering() }
                    OptionButton("Continue previous", false) { viewModel.continueListFromPrevious() }
                    OptionButton(
                        if (state?.isChecked == true) "☑ Checked" else "☐ Checked",
                        state?.isChecked == true
                    ) { viewModel.toggleListCheckbox() }
                }

                ListSectionLabel("Level and indent")
                ButtonRow {
                    OptionButton("− Level", false) { viewModel.promoteListItems() }
                    Text(
                        text = "Level ${(state?.level ?: 0) + 1}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    OptionButton("+ Level", false) { viewModel.demoteListItems() }
                    OptionButton("Indent −", false) { viewModel.changeListIndent(-18f) }
                    OptionButton("Indent +", false) { viewModel.changeListIndent(18f) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = {
            TextButton(onClick = {
                viewModel.removeListFormatting()
                onDismiss()
            }) { Text("Remove list") }
        }
    )
}

/** Horizontal row of list option buttons. */
@Composable
internal fun ButtonRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
    ) { content() }
}

/** Compact choice button that highlights the selected option. */
@Composable
internal fun OptionButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    TextButton(onClick = onClick, modifier = Modifier.padding(horizontal = 2.dp)) {
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface
        )
    }
}
