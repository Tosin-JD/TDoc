package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.CharacterFormatState
import com.tosin.docprocessor.domain.formatting.CharacterFormat
import com.tosin.docprocessor.domain.formatting.CharacterValue

private val TEXT_COLORS = listOf(
    "#000000", "#333333", "#666666", "#999999", "#CC0000", "#CC6600",
    "#336600", "#0066CC", "#663399", "#FFFFFF"
)

private val HIGHLIGHTS = listOf(
    "#FFFF00", "#00FF00", "#00FFFF", "#FF00FF", "#FF0000", "#0000FF",
    "#008000", "#800080", "#808080", "#C0C0C0"
)

/** Text-colour swatches plus the "Auto" reset. */
@Composable
internal fun ColorSection(
    format: CharacterFormatState?,
    onApplyFormat: (CharacterFormat) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            FormatChip("Auto", format?.color == null) {
                onApplyFormat(CharacterFormat(color = CharacterValue.Reset))
            }
        }
        items(TEXT_COLORS) { hex ->
            val active = format?.color?.equals(hex, ignoreCase = true) == true ||
                    format?.color?.equals(hex.removePrefix("#"), ignoreCase = true) == true
            Swatch(hex, active) {
                onApplyFormat(CharacterFormat(color = CharacterValue.Set(hex)))
            }
        }
    }
}

/** Highlight-colour swatches plus the "None" reset. */
@Composable
internal fun HighlightSection(
    format: CharacterFormatState?,
    onApplyFormat: (CharacterFormat) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            FormatChip("None", format?.highlightColor == null) {
                onApplyFormat(CharacterFormat(highlightColor = CharacterValue.Reset))
            }
        }
        items(HIGHLIGHTS) { hex ->
            val active = format?.highlightColor?.equals(hex, ignoreCase = true) == true
            Swatch(hex, active) {
                onApplyFormat(CharacterFormat(highlightColor = CharacterValue.Set(hex)))
            }
        }
    }
}

@Composable
private fun Swatch(hex: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(android.graphics.Color.parseColor(hex)),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) MaterialTheme.colorScheme.primary else Color.LightGray
        ),
        modifier = Modifier
            .width(36.dp)
            .height(36.dp)
            .clickable(onClick = onClick)
    ) {}
}
