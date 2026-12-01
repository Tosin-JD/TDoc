package com.tosin.docprocessor.ui.editor.layouts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.document.model.OutlineEntry
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Navigation pane (WF-B21/WF-B25): outline of headings plus a page index for
 * print view. Comments/results tabs are reserved for later features.
 */
@Composable
fun NavigationPane(
    outline: List<OutlineEntry>,
    elements: List<DocumentElement>,
    pageCount: Int,
    currentPage: Int,
    onDismiss: () -> Unit,
    onSelectOutline: (OutlineEntry) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableIntStateOf(0) }
    Surface(
        modifier = modifier
            .width(280.dp)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Close navigation pane"
                    )
                }
                Text(
                    text = "Navigation",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Outline") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Pages") })
            }
            when (tab) {
                0 -> OutlineTab(outline, elements, onSelectOutline)
                else -> PagesTab(pageCount, currentPage)
            }
        }
    }
}

@Composable
private fun OutlineTab(
    outline: List<OutlineEntry>,
    elements: List<DocumentElement>,
    onSelectOutline: (OutlineEntry) -> Unit
) {
    // Merge parser outline with section headers found in the element list so
    // documents without a parsed outline still expose structure.
    val headers = elements.filterIsInstance<DocumentElement.SectionHeader>()
    val entries = if (outline.isNotEmpty()) {
        outline
    } else {
        headers.map { OutlineEntry(it.text, it.level) }
    }
    if (entries.isEmpty()) {
        Text(
            text = "No headings in this document.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
        return
    }
    LazyColumn(modifier = Modifier.fillMaxHeight()) {
        itemsIndexed(entries) { index, entry ->
            val indent = ((entry.level - 1).coerceIn(0, 4)) * 14
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectOutline(entry) }
                    .padding(start = 16.dp + indent.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.text.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (entry.level <= 1) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (index < entries.lastIndex) {
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            }
        }
    }
}

@Composable
private fun PagesTab(pageCount: Int, currentPage: Int) {
    LazyColumn(modifier = Modifier.fillMaxHeight()) {
        itemsIndexed((1..pageCount.coerceAtLeast(1)).toList()) { _, page ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (page == currentPage) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    )
                ) {
                    Text(
                        text = "Page $page",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
