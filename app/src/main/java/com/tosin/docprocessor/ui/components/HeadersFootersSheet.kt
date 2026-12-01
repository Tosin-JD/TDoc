package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.domain.editor.HeaderFooterEditPolicy
import com.tosin.docprocessor.domain.editor.HeaderFooterFieldInsertionPolicy
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers
import com.tosin.docprocessor.ui.editor.renderer.ThumbTextField

/**
 * Headers & footers editing dialog (WF-C24, WF-K4–K8): one editable field
 * per story (kind + variant + section), with controls to add/remove variant
 * stories, link/unlink section stories to the previous section, and insert
 * page fields at the caret. Uses a stable [Dialog] rather than the
 * experimental bottom-sheet API.
 */
@Composable
fun HeadersFootersSheet(
    stories: List<HeaderFooterEditPolicy.StorySummary>,
    onEdit: (HeaderFooterEditPolicy.StoryKey, AnnotatedString) -> Unit,
    onInsertField: (
        HeaderFooterEditPolicy.StoryKey,
        HeaderFooterFieldInsertionPolicy.PageFieldKind,
        Int
    ) -> Unit,
    onAddStory: (HeaderFooterEditPolicy.StoryKey) -> Unit,
    onRemoveStory: (HeaderFooterEditPolicy.StoryKey) -> Unit,
    onLink: (HeaderFooterEditPolicy.StoryKey) -> Unit,
    onUnlink: (HeaderFooterEditPolicy.StoryKey) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Headers & footers",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
                )

                // Variant creation row (WF-K5/K6): first-page and even stories.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("first", "even").forEach { variant ->
                        listOf(HeaderFooterKind.HEADER, HeaderFooterKind.FOOTER).forEach { kind ->
                            val exists = stories.any {
                                it.key.kind == kind && it.key.variant == variant
                            }
                            if (!exists) {
                                TextButton(onClick = {
                                    onAddStory(HeaderFooterEditPolicy.StoryKey(kind, variant))
                                }) {
                                    Text("+ ${kind.name.lowercase()} $variant")
                                }
                            }
                        }
                    }
                }

                if (stories.isEmpty()) {
                    Text(
                        "This document has no headers or footers.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                stories.forEach { story ->
                    StoryEditor(
                        story = story,
                        onEdit = onEdit,
                        onInsertField = onInsertField,
                        onRemove = { onRemoveStory(story.key) },
                        onLink = { onLink(story.key) },
                        onUnlink = { onUnlink(story.key) }
                    )
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Done")
                }
            }
        }
    }
}

@Composable
private fun StoryEditor(
    story: HeaderFooterEditPolicy.StorySummary,
    onEdit: (HeaderFooterEditPolicy.StoryKey, AnnotatedString) -> Unit,
    onInsertField: (
        HeaderFooterEditPolicy.StoryKey,
        HeaderFooterFieldInsertionPolicy.PageFieldKind,
        Int
    ) -> Unit,
    onRemove: () -> Unit,
    onLink: () -> Unit,
    onUnlink: () -> Unit
) {
    val key = story.key
    val sectionLabel = key.sectionIndex?.let { " · section ${it + 1}" }.orEmpty()
    Text(
        "${key.kind.name.lowercase().replaceFirstChar { it.uppercase() }} — ${key.variant}$sectionLabel" +
                if (story.linkedToPrevious) " (linked)" else "",
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 12.dp)
    )
    if (story.fields.isNotEmpty()) {
        Text(
            "Fields: ${story.fields.distinct().joinToString()}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
    val annotated = AnnotatedStringMappers.spansToAnnotatedString(story.spans)
    val initial = remember(story.elementId) {
        TextFieldValue(annotated, TextRange(annotated.length))
    }
    var value by remember(story.elementId) { mutableStateOf(initial) }
    var lastOffset by remember(story.elementId) { mutableStateOf(annotated.length) }
    ThumbTextField(
        value = value,
        onValueChange = {
            value = it
            lastOffset = it.selection.end.coerceAtLeast(0)
            onEdit(key, it.annotatedString)
        },
        cursorColor = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HeaderFooterFieldInsertionPolicy.PageFieldKind.entries.forEach { field ->
            TextButton(onClick = { onInsertField(key, field, lastOffset) }) {
                Text(field.name)
            }
        }
        if (key.sectionIndex != null) {
            TextButton(onClick = if (story.linkedToPrevious) onUnlink else onLink) {
                Text(if (story.linkedToPrevious) "Unlink" else "Link")
            }
        }
        TextButton(onClick = onRemove) { Text("Remove") }
    }
}
