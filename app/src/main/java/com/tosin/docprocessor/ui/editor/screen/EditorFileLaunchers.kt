package com.tosin.docprocessor.ui.editor.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import com.tosin.docprocessor.data.local.PickedImageStore
import com.tosin.docprocessor.data.local.takePersistableDocumentAccess
import com.tosin.docprocessor.domain.document.CopyDocumentPolicy
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.document.SaveAsDocumentPolicy
import com.tosin.docprocessor.ui.editor.EditorViewModel

@Stable
internal class EditorFileLaunchers(
    private val viewModel: EditorViewModel,
    private val state: EditorScreenState,
    private val compareLauncher: ActivityResultLauncher<Array<String>>,
    private val imagePickerLauncher: ActivityResultLauncher<String>,
    private val cameraLauncher: ActivityResultLauncher<Void?>,
    private val saveAsDestinationLauncher: ActivityResultLauncher<Intent>,
    private val copyDestinationLauncher: ActivityResultLauncher<Intent>,
    private val moveTreeLauncher: ActivityResultLauncher<Uri?>,
    private val exportTreeLauncher: ActivityResultLauncher<Uri?>,
    private val pdfExportLauncher: ActivityResultLauncher<String>
) {
    fun launchPdfExport(fileName: String) {
        val filenameWithoutExt = fileName.substringBeforeLast('.', "document")
        pdfExportLauncher.launch("$filenameWithoutExt.pdf")
    }

    fun launchSaveAs(currentName: String, target: DocumentOutputTarget) {
        state.pendingSaveAsTarget = target
        val suggested = SaveAsDocumentPolicy.suggestSaveAsName(currentName, target)
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_TITLE, suggested)
        }
        saveAsDestinationLauncher.launch(intent)
    }

    fun launchCopyDestination(currentName: String) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_TITLE, CopyDocumentPolicy.suggestCopyName(currentName))
        }
        copyDestinationLauncher.launch(intent)
    }

    fun launchMoveDestination() {
        moveTreeLauncher.launch(null)
    }

    fun launchExportDestination(choice: ExportDocumentPolicy.ExportChoice) {
        state.pendingExportChoice = choice
        exportTreeLauncher.launch(null)
    }

    fun launchCompare() {
        compareLauncher.launch(arrayOf("*/*"))
    }

    fun launchImagePicker(replaceId: String?) {
        state.pendingReplaceImageId = replaceId
        imagePickerLauncher.launch("image/*")
    }

    fun launchCamera(replaceId: String?) {
        state.pendingReplaceImageId = replaceId
        cameraLauncher.launch(null)
    }

    fun onSaveRequested(hasDocumentUri: Boolean) {
        if (hasDocumentUri) viewModel.saveCurrentFile() else state.showSaveAsSheet = true
    }
}

@Composable
internal fun rememberEditorFileLaunchers(
    context: Context,
    viewModel: EditorViewModel,
    state: EditorScreenState
): EditorFileLaunchers {
    val compareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            takePersistableDocumentAccess(context, it)
            viewModel.compareWithDocument(it)
            state.showCompareSheet = true
        }
    }
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val path = uri?.let { PickedImageStore.copy(context, it) }
        if (uri != null && path == null) {
            viewModel.notifyUser("Selected file is not a supported image.")
        }
        if (path != null) {
            val target = state.pendingReplaceImageId
            state.pendingReplaceImageId = null
            if (target == null) viewModel.insertImage(path) else viewModel.replaceImage(path, target)
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        val path = bitmap?.let { PickedImageStore.fromBitmap(context, it) }
        if (path != null) {
            val target = state.pendingReplaceImageId
            state.pendingReplaceImageId = null
            if (target == null) viewModel.insertImage(path) else viewModel.replaceImage(path, target)
        }
    }
    val saveAsDestinationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val destUri = result.data?.data
        val target = state.pendingSaveAsTarget
        state.pendingSaveAsTarget = null
        if (destUri != null && target != null) {
            takePersistableDocumentAccess(context, destUri)
            viewModel.saveAs(destUri, target)
        }
    }
    val copyDestinationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        result.data?.data?.let { destUri ->
            takePersistableDocumentAccess(context, destUri)
            viewModel.copyCurrentDocument(destUri)
        }
    }
    val moveTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            takePersistableDocumentAccess(context, it)
            state.pendingMoveTreeUri = it
        }
    }
    val exportTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        val choice = state.pendingExportChoice
        state.pendingExportChoice = null
        if (uri != null && choice != null) {
            takePersistableDocumentAccess(context, uri)
            viewModel.exportCurrentDocument(uri, choice)
        }
    }
    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        uri?.let {
            takePersistableDocumentAccess(context, it)
            viewModel.exportPdf(it)
        }
    }
    return remember(
        viewModel,
        state,
        compareLauncher,
        imagePickerLauncher,
        cameraLauncher,
        saveAsDestinationLauncher,
        copyDestinationLauncher,
        moveTreeLauncher,
        exportTreeLauncher,
        pdfExportLauncher
    ) {
        EditorFileLaunchers(
            viewModel = viewModel,
            state = state,
            compareLauncher = compareLauncher,
            imagePickerLauncher = imagePickerLauncher,
            cameraLauncher = cameraLauncher,
            saveAsDestinationLauncher = saveAsDestinationLauncher,
            copyDestinationLauncher = copyDestinationLauncher,
            moveTreeLauncher = moveTreeLauncher,
            exportTreeLauncher = exportTreeLauncher,
            pdfExportLauncher = pdfExportLauncher
        )
    }
}
