package com.tosin.docprocessor.ui.home.screen

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat.startActivity
import com.tosin.docprocessor.ui.home.HomeViewModel
import com.tosin.docprocessor.ui.home.formatFileSize
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeItemActionsSheet(
    state: HomeScreenState,
    viewModel: HomeViewModel,
    launchers: HomeFileLaunchers,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    if (state.selectedDocument != null) {
        val item = state.selectedDocument!!
        ModalBottomSheet(
            onDismissRequest = { state.selectedDocument = null },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Description,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(item.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = item.mimeType.ifBlank { "Document" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SheetAction("Open", Icons.Default.OpenInNew) {
                    state.selectedDocument = null
                    launchers.openDocumentChecked(item)
                }
                SheetAction(
                    if (item.isStarred) "Remove from starred" else "Add to starred",
                    if (item.isStarred) Icons.Default.Star else Icons.Outlined.StarBorder
                ) {
                    viewModel.toggleStarred(item.uri)
                }
                SheetAction("Share", Icons.Default.Share) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = item.mimeType.ifBlank { "*/*" }
                        putExtra(Intent.EXTRA_STREAM, Uri.parse(item.uri))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(context, Intent.createChooser(shareIntent, "Share document"), null)
                }
                Divider(modifier = Modifier.padding(vertical = 12.dp))
                SheetAction("Details", Icons.Default.Info) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            buildString {
                                append(item.name)
                                item.lastModified?.let { append(" • Modified ${formatDate(it)}") }
                                item.sizeBytes?.let { append(" • ${formatFileSize(it)}") }
                            }
                        )
                    }
                }
                SheetAction("Export", Icons.Default.Description) {
                    state.selectedDocument = null
                    state.pendingExportItem = item
                    state.showExportSheet = true
                }
                SheetAction("Make a copy", Icons.Default.Description) {
                    state.selectedDocument = null
                    launchers.launchCopyDestination(item)
                }
                SheetAction("Move", Icons.Default.Folder) {
                    state.selectedDocument = null
                    launchers.launchMoveDestination(item)
                }
                Divider(modifier = Modifier.padding(vertical = 12.dp))
                SheetAction("Rename", Icons.Default.SortByAlpha) {
                    state.selectedDocument = null
                    state.renamingItem = item
                }
                SheetAction("Remove from recents", Icons.Default.Delete) {
                    val uriToRemove = item.uri
                    state.selectedDocument = null
                    viewModel.removeRecentFile(uriToRemove)
                }
            }
        }
    }
}
