package com.tosin.docprocessor.ui.home.screen

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.ui.home.HomeDocumentItem

/** UI-local state for HomeScreen: selection, sheet visibility and pending actions. */
internal class HomeScreenState {
    var selectedDocument by mutableStateOf<HomeDocumentItem?>(null)
    var showSortSheet by mutableStateOf(false)
    var showCreateSheet by mutableStateOf(false)
    var showExportSheet by mutableStateOf(false)
    var renamingItem by mutableStateOf<HomeDocumentItem?>(null)
    var pendingCopyItem by mutableStateOf<HomeDocumentItem?>(null)
    var pendingMoveItem by mutableStateOf<HomeDocumentItem?>(null)
    var pendingMoveTreeUri by mutableStateOf<Uri?>(null)
    var pendingExportItem by mutableStateOf<HomeDocumentItem?>(null)
    var pendingExportChoice by mutableStateOf<ExportDocumentPolicy.ExportChoice?>(null)
}

@Composable
internal fun rememberHomeScreenState(): HomeScreenState = remember { HomeScreenState() }
