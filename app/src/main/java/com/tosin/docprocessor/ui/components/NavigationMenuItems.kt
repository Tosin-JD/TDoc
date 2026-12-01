package com.tosin.docprocessor.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Toc
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.style.SectionBreakType
import com.tosin.docprocessor.domain.editor.DocumentBreakPolicy

/** Navigation, break insertion, compare and document-tool menu rows. */
@Composable
internal fun NavigationMenuItems(
    canEdit: Boolean,
    isReadOnly: Boolean,
    isFocusMode: Boolean,
    canInsertColumnBreak: Boolean,
    onDismissRequest: () -> Unit,
    onToggleFocusMode: () -> Unit,
    onToggleNavigationPane: () -> Unit,
    onInsertBreak: (DocumentBreakPolicy.BreakKind) -> Unit,
    onInsertSectionBreak: (SectionBreakType) -> Unit,
    onCompareClick: () -> Unit,
    onPageSetupClick: () -> Unit,
    onHeadersFootersClick: () -> Unit,
    onDocumentOutlineClick: () -> Unit,
    onFindReplaceClick: () -> Unit,
    onWordCountClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text("Focus mode") },
        onClick = {
            onToggleFocusMode()
            onDismissRequest()
        },
        trailingIcon = {
            Switch(
                checked = isFocusMode,
                onCheckedChange = {
                    onToggleFocusMode()
                    onDismissRequest()
                }
            )
        }
    )
    DropdownMenuItem(
        text = { Text("Navigation pane") },
        onClick = {
            onToggleNavigationPane()
            onDismissRequest()
        }
    )
    DropdownMenuItem(
        text = { Text("Page break") },
        onClick = {
            onInsertBreak(DocumentBreakPolicy.BreakKind.PAGE)
            onDismissRequest()
        },
        enabled = canEdit && !isReadOnly
    )
    listOf(
        SectionBreakType.NEXT_PAGE to "Next page",
        SectionBreakType.CONTINUOUS to "Continuous",
        SectionBreakType.EVEN_PAGE to "Even page",
        SectionBreakType.ODD_PAGE to "Odd page"
    ).forEach { (type, label) ->
        DropdownMenuItem(
            text = { Text("Section break ($label)") },
            onClick = {
                onInsertSectionBreak(type)
                onDismissRequest()
            },
            enabled = canEdit && !isReadOnly
        )
    }
    DropdownMenuItem(
        text = { Text("Column break") },
        onClick = {
            onInsertBreak(DocumentBreakPolicy.BreakKind.COLUMN)
            onDismissRequest()
        },
        enabled = canEdit && !isReadOnly && canInsertColumnBreak
    )
    DropdownMenuItem(
        text = { Text("Compare document…") },
        onClick = {
            onCompareClick()
            onDismissRequest()
        }
    )
    HorizontalDivider()
    DropdownMenuItem(
        text = { Text("Page setup…") },
        onClick = {
            onPageSetupClick()
            onDismissRequest()
        },
        enabled = canEdit && !isReadOnly
    )
    DropdownMenuItem(
        text = { Text("Headers & footers") },
        onClick = {
            onHeadersFootersClick()
            onDismissRequest()
        },
        enabled = canEdit && !isReadOnly
    )
    DropdownMenuItem(
        text = { Text("Document Outline") },
        onClick = {
            onDocumentOutlineClick()
            onDismissRequest()
        },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Toc, contentDescription = null) }
    )
    DropdownMenuItem(
        text = { Text("Find and replace") },
        onClick = {
            onFindReplaceClick()
            onDismissRequest()
        },
        leadingIcon = { Icon(Icons.Default.FindInPage, contentDescription = null) }
    )
    DropdownMenuItem(
        text = { Text("Word count") },
        onClick = {
            onWordCountClick()
            onDismissRequest()
        },
        trailingIcon = {
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }
    )
}
