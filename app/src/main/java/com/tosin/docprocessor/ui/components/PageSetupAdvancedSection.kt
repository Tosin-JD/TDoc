package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.editor.SectionEditPolicy

/**
 * Advanced page setup (WF-J10/J11/J13/J16/J18): vertical alignment, section
 * variants, page/line numbering and print scale. Every edit is reported
 * through [onApply] so the host can apply it in a single undo step.
 */
@Composable
internal fun PageSetupAdvancedSection(
    properties: SectionProperties,
    printScalePercent: Int?,
    onApply: ((SectionProperties) -> SectionProperties) -> Unit,
    onPrintScale: (Int?) -> Unit
) {
    // --- Vertical alignment (WF-J11) ---
    SheetSectionLabel("Vertical alignment")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("top" to "Top", "center" to "Center", "both" to "Justify").forEach { (value, label) ->
            SheetChoiceButton(
                label = label,
                selected = (properties.verticalAlign ?: "top") == value,
                onClick = { onApply(SectionEditPolicy.withVerticalAlign(value)) }
            )
        }
    }

    // --- Section variants + numbering (WF-J10/J18) ---
    SheetSectionLabel("Headers & footers")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetChoiceButton(
            label = "Different first page",
            selected = properties.hasDifferentFirstPage,
            onClick = {
                onApply(
                    SectionEditPolicy.withSectionFlags(
                        !properties.hasDifferentFirstPage, null
                    )
                )
            }
        )
        SheetChoiceButton(
            label = "Odd & even",
            selected = properties.hasDifferentEvenOdd,
            onClick = {
                onApply(
                    SectionEditPolicy.withSectionFlags(
                        null, !properties.hasDifferentEvenOdd
                    )
                )
            }
        )
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 8.dp)
    ) {
        IntField(
            "Page number start", properties.pageNumberStart,
            Modifier.weight(1f)
        ) {
            onApply(SectionEditPolicy.withPageNumberStart(it))
        }
    }

    // --- Line numbering (WF-J13) ---
    SheetSectionLabel("Line numbering")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IntField(
            "Every N lines", properties.lineNumberingCountBy,
            Modifier.weight(1f)
        ) { value ->
            onApply(
                SectionEditPolicy.withLineNumbering(
                    countBy = value, start = null, distanceTwips = null, restart = null
                )
            )
        }
        IntField(
            "Start at", properties.lineNumberingStart,
            Modifier.weight(1f)
        ) { value ->
            onApply(
                SectionEditPolicy.withLineNumbering(
                    countBy = null, start = value, distanceTwips = null, restart = null
                )
            )
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 8.dp)
    ) {
        listOf(
            "continuous" to "Continuous", "newPage" to "Each page",
            "newSection" to "Each section"
        ).forEach { (value, label) ->
            SheetChoiceButton(
                label = label,
                selected = (properties.lineNumberingRestart ?: "continuous") == value,
                onClick = {
                    onApply(
                        SectionEditPolicy.withLineNumbering(
                            countBy = null, start = null, distanceTwips = null, restart = value
                        )
                    )
                }
            )
        }
    }

    // --- Print scale (WF-J16) ---
    SheetSectionLabel("Print scale")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(null to "100%", 75 to "75%", 50 to "50%", 125 to "125%", 150 to "150%")
            .forEach { (value, label) ->
                SheetChoiceButton(
                    label = label,
                    selected = printScalePercent == value,
                    onClick = { onPrintScale(value) }
                )
            }
    }
}
