package com.tosin.docprocessor.ui.components

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.tosin.docprocessor.domain.model.ThemeMode

/** Visual-aid toggles in the editor overflow menu. */
@Composable
internal fun VisibilityMenuItems(
    showFormattingMarks: Boolean,
    showTableGridlines: Boolean,
    showObjectHandles: Boolean,
    showRuler: Boolean,
    isSuggestChangesEnabled: Boolean,
    onDismissRequest: () -> Unit,
    onToggleFormattingMarks: () -> Unit,
    onToggleGridlines: () -> Unit,
    onToggleObjectHandles: () -> Unit,
    onToggleRuler: () -> Unit,
    onToggleSuggestChanges: () -> Unit
) {
    DropdownMenuItem(
        text = { Text("Formatting marks") },
        onClick = {
            onToggleFormattingMarks()
            onDismissRequest()
        },
        trailingIcon = {
            Switch(
                checked = showFormattingMarks,
                onCheckedChange = {
                    onToggleFormattingMarks()
                    onDismissRequest()
                }
            )
        }
    )
    DropdownMenuItem(
        text = { Text("Table gridlines") },
        onClick = {
            onToggleGridlines()
            onDismissRequest()
        },
        trailingIcon = {
            Switch(
                checked = showTableGridlines,
                onCheckedChange = {
                    onToggleGridlines()
                    onDismissRequest()
                }
            )
        }
    )
    DropdownMenuItem(
        text = { Text("Object handles") },
        onClick = {
            onToggleObjectHandles()
            onDismissRequest()
        },
        trailingIcon = {
            Switch(
                checked = showObjectHandles,
                onCheckedChange = {
                    onToggleObjectHandles()
                    onDismissRequest()
                }
            )
        }
    )
    DropdownMenuItem(
        text = { Text("Ruler") },
        onClick = {
            onToggleRuler()
            onDismissRequest()
        },
        trailingIcon = {
            Switch(
                checked = showRuler,
                onCheckedChange = {
                    onToggleRuler()
                    onDismissRequest()
                }
            )
        }
    )
    DropdownMenuItem(
        text = { Text("Suggest Changes") },
        onClick = {
            onToggleSuggestChanges()
            onDismissRequest()
        },
        trailingIcon = {
            Switch(
                checked = isSuggestChangesEnabled,
                onCheckedChange = {
                    onToggleSuggestChanges()
                    onDismissRequest()
                }
            )
        }
    )
}

/** Theme selection rows for the editor overflow menu. */
@Composable
internal fun AppearanceMenuItems(
    themeMode: ThemeMode,
    onSetThemeMode: (ThemeMode) -> Unit,
    onDismissRequest: () -> Unit
) {
    ThemeMode.entries.forEach { mode ->
        val label = when (mode) {
            ThemeMode.SYSTEM -> "System"
            ThemeMode.LIGHT -> "Light"
            ThemeMode.DARK -> "Dark"
        }
        DropdownMenuItem(
            text = { Text("$label mode") },
            onClick = {
                onSetThemeMode(mode)
                onDismissRequest()
            },
            trailingIcon = {
                RadioButton(
                    selected = themeMode == mode,
                    onClick = {
                        onSetThemeMode(mode)
                        onDismissRequest()
                    },
                    modifier = Modifier.semantics { contentDescription = "$label mode" }
                )
            }
        )
    }
}
