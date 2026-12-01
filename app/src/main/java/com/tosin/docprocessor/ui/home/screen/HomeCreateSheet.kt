package com.tosin.docprocessor.ui.home.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Description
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
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.ui.home.CreateDocumentFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeCreateSheet(
    state: HomeScreenState,
    templates: List<DocumentTemplate>,
    onLaunchCreate: (CreateDocumentFormat) -> Unit,
    onLaunchTemplate: (DocumentTemplate) -> Unit,
    onNavigate: (String) -> Unit
) {
    val createSheetState = rememberModalBottomSheetState()
    if (state.showCreateSheet) {
        ModalBottomSheet(
            onDismissRequest = { state.showCreateSheet = false },
            sheetState = createSheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Create document",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )
                CreateDocumentFormat.entries.forEach { format ->
                    ListItem(
                        modifier = Modifier.clickable {
                            state.showCreateSheet = false
                            onLaunchCreate(format)
                        },
                        headlineContent = { Text(format.label) },
                        supportingContent = { Text(format.description) },
                        leadingContent = {
                            Icon(Icons.Default.Description, contentDescription = null)
                        }
                    )
                }
                if (templates.isNotEmpty()) {
                    Text(
                        text = "From template",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                    )
                    templates.take(3).forEach { template ->
                        ListItem(
                            modifier = Modifier.clickable {
                                state.showCreateSheet = false
                                onLaunchTemplate(template)
                            },
                            headlineContent = { Text(template.name) },
                            supportingContent = {
                                Text(
                                    listOf(template.description, template.category)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                )
                            },
                            leadingContent = {
                                Icon(Icons.Default.Description, contentDescription = null)
                            },
                            trailingContent = {
                                Text(
                                    text = template.formatLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        )
                    }
                    ListItem(
                        modifier = Modifier.clickable {
                            state.showCreateSheet = false
                            onNavigate("templates")
                        },
                        headlineContent = { Text("Browse all templates") },
                        supportingContent = {
                            Text("${templates.size} templates with previews")
                        },
                        leadingContent = {
                            Icon(Icons.Default.Description, contentDescription = null)
                        },
                        trailingContent = {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}
