package com.tosin.docprocessor.ui.editor.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.AutosavePolicy

/**
 * Calm, actionable content state for an empty or unreadable document. Parser
 * internals are never shown here.
 */
@Composable
internal fun DocumentStateMessage(
    title: String,
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.padding(24.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

/**
 * Subtle autosave indicator (WF-A30): shows draft-save progress without
 * intruding on the document canvas. Hidden while idle.
 */
@Composable
internal fun AutosaveStatusChip(
    status: AutosavePolicy.AutosaveStatus,
    modifier: Modifier = Modifier
) {
    if (status == AutosavePolicy.AutosaveStatus.IDLE) return
    val label = when (status) {
        AutosavePolicy.AutosaveStatus.SCHEDULED -> "Autosave scheduled"
        AutosavePolicy.AutosaveStatus.SAVING -> "Saving draft…"
        AutosavePolicy.AutosaveStatus.SAVED -> "Autosaved"
        AutosavePolicy.AutosaveStatus.FAILED -> "Autosave failed"
        AutosavePolicy.AutosaveStatus.IDLE -> return
    }
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun PageCounterPill(currentPage: Int, pageCount: Int) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.semantics {
            contentDescription = "Page $currentPage of $pageCount"
        }
    ) {
        Text(
            text = "$currentPage / $pageCount",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
