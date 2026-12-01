package com.tosin.docprocessor.ui.home.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.tosin.docprocessor.data.local.takePersistableDocumentAccess
import com.tosin.docprocessor.domain.document.CopyDocumentPolicy
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.ui.home.CreateDocumentFormat
import com.tosin.docprocessor.ui.home.HomeDocumentItem
import com.tosin.docprocessor.ui.home.HomeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Owns the seven SAF launchers used by HomeScreen (WF-A12/A20..A24). */
@Stable
internal class HomeFileLaunchers(
    private val context: Context,
    private val coroutineScope: CoroutineScope,
    private val viewModel: HomeViewModel,
    private val state: HomeScreenState,
    private val snackbarHostState: SnackbarHostState,
    private val pendingTemplateId: MutableState<String?>,
    private val onOpenDocument: (Uri) -> Unit,
    private val onCreateDocument: (Uri, String?) -> Unit,
    private val onBrowseFolder: (Uri, String) -> Unit,
    private val createDocxLauncher: ActivityResultLauncher<String>,
    private val createOdtLauncher: ActivityResultLauncher<String>,
    private val openDocLauncher: ActivityResultLauncher<Array<String>>,
    private val copyDestinationLauncher: ActivityResultLauncher<Intent>,
    private val moveTreeLauncher: ActivityResultLauncher<Uri?>,
    private val exportTreeLauncher: ActivityResultLauncher<Uri?>,
    private val folderLauncher: ActivityResultLauncher<Uri?>
) {
    fun launchCreate(format: CreateDocumentFormat) {
        pendingTemplateId.value = null
        when (format) {
            CreateDocumentFormat.DOCX -> createDocxLauncher.launch(format.suggestedName)
            CreateDocumentFormat.ODT -> createOdtLauncher.launch(format.suggestedName)
        }
    }

    fun launchTemplate(template: DocumentTemplate) {
        pendingTemplateId.value = template.id
        val fileName = template.suggestedFileName.ifBlank { "Untitled.${template.formatLabel.lowercase()}" }
        when (template.mimeType) {
            MimeTypes.ODT -> createOdtLauncher.launch(fileName)
            else -> createDocxLauncher.launch(fileName)
        }
    }

    // Probe the provider before navigating: deleted files or revoked
    // permissions would otherwise drop the user into a generic editor error.
    fun openDocumentChecked(item: HomeDocumentItem) {
        coroutineScope.launch {
            if (viewModel.isFileAvailable(item.uri)) {
                onOpenDocument(Uri.parse(item.uri))
            } else {
                snackbarHostState.showSnackbar(
                    message = "“${item.name}” is no longer available.",
                    actionLabel = "Remove",
                    withDismissAction = true
                ).also {
                    if (it == SnackbarResult.ActionPerformed) {
                        viewModel.removeRecentFile(item.uri)
                    }
                }
            }
        }
    }

    fun launchCopyDestination(item: HomeDocumentItem) {
        state.pendingCopyItem = item
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_TITLE, CopyDocumentPolicy.suggestCopyName(item.name))
        }
        copyDestinationLauncher.launch(intent)
    }

    fun launchMoveDestination(item: HomeDocumentItem) {
        state.pendingMoveItem = item
        moveTreeLauncher.launch(null)
    }

    fun launchExportDestination(
        item: HomeDocumentItem,
        choice: ExportDocumentPolicy.ExportChoice
    ) {
        state.pendingExportItem = item
        state.pendingExportChoice = choice
        exportTreeLauncher.launch(null)
    }

    fun launchOpenPicker() {
        openDocLauncher.launch(MimeTypes.OPEN_DOCUMENT_MIME_TYPES)
    }

    fun launchFolderPicker() {
        folderLauncher.launch(null)
    }

    suspend fun describeTree(uri: Uri): String = viewModel.describeTree(uri)
}

@Composable
internal fun rememberHomeFileLaunchers(
    viewModel: HomeViewModel,
    state: HomeScreenState,
    snackbarHostState: SnackbarHostState,
    pendingTemplateId: MutableState<String?>,
    onOpenDocument: (Uri) -> Unit,
    onCreateDocument: (Uri, String?) -> Unit,
    onBrowseFolder: (Uri, String) -> Unit
): HomeFileLaunchers {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val createDocxLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(CreateDocumentFormat.DOCX.mimeType),
        onResult = { uri: Uri? ->
            uri?.let { pickedUri ->
                takePersistableDocumentAccess(context, pickedUri)
                onCreateDocument(pickedUri, pendingTemplateId.value)
                pendingTemplateId.value = null
            }
        }
    )
    val createOdtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(CreateDocumentFormat.ODT.mimeType),
        onResult = { uri: Uri? ->
            uri?.let { pickedUri ->
                takePersistableDocumentAccess(context, pickedUri)
                onCreateDocument(pickedUri, pendingTemplateId.value)
                pendingTemplateId.value = null
            }
        }
    )
    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri: Uri? ->
            uri?.let { pickedUri ->
                takePersistableDocumentAccess(context, pickedUri)
                onOpenDocument(pickedUri)
            }
        }
    )
    // Generic create-document launcher ("*/*"): used for Make a copy, where a
    // byte-for-byte copy is written regardless of the provider's chosen type.
    val copyDestinationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val destUri = result.data?.data
        val item = state.pendingCopyItem
        state.pendingCopyItem = null
        if (destUri != null && item != null) {
            takePersistableDocumentAccess(context, destUri)
            viewModel.copyRecentFile(Uri.parse(item.uri), item.name, item.mimeType, destUri)
        }
    }
    val moveTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val item = state.pendingMoveItem
        if (uri != null && item != null) {
            takePersistableDocumentAccess(context, uri)
            state.pendingMoveTreeUri = uri
        } else {
            state.pendingMoveItem = null
        }
    }
    val exportTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val item = state.pendingExportItem
        val choice = state.pendingExportChoice
        state.pendingExportItem = null
        state.pendingExportChoice = null
        if (uri != null && item != null && choice != null) {
            takePersistableDocumentAccess(context, uri)
            viewModel.exportRecentFile(Uri.parse(item.uri), item.name, item.mimeType, uri, choice)
        }
    }
    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { uri ->
            uri?.let { picked ->
                takePersistableDocumentAccess(context, picked)
                coroutineScope.launch {
                    val name = viewModel.describeTree(picked)
                    onBrowseFolder(picked, name)
                }
            }
        }
    )
    return remember(
        context, coroutineScope, viewModel, state, snackbarHostState, pendingTemplateId,
        onOpenDocument, onCreateDocument, onBrowseFolder,
        createDocxLauncher, createOdtLauncher, openDocLauncher, copyDestinationLauncher,
        moveTreeLauncher, exportTreeLauncher, folderLauncher
    ) {
        HomeFileLaunchers(
            context, coroutineScope, viewModel, state, snackbarHostState, pendingTemplateId,
            onOpenDocument, onCreateDocument, onBrowseFolder,
            createDocxLauncher, createOdtLauncher, openDocLauncher, copyDestinationLauncher,
            moveTreeLauncher, exportTreeLauncher, folderLauncher
        )
    }
}
