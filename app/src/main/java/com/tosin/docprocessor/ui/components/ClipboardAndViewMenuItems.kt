package com.tosin.docprocessor.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.tosin.docprocessor.domain.model.ViewMode

/** Selection clipboard actions and the explicit view-mode rows (WF-C14/C15, B9). */
@Composable
internal fun ClipboardAndViewMenuItems(
    hasSelection: Boolean,
    canEdit: Boolean,
    isReadOnly: Boolean,
    currentViewMode: ViewMode,
    onDismissRequest: () -> Unit,
    onCopySelectionClick: () -> Unit,
    onCutSelectionClick: () -> Unit,
    onViewModeChange: (ViewMode) -> Unit
) {
    if (hasSelection) {
        DropdownMenuItem(
            text = { Text("Copy") },
            onClick = {
                onCopySelectionClick()
                onDismissRequest()
            },
            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
        )
        DropdownMenuItem(
            text = { Text("Cut") },
            onClick = {
                onCutSelectionClick()
                onDismissRequest()
            },
            enabled = canEdit && !isReadOnly,
            leadingIcon = { Icon(Icons.Default.ContentCut, contentDescription = null) }
        )
        HorizontalDivider()
    }
    DropdownMenuItem(
        text = { Text("Print Layout") },
        onClick = {
            onViewModeChange(
                if (currentViewMode == ViewMode.MOBILE) ViewMode.PRINT else ViewMode.MOBILE
            )
            onDismissRequest()
        },
        trailingIcon = {
            Switch(
                checked = currentViewMode == ViewMode.PRINT,
                onCheckedChange = {
                    onViewModeChange(if (it) ViewMode.PRINT else ViewMode.MOBILE)
                    onDismissRequest()
                }
            )
        }
    )
    HorizontalDivider()
}