package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.CharacterFormatState
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterValue
import com.tosin.docprocessor.domain.typography.FontCatalog

/** Font family picker for the character-format sheet. */
@Composable
internal fun FontSection(
    format: CharacterFormatState?,
    onApplyFormat: (CharacterFormat) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ActionButton(
            label = format?.fontFamily ?: "Font",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            FontCatalog.sortedEntries().forEach { entry ->
                DropdownMenuItem(
                    text = { Text(entry.displayName) },
                    onClick = {
                        expanded = false
                        val name = FontCatalog.storedName(entry)
                        onApplyFormat(
                            CharacterFormat(
                                fontFamily = if (name == null) CharacterValue.Reset
                                else CharacterValue.Set(name)
                            )
                        )
                    }
                )
            }
        }
    }
}

/** Font-size presets and the reset-to-default action. */
@Composable
internal fun SizeSection(
    format: CharacterFormatState?,
    onApplyFormat: (CharacterFormat) -> Unit
) {
    val presets = listOf(8f, 9f, 10f, 11f, 12f, 14f, 16f, 18f, 20f, 24f, 28f, 32f, 36f, 48f, 72f)
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(presets) { size ->
            FormatChip("${size.toInt()}pt", format?.fontSizePoints == size) {
                onApplyFormat(CharacterFormat(fontSizePoints = CharacterValue.Set(size)))
            }
        }
    }
    TextButton(
        onClick = { onApplyFormat(CharacterFormat(fontSizePoints = CharacterValue.Reset)) },
        modifier = Modifier.padding(horizontal = 16.dp)
    ) { Text("Default size") }
}
