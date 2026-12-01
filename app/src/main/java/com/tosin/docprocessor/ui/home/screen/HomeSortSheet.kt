package com.tosin.docprocessor.ui.home.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.ui.home.DocumentSortOption
import com.tosin.docprocessor.ui.home.HomeUiState
import com.tosin.docprocessor.ui.home.HomeViewModel
import com.tosin.docprocessor.ui.home.SortDirection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeSortSheet(
    state: HomeScreenState,
    uiState: HomeUiState,
    viewModel: HomeViewModel
) {
    val sortSheetState = rememberModalBottomSheetState()
    if (state.showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { state.showSortSheet = false },
            sheetState = sortSheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Sort by",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )
                SortOptionItem(
                    label = "Last opened",
                    selected = uiState.sortOption == DocumentSortOption.LAST_OPENED,
                    onClick = {
                        viewModel.updateSortOption(DocumentSortOption.LAST_OPENED)
                        state.showSortSheet = false
                    }
                )
                SortOptionItem(
                    label = "Last modified",
                    selected = uiState.sortOption == DocumentSortOption.LAST_MODIFIED,
                    onClick = {
                        viewModel.updateSortOption(DocumentSortOption.LAST_MODIFIED)
                        state.showSortSheet = false
                    }
                )
                SortOptionItem(
                    label = "Name",
                    selected = uiState.sortOption == DocumentSortOption.NAME,
                    onClick = {
                        viewModel.updateSortOption(DocumentSortOption.NAME)
                        state.showSortSheet = false
                    }
                )
                SortOptionItem(
                    label = "Size",
                    selected = uiState.sortOption == DocumentSortOption.SIZE,
                    onClick = {
                        viewModel.updateSortOption(DocumentSortOption.SIZE)
                        state.showSortSheet = false
                    }
                )
                Divider(modifier = Modifier.padding(vertical = 12.dp))
                ListItem(
                    modifier = Modifier.clickable { viewModel.toggleSortDirection() },
                    headlineContent = {
                        Text(
                            if (uiState.sortDirection == SortDirection.ASCENDING) {
                                "Sort ascending"
                            } else {
                                "Sort descending"
                            }
                        )
                    },
                    leadingContent = {
                        Icon(
                            if (uiState.sortDirection == SortDirection.ASCENDING) {
                                Icons.Default.ArrowUpward
                            } else {
                                Icons.Default.ArrowDownward
                            },
                            contentDescription = null
                        )
                    },
                    trailingContent = {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                )
            }
        }
    }
}

@Composable
internal fun SortOptionItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(label) },
        trailingContent = if (selected) {
            { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        } else null
    )
}
