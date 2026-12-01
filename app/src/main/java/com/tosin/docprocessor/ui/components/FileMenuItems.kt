package com.tosin.docprocessor.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/** File actions and the starred toggle in the editor overflow menu. */
@Composable
internal fun FileMenuItems(
    isSaving: Boolean,
    isReadOnly: Boolean,
    isStarred: Boolean,
    onDismissRequest: () -> Unit,
    onSaveClick: () -> Unit,
    onSaveAsClick: () -> Unit,
    onRenameClick: () -> Unit,
    onMakeCopyClick: () -> Unit,
    onExportPdfClick: () -> Unit,
    onShareExportClick: () -> Unit,
    onPrintClick: () -> Unit,
    onExportClick: () -> Unit,
    onMoveClick: () -> Unit,
    onToggleStarred: () -> Unit
) {
    DropdownMenuItem(
        text = { Text("Save") },
        onClick = {
            onSaveClick()
            onDismissRequest()
        },
        enabled = !isSaving && !isReadOnly,
        leadingIcon = { Icon(Icons.Default.Save, contentDescription = null) }
    )
    DropdownMenuItem(
        text = { Text("Save As…") },
        onClick = {
            onSaveAsClick()
            onDismissRequest()
        },
        enabled = !isSaving,
        leadingIcon = { Icon(Icons.Default.Save, contentDescription = null) }
    )
    DropdownMenuItem(
        text = { Text("Rename") },
        onClick = {
            onRenameClick()
            onDismissRequest()
        },
        enabled = !isSaving,
        leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null) }
    )
    DropdownMenuItem(
        text = { Text("Make a copy") },
        onClick = {
            onMakeCopyClick()
            onDismissRequest()
        },
        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
    )
    DropdownMenuItem(
        text = { Text("Export as PDF…") },
        onClick = {
            onExportPdfClick()
            onShareExportClick()
            onDismissRequest()
        },
        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) }
    )
    DropdownMenuItem(
        text = { Text("Print…") },
        onClick = {
            onPrintClick()
            onShareExportClick()
            onDismissRequest()
        },
        leadingIcon = { Icon(Icons.Default.Print, contentDescription = null) }
    )
    DropdownMenuItem(
        text = { Text("Export…") },
        onClick = {
            onExportClick()
            onDismissRequest()
        },
        enabled = !isSaving,
        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) }
    )
    DropdownMenuItem(
        text = { Text("Move") },
        onClick = {
            onMoveClick()
            onDismissRequest()
        },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) }
    )
    DropdownMenuItem(
        text = { Text(if (isStarred) "Remove from starred" else "Add to starred") },
        onClick = {
            onToggleStarred()
            onDismissRequest()
        },
        trailingIcon = {
            Switch(
                checked = isStarred,
                onCheckedChange = {
                    onToggleStarred()
                    onDismissRequest()
                }
            )
        }
    )
}
