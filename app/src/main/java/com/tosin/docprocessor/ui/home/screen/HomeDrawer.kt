package com.tosin.docprocessor.ui.home.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Divider
import androidx.compose.material3.DrawerState
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.ui.home.BrowseLocation

@Composable
internal fun HomeDrawer(
    drawerState: DrawerState,
    selectedLocation: BrowseLocation,
    onCloseDrawer: () -> Unit,
    onSelectLocation: (BrowseLocation) -> Unit,
    onBrowseFolder: () -> Unit,
    onNavigate: (String) -> Unit,
    content: @Composable () -> Unit
) {
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Text(
                    text = "Browse",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
                )
                BrowseLocation.entries.forEach { location ->
                    DrawerEntry(location.title, when (location) {
                        BrowseLocation.RECENT -> Icons.Default.AccessTime
                        BrowseLocation.STARRED -> Icons.Default.Star
                        BrowseLocation.DOCUMENTS -> Icons.Default.Description
                        BrowseLocation.DOWNLOADS -> Icons.Default.Download
                        BrowseLocation.INTERNAL_STORAGE -> Icons.Default.Storage
                        BrowseLocation.SD_CARD -> Icons.Default.Storage
                        BrowseLocation.OTG -> Icons.Default.Usb
                        BrowseLocation.OTHERS -> Icons.Default.Folder
                    }, selected = selectedLocation == location) {
                        onCloseDrawer()
                        onSelectLocation(location)
                        when (location) {
                            // Folder-like locations browse the picked SAF tree (WF-A20).
                            BrowseLocation.DOCUMENTS, BrowseLocation.DOWNLOADS,
                            BrowseLocation.INTERNAL_STORAGE, BrowseLocation.SD_CARD,
                            BrowseLocation.OTG, BrowseLocation.OTHERS -> onBrowseFolder()
                            else -> Unit
                        }
                    }
                }
                Divider(modifier = Modifier.padding(vertical = 12.dp))
                DrawerEntry("Settings", Icons.Default.Settings) { onNavigate("settings") }
                DrawerEntry("About", Icons.Default.Info) { onNavigate("about") }
                DrawerEntry("Help & Feedback", Icons.AutoMirrored.Filled.Help) { onNavigate("help") }
            }
        }
    ) {
        content()
    }
}

@Composable
internal fun DrawerEntry(
    label: String,
    icon: ImageVector,
    selected: Boolean = false,
    onClick: () -> Unit = {}
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
        )
    )
}
