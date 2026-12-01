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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.editor.CharacterFormatState
import com.tosin.docprocessor.domain.editor.FormatTriState
import com.tosin.docprocessor.domain.formatting.CaseTransformPolicy
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterValue

/** Underline-style presets for the character-format sheet. */
@Composable
internal fun UnderlineSection(
    format: CharacterFormatState?,
    onApplyFormat: (CharacterFormat) -> Unit
) {
    val kinds = listOf(
        UnderlineKind.NONE to "None",
        UnderlineKind.SINGLE to "Single",
        UnderlineKind.DOUBLE to "Double",
        UnderlineKind.DOTTED to "Dotted",
        UnderlineKind.DASHED to "Dashed",
        UnderlineKind.WAVE to "Wavy"
    )
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(kinds) { (kind, label) ->
            val active = format?.underlineKind == kind ||
                    (kind == UnderlineKind.NONE && format?.underline == FormatTriState.OFF)
            FormatChip(label, active) {
                onApplyFormat(CharacterFormat(underlineKind = kind))
            }
        }
    }
}

/** Character-spacing and raised/lowered-position presets. */
@Composable
internal fun SpacingSection(
    format: CharacterFormatState?,
    onApplyFormat: (CharacterFormat) -> Unit
) {
    val presets = listOf(-4f, -2f, -1f, 0f, 1f, 2f, 4f)
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(presets) { pt ->
            val active = format?.letterSpacingPoints == pt
            FormatChip(if (pt == 0f) "0" else "%+d".format(pt.toInt()), active) {
                onApplyFormat(
                    CharacterFormat(
                        letterSpacingPoints = if (pt == 0f) CharacterValue.Reset
                        else CharacterValue.Set(pt)
                    )
                )
            }
        }
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(listOf(-6f, -3f, 0f, 3f, 6f)) { pt ->
            FormatChip("pos ${if (pt == 0f) "0" else "%+d".format(pt.toInt())}", format?.positionPoints == pt) {
                onApplyFormat(
                    CharacterFormat(
                        positionPoints = if (pt == 0f) CharacterValue.Reset
                        else CharacterValue.Set(pt)
                    )
                )
            }
        }
    }
}

/** Case-transform dropdown, using stable Material3 menu APIs. */
@Composable
internal fun CaseSection(onChangeCase: (CaseTransformPolicy.CaseTransform) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ActionButton(
            label = "Change case",
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CaseTransformPolicy.CaseTransform.entries.forEach { transform ->
                DropdownMenuItem(
                    text = {
                        Text(
                            transform.name.lowercase().replace('_', ' ')
                                .replaceFirstChar { it.uppercase() }
                        )
                    },
                    onClick = {
                        expanded = false
                        onChangeCase(transform)
                    }
                )
            }
        }
    }
}
