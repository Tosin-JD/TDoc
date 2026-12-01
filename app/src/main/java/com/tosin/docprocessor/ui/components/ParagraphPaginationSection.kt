package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.FormatTriState
import com.tosin.docprocessor.domain.editor.ParagraphFormatState
import com.tosin.docprocessor.domain.formatting.BidiPolicy
import com.tosin.docprocessor.domain.formatting.CharacterValue
import com.tosin.docprocessor.domain.formatting.ParagraphFormat

private fun triActive(state: FormatTriState?): Boolean =
    state == FormatTriState.ON || state == FormatTriState.MIXED

private fun triValue(state: FormatTriState?): Boolean = state != FormatTriState.OFF

/** Keep-with-next, widow/orphan and page-break toggles. */
@Composable
internal fun PaginationSection(
    state: ParagraphFormatState,
    onApplyFormat: (ParagraphFormat) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ToggleRow("Keep with next", triActive(state.keepNext)) {
            onApplyFormat(
                ParagraphFormat(keepNext = CharacterValue.Set(triValue(state.keepNext)))
            )
        }
        ToggleRow("Keep lines together", triActive(state.keepLines)) {
            onApplyFormat(
                ParagraphFormat(keepLines = CharacterValue.Set(triValue(state.keepLines)))
            )
        }
        ToggleRow("Page break before", triActive(state.pageBreakBefore)) {
            onApplyFormat(
                ParagraphFormat(pageBreakBefore = CharacterValue.Set(triValue(state.pageBreakBefore)))
            )
        }
        ToggleRow("Widow/orphan control", triActive(state.widowControl)) {
            onApplyFormat(
                ParagraphFormat(widowControl = CharacterValue.Set(triValue(state.widowControl)))
            )
        }
        ToggleRow("Contextual spacing", triActive(state.contextualSpacing)) {
            onApplyFormat(
                ParagraphFormat(contextualSpacing = CharacterValue.Set(triValue(state.contextualSpacing)))
            )
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = { onChange() })
    }
}

/** Text-direction presets (LTR, RTL, Auto). */
@Composable
internal fun DirectionSection(
    state: ParagraphFormatState,
    onApplyFormat: (ParagraphFormat) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FormatChip("LTR", state.directionValue == BidiPolicy.TextDirection.LTR) {
                onApplyFormat(
                    ParagraphFormat(direction = CharacterValue.Set(BidiPolicy.TextDirection.LTR))
                )
            }
        }
        item {
            FormatChip("RTL", state.directionValue == BidiPolicy.TextDirection.RTL) {
                onApplyFormat(
                    ParagraphFormat(direction = CharacterValue.Set(BidiPolicy.TextDirection.RTL))
                )
            }
        }
        item {
            FormatChip(
                "Auto",
                state.directionValue == BidiPolicy.TextDirection.AUTO || state.directionValue == null
            ) {
                onApplyFormat(
                    ParagraphFormat(direction = CharacterValue.Set(BidiPolicy.TextDirection.AUTO))
                )
            }
        }
    }
}
