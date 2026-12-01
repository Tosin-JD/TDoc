package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.formatting.CharacterStylePolicy

/** Named character-style chips; shows a hint when the document has none. */
@Composable
internal fun CharacterStyleSection(
    styles: List<CharacterStylePolicy.CharacterStyleEntry>,
    onApplyStyle: (CharacterStylePolicy.CharacterStyleEntry) -> Unit
) {
    if (styles.isEmpty()) {
        Text(
            "No named character styles in this document",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        return
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(styles.take(12)) { entry ->
            FormatChip(entry.name, false) { onApplyStyle(entry) }
        }
    }
}
