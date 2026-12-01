package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.style.BorderLineStyle

/** Fill, outline, border, effect and correction controls for pictures. */
@Composable
internal fun PictureAppearanceFields(
    draft: PictureFormatDraft,
    onChange: (PictureFormatDraft) -> Unit
) {
    SectionTitle("Fill and outline")
    OutlinedTextField(
        value = draft.fillColor,
        onValueChange = { onChange(draft.copy(fillColor = it)) },
        label = { Text("Fill colour (hex)") },
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = draft.strokeColor,
        onValueChange = { onChange(draft.copy(strokeColor = it)) },
        label = { Text("Outline colour (hex)") },
        modifier = Modifier.fillMaxWidth()
    )

    SectionTitle("Border")
    CheckboxRow("Show border", draft.borderEnabled) {
        onChange(draft.copy(borderEnabled = it))
    }
    if (draft.borderEnabled) {
        NumberField(
            "Width (pt)",
            draft.borderWidth,
            { onChange(draft.copy(borderWidth = it)) },
            Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = draft.borderColor,
            onValueChange = { onChange(draft.copy(borderColor = it)) },
            label = { Text("Colour") },
            modifier = Modifier.fillMaxWidth()
        )
        EnumDropdown(
            label = "Line style",
            values = BorderLineStyle.entries.toList(),
            selected = draft.borderLineStyle,
            labelFor = { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
            onSelect = { onChange(draft.copy(borderLineStyle = it)) }
        )
    }

    SectionTitle("Effects")
    CheckboxRow("Shadow", draft.shadow) { onChange(draft.copy(shadow = it)) }
    CheckboxRow("Glow", draft.glow) { onChange(draft.copy(glow = it)) }
    CheckboxRow("Reflection", draft.reflection) { onChange(draft.copy(reflection = it)) }
    CheckboxRow("Soft edges", draft.softEdges) { onChange(draft.copy(softEdges = it)) }
    CheckboxRow("Bevel", draft.bevel) { onChange(draft.copy(bevel = it)) }
    CheckboxRow("3-D", draft.threeD) { onChange(draft.copy(threeD = it)) }

    SectionTitle("Corrections")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField("Brightness", draft.brightness, { onChange(draft.copy(brightness = it)) }, Modifier.weight(1f))
        NumberField("Contrast", draft.contrast, { onChange(draft.copy(contrast = it)) }, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField("Saturation", draft.saturation, { onChange(draft.copy(saturation = it)) }, Modifier.weight(1f))
        NumberField("Hue", draft.hue, { onChange(draft.copy(hue = it)) }, Modifier.weight(1f))
    }
}

/** Small title above a group of picture properties. */
@Composable
internal fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = 8.dp)
    )
}

/** Checkbox plus label, with the whole row acting as the toggle target. */
@Composable
internal fun CheckboxRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable { onCheckedChange(!checked) }
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label)
    }
}

/** Numeric text field that keeps partially entered values as strings. */
@Composable
internal fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier
    )
}

/** Stable dropdown built from [OutlinedTextField] and [DropdownMenu]. */
@Composable
internal fun <T> EnumDropdown(
    label: String,
    values: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedTextField(
            value = labelFor(selected),
            onValueChange = {},
            label = { Text(label) },
            readOnly = true,
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { value ->
                DropdownMenuItem(
                    text = { Text(labelFor(value)) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}
