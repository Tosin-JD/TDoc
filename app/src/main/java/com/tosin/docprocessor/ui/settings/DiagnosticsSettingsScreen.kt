package com.tosin.docprocessor.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * Read-only list of locally stored diagnostics (WF-U14).
 *
 * [onShareReport] is the share gateway seam: the host route should provide a
 * WF-T3-style gateway. No share intent is launched without the explicit
 * confirmation below, and nothing is uploaded or sent automatically.
 */
@Composable
fun DiagnosticsSettingsScreen(
    onBack: () -> Unit,
    onShareReport: (String) -> Unit = {},
    viewModel: DiagnosticsSettingsViewModel = hiltViewModel()
) {
    val reports by viewModel.reports.collectAsState()
    var showShareConsent by remember { mutableStateOf(false) }
    var showClearConfirmation by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, modifier = Modifier.testTag("diagnostics.back")) {
                Text("Back")
            }
            Text("Diagnostics", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            "Reports stay in app-private storage until you choose to share them. " +
                "File paths, URI details and user text are redacted; stable codes and stack traces are kept.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            "Stored reports: ${reports.size}",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 20.dp).testTag("diagnostics.count")
        )
        if (reports.isEmpty()) {
            Text("No diagnostics stored.", modifier = Modifier.padding(top = 8.dp))
        } else {
            reports.forEach { report ->
                ListItem(
                    headlineContent = {
                        Text(report.code, modifier = Modifier.testTag("diagnostics.report.code"))
                    },
                    supportingContent = {
                        Text("${report.stage} · ${report.messageKey} · ${report.timestamp}")
                    },
                    modifier = Modifier.testTag("diagnostics.report")
                )
            }
        }
        Button(
            onClick = { showShareConsent = true },
            enabled = reports.isNotEmpty(),
            modifier = Modifier.padding(top = 16.dp).testTag("diagnostics.share")
        ) {
            Text("Share diagnostics")
        }
        Button(
            onClick = { showClearConfirmation = true },
            modifier = Modifier.padding(top = 8.dp).testTag("diagnostics.clear")
        ) {
            Text("Clear reports")
        }
    }

    if (showShareConsent) {
        AlertDialog(
            onDismissRequest = { showShareConsent = false },
            title = { Text("Share diagnostics?") },
            text = {
                Text(
                    "This opens the system share sheet with redacted diagnostic codes and stack traces. " +
                        "Nothing is sent automatically."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showShareConsent = false
                        val payload = viewModel.exportReportsText()
                        if (payload.isNotBlank()) onShareReport(payload)
                    },
                    modifier = Modifier.testTag("diagnostics.share.confirm")
                ) { Text("Share") }
            },
            dismissButton = {
                TextButton(onClick = { showShareConsent = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearConfirmation = false },
            title = { Text("Clear diagnostics?") },
            text = { Text("Stored reports will be deleted from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clear()
                        showClearConfirmation = false
                    },
                    modifier = Modifier.testTag("diagnostics.clear.confirm")
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmation = false }) { Text("Cancel") }
            }
        )
    }
}
