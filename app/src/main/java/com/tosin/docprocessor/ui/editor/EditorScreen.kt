package com.tosin.docprocessor.ui.editor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.tosin.docprocessor.data.local.takePersistableDocumentAccess
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.ui.theme.LocalAppIsDarkTheme
import com.tosin.docprocessor.ui.theme.ThemeViewModel
import com.tosin.docprocessor.ui.editor.screen.EditorContent
import com.tosin.docprocessor.ui.editor.screen.EditorFab
import com.tosin.docprocessor.ui.editor.screen.EditorFormattingToolbar
import com.tosin.docprocessor.ui.editor.screen.EditorScreenState
import com.tosin.docprocessor.ui.editor.screen.EditorSheetHost
import com.tosin.docprocessor.ui.editor.screen.EditorTopBar
import com.tosin.docprocessor.ui.editor.screen.rememberEditorFileLaunchers
import com.tosin.docprocessor.ui.editor.screen.rememberEditorScreenState

@Composable
fun EditorScreen(
    openDocumentUri: Uri? = null,
    isNewDocument: Boolean = false,
    templateId: String? = null,
    draftResult: ParseResult? = null,
    draftSourceUri: String? = null,
    draftFileName: String? = null,
    onDraftRestoreHandled: () -> Unit = {},
    onCloseRequest: () -> Unit = {},
    viewModel: EditorViewModel = hiltViewModel(),
    themeViewModel: ThemeViewModel = hiltViewModel()
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val focusRequester = remember { FocusRequester() }
    val uiState by viewModel.uiState.collectAsState()
    val diagnostics by viewModel.diagnostics.collectAsState()
    val themeMode by themeViewModel.themeMode.collectAsState()
    // The one resolved theme value for all document rendering in this screen.
    val isDarkTheme = LocalAppIsDarkTheme.current
    val state = rememberEditorScreenState()
    val showPasteOptions by viewModel.showPasteOptions.collectAsState()
    val comparison by viewModel.comparison.collectAsState()
    val comparisonName by viewModel.comparisonName.collectAsState()
    val openUri by viewModel.currentDocumentUri.collectAsState()
    val currentName = uiState.documentData?.filename ?: "Untitled"

    // WF-C13: cross-element selection drag controller shared by all editable
    // fields through LocalSelectionDragController.
    val selectionDragController = remember(viewModel) {
        SelectionDragController(
            onSelection = viewModel::setActiveSelection,
            catalog = { viewModel.selectionCatalog() },
            onFocusCaret = { elementId, offset, kind ->
                viewModel.focusCaretAt(elementId, offset, kind)
            }
        )
    }

    val context = LocalContext.current
    val fileLaunchers = rememberEditorFileLaunchers(context, viewModel, state)
    val onSaveRequested: () -> Unit = { fileLaunchers.onSaveRequested(openUri != null) }

    // P5-T11: feed the live rich layout fragments to the selection registry so
    // offscreen/cross-page ranges keep their geometry when their surfaces are
    // not composed (e.g. after repagination or a page remount).
    val layoutFragments by viewModel.layoutFragments.collectAsState()
    DisposableEffect(selectionDragController, layoutFragments) {
        val snapshot = layoutFragments
        selectionDragController.registry.setLayoutFragmentsProvider {
            snapshot?.fragments.orEmpty().map { it.toLayoutFragment() }
        }
        onDispose { selectionDragController.registry.setLayoutFragmentsProvider { emptyList() } }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(openDocumentUri?.toString(), isNewDocument, templateId) {
        openDocumentUri?.let { uri ->
            takePersistableDocumentAccess(context, uri)
            if (isNewDocument) {
                viewModel.onFileCreated(uri, templateId)
            } else {
                viewModel.onFilePicked(uri)
            }
        }
    }

    // Crash-recovery draft (WF-A31): mutually exclusive with the normal open
    // path; AppRoot clears the payload via onDraftRestoreHandled so a
    // recomposition cannot open the same draft twice.
    LaunchedEffect(draftResult) {
        draftResult?.let { result ->
            viewModel.openRestoredDraft(
                result = result,
                uri = draftSourceUri?.let(Uri::parse),
                fileName = draftFileName ?: "Recovered draft"
            )
            onDraftRestoreHandled()
        }
    }

    // Autosave (WF-A30): flush the pending draft when the app leaves the
    // foreground so backgrounding/crashes cannot lose the debounce window.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushAutosave()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel.documentElements.isNotEmpty(), uiState.editorMode) {
        if (viewModel.documentElements.isNotEmpty() && uiState.editorMode == EditorMode.EDIT) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    BackHandler {
        if (uiState.editorMode == EditorMode.EDIT) {
            viewModel.toggleEditorMode()
        } else {
            viewModel.closeDocument()
            onCloseRequest()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // In edit mode the formatting toolbar owns the bottom edge and applies
        // max(navigation bar, ime) itself. Keeping the Scaffold's bottom inset here
        // would stack navigation-bar padding under the toolbar while the keyboard is
        // open. Preview mode keeps the default insets (FAB and content safe area).
        contentWindowInsets = if (uiState.editorMode == EditorMode.EDIT) {
            WindowInsets.safeDrawing.only(
                WindowInsetsSides.Horizontal + WindowInsetsSides.Top
            )
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
        topBar = {
            EditorTopBar(
                uiState = uiState,
                state = state,
                fileLaunchers = fileLaunchers,
                viewModel = viewModel,
                themeViewModel = themeViewModel,
                currentName = currentName,
                hasDocumentUri = openUri != null,
                themeMode = themeMode,
                onSaveRequested = onSaveRequested,
                onCloseRequest = onCloseRequest
            )
        },
        floatingActionButton = { EditorFab(uiState = uiState, viewModel = viewModel) },
        modifier = Modifier
            .fillMaxSize()
            // WF-B30: hardware keyboard shortcuts (Ctrl/Cmd based).
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val ctrl = event.isCtrlPressed || event.isMetaPressed
                when {
                    ctrl && event.key == Key.S && !event.isShiftPressed -> {
                        onSaveRequested(); true
                    }

                    ctrl && event.key == Key.Z && event.isShiftPressed -> {
                        viewModel.redo(); true
                    }

                    ctrl && event.key == Key.Z -> {
                        viewModel.undo(); true
                    }

                    ctrl && event.key == Key.Y -> {
                        viewModel.redo(); true
                    }

                    ctrl && event.key == Key.A && uiState.editorMode == EditorMode.EDIT -> {
                        viewModel.requestSelectAll(); true
                    }

                    // WF-L3: Word's "update all fields" shortcut.
                    ctrl && event.isShiftPressed && event.key == Key.F9 -> {
                        viewModel.updateAllFields(); true
                    }

                    event.key == Key.Escape && uiState.editorMode == EditorMode.EDIT -> {
                        viewModel.toggleEditorMode(); true
                    }

                    else -> false
                }
            }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            CompositionLocalProvider(LocalSelectionDragController provides selectionDragController) {
                EditorContent(
                    uiState = uiState,
                    state = state,
                    viewModel = viewModel,
                    focusRequester = focusRequester,
                    isDarkTheme = isDarkTheme,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
                EditorFormattingToolbar(
                    uiState = uiState,
                    state = state,
                    viewModel = viewModel
                )
            }
        }
    }

    EditorSheetHost(
        uiState = uiState,
        state = state,
        viewModel = viewModel,
        fileLaunchers = fileLaunchers,
        showPasteOptions = showPasteOptions,
        comparison = comparison,
        comparisonName = comparisonName,
        diagnostics = diagnostics,
        currentName = currentName
    )
}

/**
 * Preview-mode save affordance (WF-A25). Disabled while a save is running or
 * for read-only documents; reads "Save As" when no document URI exists yet.
 */
@Composable
internal fun PreviewSaveAction(
    isSaving: Boolean,
    isReadOnly: Boolean,
    hasDocumentUri: Boolean,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, enabled = !isSaving && !isReadOnly) {
        Icon(
            Icons.Default.Save,
            contentDescription = if (hasDocumentUri) "Save" else "Save As",
            tint = if (isReadOnly) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.primary
            }
        )
    }
}
