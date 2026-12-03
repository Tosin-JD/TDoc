package com.tosin.docprocessor.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.data.local.takePersistableDocumentAccess
import com.tosin.docprocessor.domain.draft.DocumentDraft
import com.tosin.docprocessor.ui.about.AboutScreen
import com.tosin.docprocessor.ui.browser.BrowserScreen
import com.tosin.docprocessor.ui.draft.DraftRecoveryDialog
import com.tosin.docprocessor.ui.draft.DraftRecoveryViewModel
import com.tosin.docprocessor.ui.editor.EditorScreen
import com.tosin.docprocessor.ui.help.HelpFeedbackScreen
import com.tosin.docprocessor.ui.home.HomeScreen
import com.tosin.docprocessor.ui.home.TemplateGalleryScreen
import com.tosin.docprocessor.ui.settings.CrashRecoveryViewModel
import com.tosin.docprocessor.ui.settings.DiagnosticsSettingsScreen
import com.tosin.docprocessor.ui.settings.SettingsScreen
import kotlinx.coroutines.launch

private enum class Route { HOME, SETTINGS, DIAGNOSTICS, ABOUT, HELP, TEMPLATES, EDITOR, BROWSER }

/** A draft payload handed from the recovery dialog to the editor (WF-A31). */
private data class PendingDraftRestore(
    val result: ParseResult,
    val uri: String?,
    val fileName: String
)

