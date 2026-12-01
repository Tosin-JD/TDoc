package com.tosin.docprocessor.ui.home.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.ui.home.DocumentLayoutMode
import com.tosin.docprocessor.ui.home.HomeUiState
import com.tosin.docprocessor.ui.home.SortDirection
import com.tosin.docprocessor.ui.home.formatLabel

@Composable
internal fun HomeSearchHeader(
    uiState: HomeUiState,
    onOpenDrawer: () -> Unit,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onOpenSort: () -> Unit,
    onToggleDirection: () -> Unit,
    onToggleLayout: () -> Unit,
    onFormatFilter: (String?) -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onOpenDrawer) {
            Icon(Icons.Default.Menu, contentDescription = "Open navigation menu")
        }
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
            singleLine = true,
            placeholder = { Text("Search documents") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = onClearQuery) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = { keyboardController?.hide() }
            )
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Sort by",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(end = 12.dp)
        )
        AssistChip(
            onClick = onOpenSort,
            label = {
                Text(
                    "${sortOptionLabel(uiState.sortOption)} " +
                        if (uiState.sortDirection == SortDirection.ASCENDING) "↑" else "↓"
                )
            },
            leadingIcon = {
                Icon(Icons.Default.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            trailingIcon = {
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        )
        Spacer(modifier = Modifier.weight(1f))
        IconButton(onClick = onToggleDirection) {
            Icon(
                imageVector = if (uiState.sortDirection == SortDirection.ASCENDING) {
                    Icons.Default.ArrowUpward
                } else {
                    Icons.Default.ArrowDownward
                },
                contentDescription = "Toggle sort direction"
            )
        }
        IconButton(onClick = onToggleLayout) {
            Icon(
                imageVector = if (uiState.layoutMode == DocumentLayoutMode.LIST) {
                    Icons.Default.GridView
                } else {
                    Icons.Default.TableRows
                },
                contentDescription = if (uiState.layoutMode == DocumentLayoutMode.LIST) {
                    "Switch to grid view"
                } else {
                    "Switch to list view"
                }
            )
        }
    }

    if (uiState.availableFormats.size > 1) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = uiState.formatFilter == null,
                    onClick = { onFormatFilter(null) },
                    label = { Text("All") }
                )
            }
            items(uiState.availableFormats, key = { it }) { format ->
                FilterChip(
                    selected = uiState.formatFilter == format,
                    onClick = {
                        onFormatFilter(
                            if (uiState.formatFilter == format) null else format
                        )
                    },
                    label = { Text(formatLabel(format)) }
                )
            }
        }
    }
}
