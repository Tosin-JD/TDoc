package com.tosin.docprocessor.ui.home.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.ui.home.BrowseLocation
import com.tosin.docprocessor.ui.home.DocumentLayoutMode
import com.tosin.docprocessor.ui.home.HomeDocumentItem

@Composable
internal fun HomeDocumentList(
    documents: List<HomeDocumentItem>,
    layoutMode: DocumentLayoutMode,
    searchQuery: String,
    selectedLocation: BrowseLocation,
    onOpen: (HomeDocumentItem) -> Unit,
    onMenu: (HomeDocumentItem) -> Unit
) {
    if (documents.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = when {
                    searchQuery.isNotBlank() ->
                        "No documents match \"${searchQuery.trim()}\"."
                    selectedLocation == BrowseLocation.RECENT ->
                        "No recent documents yet."
                    selectedLocation == BrowseLocation.STARRED ->
                        "No starred documents yet. Open a document's options and choose Add to starred."
                    selectedLocation == BrowseLocation.DOCUMENTS ->
                        "Browse supported documents using the system document picker."
                    selectedLocation == BrowseLocation.DOWNLOADS ->
                        "Choose a supported file from Downloads in the system document picker."
                    selectedLocation == BrowseLocation.INTERNAL_STORAGE ->
                        "Select an internal storage folder to grant access."
                    selectedLocation == BrowseLocation.SD_CARD ->
                        "Select an SD card folder. Android requires folder access to be granted."
                    selectedLocation == BrowseLocation.OTG ->
                        "Connect a USB drive, then select its folder to grant access."
                    selectedLocation == BrowseLocation.OTHERS ->
                        "Choose a supported document from another location."
                    else -> "No documents found."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else if (layoutMode == DocumentLayoutMode.LIST) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(documents, key = { it.uri }) { item ->
                DocumentListItem(
                    item = item,
                    onClick = { onOpen(item) },
                    onMenuClick = { onMenu(item) }
                )
            }
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 168.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(documents, key = { it.uri }) { item ->
                DocumentGridItem(
                    item = item,
                    onClick = { onOpen(item) },
                    onMenuClick = { onMenu(item) }
                )
            }
        }
    }
}
