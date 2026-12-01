package com.tosin.docprocessor.ui.home

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.tosin.docprocessor.ui.home.screen.HomeCreateSheet
import com.tosin.docprocessor.ui.home.screen.HomeDialogs
import com.tosin.docprocessor.ui.home.screen.HomeDocumentList
import com.tosin.docprocessor.ui.home.screen.HomeDrawer
import com.tosin.docprocessor.ui.home.screen.HomeItemActionsSheet
import com.tosin.docprocessor.ui.home.screen.HomeSearchHeader
import com.tosin.docprocessor.ui.home.screen.HomeSortSheet
import com.tosin.docprocessor.ui.home.screen.rememberHomeFileLaunchers
import com.tosin.docprocessor.ui.home.screen.rememberHomeScreenState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onOpenDocument: (Uri) -> Unit,
    onCreateDocument: (Uri, String?) -> Unit,
    pendingGalleryTemplateId: String? = null,
    onPendingGalleryTemplateHandled: () -> Unit = {},
    onBrowseFolder: (Uri, String) -> Unit = { _, _ -> },
    onNavigate: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val templates by viewModel.templates.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val state = rememberHomeScreenState()

    // Template chosen in the create sheet, delivered with the picked URI.
    val pendingTemplateId = rememberSaveable { mutableStateOf<String?>(null) }
    val launchers = rememberHomeFileLaunchers(
        viewModel = viewModel,
        state = state,
        snackbarHostState = snackbarHostState,
        pendingTemplateId = pendingTemplateId,
        onOpenDocument = onOpenDocument,
        onCreateDocument = onCreateDocument,
        onBrowseFolder = onBrowseFolder
    )

    // ViewModel one-shot messages (e.g. removal success/failure) → snackbar.
    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Gallery selection arrives as a template id (survives process death);
    // resolve it against the catalog and run the normal create flow.
    LaunchedEffect(pendingGalleryTemplateId, templates) {
        val id = pendingGalleryTemplateId ?: return@LaunchedEffect
        templates.firstOrNull { it.id == id }?.let { launchers.launchTemplate(it) }
        onPendingGalleryTemplateHandled()
    }

    HomeDrawer(
        drawerState = drawerState,
        selectedLocation = uiState.selectedLocation,
        onCloseDrawer = { coroutineScope.launch { drawerState.close() } },
        onSelectLocation = { location -> viewModel.selectLocation(location) },
        onBrowseFolder = { launchers.launchFolderPicker() },
        onNavigate = onNavigate
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.surface,
            floatingActionButton = {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    FloatingActionButton(
                        onClick = { launchers.launchOpenPicker() },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = "Open file")
                    }
                    FloatingActionButton(
                        onClick = { state.showCreateSheet = true },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Create new document")
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                HomeSearchHeader(
                    uiState = uiState,
                    onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
                    onQueryChange = viewModel::updateSearchQuery,
                    onClearQuery = { viewModel.updateSearchQuery("") },
                    onOpenSort = { state.showSortSheet = true },
                    onToggleDirection = viewModel::toggleSortDirection,
                    onToggleLayout = viewModel::toggleLayoutMode,
                    onFormatFilter = viewModel::updateFormatFilter
                )
                HomeDocumentList(
                    documents = uiState.documents,
                    layoutMode = uiState.layoutMode,
                    searchQuery = uiState.searchQuery,
                    selectedLocation = uiState.selectedLocation,
                    onOpen = launchers::openDocumentChecked,
                    onMenu = { state.selectedDocument = it }
                )
            }
        }
    }

    HomeItemActionsSheet(
        state = state,
        viewModel = viewModel,
        launchers = launchers,
        snackbarHostState = snackbarHostState
    )
    HomeCreateSheet(
        state = state,
        templates = templates,
        onLaunchCreate = launchers::launchCreate,
        onLaunchTemplate = launchers::launchTemplate,
        onNavigate = onNavigate
    )
    HomeSortSheet(state = state, uiState = uiState, viewModel = viewModel)
    HomeDialogs(state = state, viewModel = viewModel, launchers = launchers)
}
