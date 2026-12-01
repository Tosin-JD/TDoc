package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.SectionEditPolicy

/**
 * Shared section heading for settings sheets (print, PDF export, page setup).
 */
@Composable
internal fun SheetSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
    )
}

/** Text field for the "all" / "current" / "1,3-5" page range syntax. */
@Composable
internal fun PageRangeField(value: String, onValueChange: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            onValueChange(raw)
        },
        label = { Text("Pages") },
        placeholder = { Text("all") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

/** Margin editor displayed in mm and committed in document points. */
@Composable
internal fun MarginPtField(
    label: String,
    valuePt: Float,
    modifier: Modifier = Modifier,
    onCommit: (Float) -> Unit
) {
    // Points are shown rounded; users think in mm but pt keeps parity with
    // the document model. 1mm ≈ 2.835pt.
    var text by remember(valuePt) {
        mutableStateOf(String.format(java.util.Locale.US, "%.1f", valuePt / 2.83465f))
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            raw.toDoubleOrNull()?.let { onCommit((it * 2.83465).toFloat()) }
        },
        label = { Text("$label (mm)") },
        singleLine = true,
        modifier = modifier
    )
}

/** Section margins/header distances displayed in mm and committed in twips. */
@Composable
internal fun MmField(
    label: String,
    twips: Int?,
    modifier: Modifier = Modifier,
    onCommit: (Int?) -> Unit
) {
    var text by remember(twips) {
        mutableStateOf(SectionEditPolicy.twipsToMm(twips)?.toString() ?: "")
    }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            val mm = raw.toDoubleOrNull()
            onCommit(mm?.let { SectionEditPolicy.mmToTwips(it) })
        },
        label = { Text(label) },
        singleLine = true,
        modifier = modifier
    )
}

/** Optional integer field used for page numbering and line numbering. */
@Composable
internal fun IntField(
    label: String,
    value: Int?,
    modifier: Modifier = Modifier,
    onCommit: (Int?) -> Unit
) {
    var text by remember(value) { mutableStateOf(value?.toString() ?: "") }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            onCommit(raw.toIntOrNull())
        },
        label = { Text(label) },
        singleLine = true,
        modifier = modifier
    )
}
