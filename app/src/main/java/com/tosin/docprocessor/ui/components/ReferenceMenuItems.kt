package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.ui.editor.ReferenceSheetKind

/** Fields, indexes, references, notes, citations and mail-merge menu rows (WF-L). */
@Composable
internal fun ReferenceMenuItems(
    canEdit: Boolean,
    showFieldCodes: Boolean,
    onDismissRequest: () -> Unit,
    onHorizontalLineClick: () -> Unit,
    onUpdateAllFields: () -> Unit,
    onOpenReferencesSheet: (ReferenceSheetKind) -> Unit,
    onToggleFieldCodes: () -> Unit
) {
    DropdownMenuItem(
        text = { Text("Horizontal line") },
        onClick = {
            onHorizontalLineClick()
            onDismissRequest()
        },
        enabled = canEdit,
        leadingIcon = { Icon(Icons.Default.HorizontalRule, contentDescription = null) }
    )
    HorizontalDivider()
    Text(
        "References",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
    )
    DropdownMenuItem(
        text = { Text("Update all fields") },
        onClick = {
            onUpdateAllFields()
            onDismissRequest()
        },
        enabled = canEdit
    )
    listOf(
        ReferenceSheetKind.FIELD_CODE to "Field codes…",
        ReferenceSheetKind.INDEXES to "Table of contents & index…",
        ReferenceSheetKind.CROSS_REFERENCE to "Cross-reference…",
        ReferenceSheetKind.NOTE to "Footnote / endnote…",
        ReferenceSheetKind.CITATION to "Citation…",
        ReferenceSheetKind.CAPTION to "Caption…",
        ReferenceSheetKind.COMMENTS to "Review comments…",
        ReferenceSheetKind.MERGE_FIELD to "Mail merge field…"
    ).forEach { (kind, label) ->
        DropdownMenuItem(
            text = { Text(label) },
            onClick = {
                onOpenReferencesSheet(kind)
                onDismissRequest()
            },
            enabled = canEdit
        )
    }
    DropdownMenuItem(
        text = { Text("Show field codes") },
        onClick = {
            onToggleFieldCodes()
            onDismissRequest()
        },
        trailingIcon = {
            Switch(
                checked = showFieldCodes,
                onCheckedChange = {
                    onToggleFieldCodes()
                    onDismissRequest()
                }
            )
        }
    )
}
