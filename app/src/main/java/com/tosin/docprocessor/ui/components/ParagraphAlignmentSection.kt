package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.domain.editor.ParagraphFormatState
import com.tosin.docprocessor.domain.formatting.CharacterValue
import com.tosin.docprocessor.domain.formatting.ParagraphFormat

/** Paragraph alignment presets (WF-E15). */
@Composable
internal fun AlignmentSection(
    state: ParagraphFormatState,
    onApplyFormat: (ParagraphFormat) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FormatChip("Start", state.alignmentValue == ParagraphAlignment.START) {
                onApplyFormat(
                    ParagraphFormat(alignment = CharacterValue.Set(ParagraphAlignment.START))
                )
            }
        }
        item {
            FormatChip("End", state.alignmentValue == ParagraphAlignment.END) {
                onApplyFormat(
                    ParagraphFormat(alignment = CharacterValue.Set(ParagraphAlignment.END))
                )
            }
        }
        item {
            FormatChip("Center", state.alignmentValue == ParagraphAlignment.CENTER) {
                onApplyFormat(
                    ParagraphFormat(alignment = CharacterValue.Set(ParagraphAlignment.CENTER))
                )
            }
        }
        item {
            FormatChip(
                "Justify",
                state.alignmentValue == ParagraphAlignment.JUSTIFIED
            ) {
                onApplyFormat(
                    ParagraphFormat(alignment = CharacterValue.Set(ParagraphAlignment.JUSTIFIED))
                )
            }
        }
        item {
            FormatChip(
                "Dist",
                state.alignmentValue == ParagraphAlignment.DISTRIBUTED
            ) {
                onApplyFormat(
                    ParagraphFormat(alignment = CharacterValue.Set(ParagraphAlignment.DISTRIBUTED))
                )
            }
        }
    }
}
