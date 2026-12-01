package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.ParagraphFormatState
import com.tosin.docprocessor.domain.formatting.CharacterValue
import com.tosin.docprocessor.domain.formatting.ParagraphFormat
import com.tosin.docprocessor.domain.formatting.ParagraphFormatUnits

/** Indentation steppers for the four indent values. */
@Composable
internal fun IndentationSection(
    state: ParagraphFormatState,
    onApplyFormat: (ParagraphFormat) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StepperRow(
            "Left",
            state.indentLeftTwips,
            ParagraphFormatUnits.twipsToInches(state.indentLeftTwips ?: 0)
        ) { delta ->
            onApplyFormat(
                ParagraphFormat(
                    indentLeft = CharacterValue.Set(
                        ((state.indentLeftTwips ?: 0) + delta).coerceAtLeast(0)
                    )
                )
            )
        }
        StepperRow(
            "Right",
            state.indentRightTwips,
            ParagraphFormatUnits.twipsToInches(state.indentRightTwips ?: 0)
        ) { delta ->
            onApplyFormat(
                ParagraphFormat(
                    indentRight = CharacterValue.Set(
                        ((state.indentRightTwips ?: 0) + delta).coerceAtLeast(0)
                    )
                )
            )
        }
        StepperRow(
            "First line",
            state.indentFirstLineTwips,
            ParagraphFormatUnits.twipsToInches(state.indentFirstLineTwips ?: 0)
        ) { delta ->
            onApplyFormat(
                ParagraphFormat(
                    indentFirstLine = CharacterValue.Set(
                        ((state.indentFirstLineTwips ?: 0) + delta)
                    )
                )
            )
        }
        StepperRow(
            "Hanging",
            state.indentHangingTwips,
            ParagraphFormatUnits.twipsToInches(state.indentHangingTwips ?: 0)
        ) { delta ->
            onApplyFormat(
                ParagraphFormat(
                    indentHanging = CharacterValue.Set(
                        ((state.indentHangingTwips ?: 0) + delta)
                    )
                )
            )
        }
    }
}

@Composable
private fun StepperRow(label: String, twips: Int?, inches: Double, onStep: (Int) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Text(if (twips == null) "Mixed" else "%.2fin".format(inches))
        TextButton(onClick = { onStep(-ParagraphFormatUnits.INDENT_STEP_TWIPS) }) { Text("−") }
        TextButton(onClick = { onStep(ParagraphFormatUnits.INDENT_STEP_TWIPS) }) { Text("+") }
    }
}

/** Space-before/after steppers and shared spacing presets. */
@Composable
internal fun SpacingSection(
    state: ParagraphFormatState,
    onApplyFormat: (ParagraphFormat) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StepperRow(
            "Before",
            state.spaceBeforeTwips,
            ParagraphFormatUnits.twipsToInches(state.spaceBeforeTwips ?: 0)
        ) { delta ->
            onApplyFormat(
                ParagraphFormat(
                    spaceBefore = CharacterValue.Set(
                        ((state.spaceBeforeTwips ?: 0) + delta).coerceAtLeast(0)
                    )
                )
            )
        }
        StepperRow(
            "After",
            state.spaceAfterTwips,
            ParagraphFormatUnits.twipsToInches(state.spaceAfterTwips ?: 0)
        ) { delta ->
            onApplyFormat(
                ParagraphFormat(
                    spaceAfter = CharacterValue.Set(
                        ((state.spaceAfterTwips ?: 0) + delta).coerceAtLeast(0)
                    )
                )
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ParagraphFormatUnits.SPACE_STEPS_TWIPS) { twips ->
                FormatChip(
                    if (twips == 0) "0" else "%.2fin".format(ParagraphFormatUnits.twipsToInches(twips)),
                    state.spaceBeforeTwips == twips || state.spaceAfterTwips == twips
                ) {
                    onApplyFormat(
                        ParagraphFormat(
                            spaceBefore = CharacterValue.Set(twips),
                            spaceAfter = CharacterValue.Set(twips)
                        )
                    )
                }
            }
        }
    }
}

/** Line-spacing presets. */
@Composable
internal fun LineSpacingSection(
    state: ParagraphFormatState,
    onApplyFormat: (ParagraphFormat) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(ParagraphFormatUnits.LINE_SPACING_PRESETS) { preset ->
            FormatChip(
                preset.label,
                state.lineSpacingLine == preset.line && state.lineSpacingRule == preset.rule
            ) {
                onApplyFormat(
                    ParagraphFormat(
                        lineSpacing = CharacterValue.Set(preset.line),
                        lineSpacingRule = CharacterValue.Set(preset.rule)
                    )
                )
            }
        }
    }
}
