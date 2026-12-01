package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Floating action bar shown while [com.tosin.docprocessor.domain.editor.DocumentSelection]
 * is non-collapsed inside an editable block (WF-C4/C11–C15). Actions are rich
 * clipboard operations (copy/cut/paste) plus granular select commands
 * (word/sentence/paragraph/page/all).
 */
@Composable
fun SelectionToolbar(
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onPaste: () -> Unit,
    onSelectAll: () -> Unit,
    onSelectWord: () -> Unit = {},
    onSelectSentence: () -> Unit = {},
    onSelectParagraph: () -> Unit = {},
    onSelectPage: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectMenuOpen by remember { mutableStateOf(false) }
    Surface(
        tonalElevation = 8.dp,
        shadowElevation = 4.dp,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            TextButton(onClick = onCopy) {
                Text("Copy", style = MaterialTheme.typography.labelLarge)
            }
            TextButton(onClick = onCut) {
                Text("Cut", style = MaterialTheme.typography.labelLarge)
            }
            TextButton(onClick = onPaste) {
                Text("Paste", style = MaterialTheme.typography.labelLarge)
            }
            TextButton(onClick = { selectMenuOpen = true }) {
                Text("Select", style = MaterialTheme.typography.labelLarge)
            }
            TextButton(onClick = onSelectAll) {
                Text("Select all", style = MaterialTheme.typography.labelLarge)
            }
            DropdownMenu(
                expanded = selectMenuOpen,
                onDismissRequest = { selectMenuOpen = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Word") },
                    onClick = { selectMenuOpen = false; onSelectWord() }
                )
                DropdownMenuItem(
                    text = { Text("Sentence") },
                    onClick = { selectMenuOpen = false; onSelectSentence() }
                )
                DropdownMenuItem(
                    text = { Text("Paragraph") },
                    onClick = { selectMenuOpen = false; onSelectParagraph() }
                )
                if (onSelectPage != null) {
                    DropdownMenuItem(
                        text = { Text("Page") },
                        onClick = { selectMenuOpen = false; onSelectPage() }
                    )
                }
            }
        }
    }
}