@Composable
fun AppRoot(
    incomingUri: Uri? = null,
    incomingGeneration: Long = 0L,
    queuedUris: List<Uri> = emptyList()
) {
    val backStack = remember { mutableStateListOf(Route.HOME) }
    var pendingUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingIsNew by rememberSaveable { mutableStateOf(false) }
    var pendingTemplateId by rememberSaveable { mutableStateOf<String?>(null) }
    // Template picked in the gallery; HomeScreen turns it into a CreateDocument
    // launch once we're back on the HOME route (WF-A12).
    var pendingGalleryTemplateId by rememberSaveable { mutableStateOf<String?>(null) }
    // SAF tree picked for folder browsing (WF-A20); both survive process death.
    var pendingBrowserTreeUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingBrowserName by rememberSaveable { mutableStateOf<String?>(null) }
    // Crash-recovery draft handed to the editor; intentionally not saveable —
    // the draft file on disk survives process death and is re-listed.
    var pendingDraftRestore by remember { mutableStateOf<PendingDraftRestore?>(null) }
    var showDraftRecovery by rememberSaveable { mutableStateOf(true) }
    // Extra documents from a multi-file share, opened one after another.
    val shareQueue = remember { mutableStateListOf<Uri>() }
    var showShareQueueHint by remember { mutableStateOf(false) }
    val draftRecoveryViewModel: DraftRecoveryViewModel = hiltViewModel()
    val crashRecoveryViewModel: CrashRecoveryViewModel = hiltViewModel()
    val showCrashPrompt by crashRecoveryViewModel.showPrompt.collectAsState()
    val appContext = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(incomingUri, incomingGeneration) {
        if (incomingUri != null) {
            takePersistableDocumentAccess(appContext, incomingUri)
            pendingUri = incomingUri.toString()
            pendingIsNew = false
            pendingTemplateId = null
            if (backStack.last() != Route.EDITOR) backStack.add(Route.EDITOR)
        }
        // A share can carry several documents; the editor shows one at a time,
        // so queue the rest and offer them after the first opens.
        if (incomingGeneration > 0 || queuedUris.isNotEmpty()) {
            shareQueue.clear()
            shareQueue.addAll(queuedUris)
            showShareQueueHint = shareQueue.isNotEmpty()
        }
    }
    val current = backStack.last()
    fun navigate(route: Route) { backStack.add(route) }
    fun back() { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

    BackHandler(enabled = backStack.size > 1) { back() }
    when (current) {
        Route.EDITOR -> EditorScreen(
            openDocumentUri = pendingUri?.let(Uri::parse),
            isNewDocument = pendingIsNew,
            templateId = pendingTemplateId,
            draftResult = pendingDraftRestore?.result,
            draftSourceUri = pendingDraftRestore?.uri,
            draftFileName = pendingDraftRestore?.fileName,
            onDraftRestoreHandled = { pendingDraftRestore = null },
            onCloseRequest = { back() }
        )
        Route.SETTINGS -> SettingsScreen(
            onBack = { back() },
            onOpenDiagnostics = { navigate(Route.DIAGNOSTICS) }
        )
        Route.DIAGNOSTICS -> DiagnosticsSettingsScreen(
            onBack = { back() },
            onShareReport = { text ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching {
                    appContext.startActivity(Intent.createChooser(intent, "Share diagnostics"))
                }
            }
        )
        Route.ABOUT -> AboutScreen(onBack = { back() })
        Route.HELP -> HelpFeedbackScreen(onBack = { back() })
        Route.TEMPLATES -> TemplateGalleryScreen(
            onBack = { back() },
            onSelect = { template ->
                pendingGalleryTemplateId = template.id
                back()
            }
        )
        Route.BROWSER -> {
            val treeUri = pendingBrowserTreeUri?.let(Uri::parse)
            if (treeUri != null) {
                BrowserScreen(
                    treeUri = treeUri,
                    displayName = pendingBrowserName ?: "Folder",
                    onCloseRequest = { back() },
                    onOpenDocument = { uri ->
                        pendingUri = uri.toString()
                        pendingIsNew = false
                        pendingTemplateId = null
                        navigate(Route.EDITOR)
                    }
                )
            } else {
                // Tree grant lost (e.g. process death before pick): fall back Home.
                LaunchedEffect(Unit) { back() }
            }
        }
        Route.HOME -> Box {
            HomeScreen(
                onOpenDocument = { uri ->
                    pendingUri = uri.toString()
                    pendingIsNew = false
                    pendingTemplateId = null
                    navigate(Route.EDITOR)
                },
                onCreateDocument = { uri, templateId ->
                    pendingUri = uri.toString()
                    pendingIsNew = true
                    pendingTemplateId = templateId
                    navigate(Route.EDITOR)
                },
                pendingGalleryTemplateId = pendingGalleryTemplateId,
                onPendingGalleryTemplateHandled = { pendingGalleryTemplateId = null },
                onBrowseFolder = { treeUri, displayName ->
                    pendingBrowserTreeUri = treeUri.toString()
                    pendingBrowserName = displayName
                    navigate(Route.BROWSER)
                },
                onNavigate = { destination ->
                    when (destination) {
                        "settings" -> navigate(Route.SETTINGS)
                        "about" -> navigate(Route.ABOUT)
                        "help" -> navigate(Route.HELP)
                        "templates" -> navigate(Route.TEMPLATES)
                    }
                }
            )
            if (showDraftRecovery) {
                DraftRecoveryDialog(
                    viewModel = draftRecoveryViewModel,
                    onRestore = { draft ->
                        showDraftRecovery = false
                        scope.launch {
                            val result = draftRecoveryViewModel.restore(draft.documentKey)
                            if (result != null) {
                                pendingDraftRestore = PendingDraftRestore(
                                    result = result,
                                    uri = draft.sourceUri,
                                    fileName = draft.fileName
                                )
                                pendingUri = null
                                pendingIsNew = false
                                pendingTemplateId = null
                                navigate(Route.EDITOR)
                            }
                        }
                    },
                    onDismiss = { showDraftRecovery = false }
                )
            }
        }
    }

    if (showShareQueueHint && shareQueue.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = {
                showShareQueueHint = false
                shareQueue.clear()
            },
            title = { Text("More files shared") },
            text = {
                Text(
                    "This share included ${shareQueue.size} more " +
                            (if (shareQueue.size == 1) "document" else "documents") +
                            ". Open them one at a time?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val next = shareQueue.removeAt(0)
                    showShareQueueHint = shareQueue.isNotEmpty()
                    takePersistableDocumentAccess(appContext, next)
                    pendingUri = next.toString()
                    pendingIsNew = false
                    pendingTemplateId = null
                    if (backStack.last() != Route.EDITOR) backStack.add(Route.EDITOR)
                }) { Text("Open next") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showShareQueueHint = false
                    shareQueue.clear()
                }) { Text("Not now") }
            }
        )
    }

    if (showCrashPrompt) {
        AlertDialog(
            onDismissRequest = { crashRecoveryViewModel.dismiss() },
            title = { Text("Recovered from a crash") },
            text = {
                Text(
                    "TDoc saved a local diagnostic report from the previous launch. " +
                        "You can review it in Settings and choose whether to share it."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    crashRecoveryViewModel.dismiss()
                    navigate(Route.DIAGNOSTICS)
                }) { Text("Review") }
            },
            dismissButton = {
                TextButton(onClick = { crashRecoveryViewModel.dismiss() }) { Text("Not now") }
            }
        )
    }
}
