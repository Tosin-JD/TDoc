package com.tosin.docprocessor.ui.home.screen

import android.net.Uri
import androidx.compose.runtime.Composable
import com.tosin.docprocessor.ui.components.ExportFormatSheet
import com.tosin.docprocessor.ui.components.MoveConfirmDialog
import com.tosin.docprocessor.ui.components.RenameDocumentDialog
import com.tosin.docprocessor.ui.home.HomeViewModel

@Composable
internal fun HomeDialogs(
    state: HomeScreenState,
    viewModel: HomeViewModel,
    launchers: HomeFileLaunchers
) {
    state.renamingItem?.let { item ->
        RenameDocumentDialog(
            currentName = item.name,
            onConfirm = { newName ->
                state.renamingItem = null
                viewModel.renameRecentFile(Uri.parse(item.uri), newName)
            },
            onDismiss = { state.renamingItem = null }
        )
    }

    state.pendingMoveTreeUri?.let { treeUri ->
        val item = state.pendingMoveItem
        if (item != null) {
            MoveConfirmDialog(
                documentName = item.name,
                onConfirm = {
                    state.pendingMoveTreeUri = null
                    state.pendingMoveItem = null
                    viewModel.moveRecentFile(Uri.parse(item.uri), treeUri)
                },
                onDismiss = {
                    state.pendingMoveTreeUri = null
                    state.pendingMoveItem = null
                }
            )
        }
    }

    if (state.showExportSheet) {
        ExportFormatSheet(
            onSelect = { choice ->
                state.showExportSheet = false
                state.pendingExportItem?.let { launchers.launchExportDestination(it, choice) }
            },
            onDismiss = { state.showExportSheet = false }
        )
    }
}
