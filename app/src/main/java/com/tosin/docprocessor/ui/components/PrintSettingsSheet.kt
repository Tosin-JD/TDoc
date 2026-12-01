package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.print.MarginMode
import com.tosin.docprocessor.domain.print.PaperSizePresets
import com.tosin.docprocessor.domain.print.PrintMarginValues
import com.tosin.docprocessor.domain.print.PrintOrientation
import com.tosin.docprocessor.domain.print.PrintSettings
import com.tosin.docprocessor.domain.print.PrintSettingsResolver

/**
 * Body of [PrintSettingsSheet]: paper size, orientation, margins, scaling and
 * page range. Copies/duplex are shown as system-managed because Android's
 * print framework does not let apps control them.
 */
@Composable
internal fun PrintSettingsSheetContent(
    settings: PrintSettings,
    onSettingsChange: (PrintSettings) -> Unit,
    onPrint: () -> Unit,
    onDismiss: () -> Unit
) {
    FormatSheetHost(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp)
        ) {
            Text(
                "Print settings", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            SheetSectionLabel("Paper size")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaperSizePresets.ALL.forEach { preset ->
                    SheetChoiceButton(
                        label = preset.label,
                        selected = settings.paperSize.id == preset.id,
                        onClick = { onSettingsChange(settings.copy(paperSize = preset)) }
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                SheetChoiceButton(
                    label = "Portrait",
                    selected = settings.orientation != PrintOrientation.LANDSCAPE,
                    onClick = {
                        onSettingsChange(settings.copy(orientation = PrintOrientation.PORTRAIT))
                    }
                )
                SheetChoiceButton(
                    label = "Landscape",
                    selected = settings.orientation == PrintOrientation.LANDSCAPE,
                    onClick = {
                        onSettingsChange(settings.copy(orientation = PrintOrientation.LANDSCAPE))
                    }
                )
            }

            SheetSectionLabel("Margins")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetChoiceButton(
                    label = "Document",
                    selected = settings.marginMode == MarginMode.DOCUMENT_DEFAULTS,
                    onClick = {
                        onSettingsChange(settings.copy(marginMode = MarginMode.DOCUMENT_DEFAULTS))
                    }
                )
                SheetChoiceButton(
                    label = "None",
                    selected = settings.marginMode == MarginMode.NONE,
                    onClick = { onSettingsChange(settings.copy(marginMode = MarginMode.NONE)) }
                )
                SheetChoiceButton(
                    label = "Custom",
                    selected = settings.marginMode == MarginMode.CUSTOM,
                    onClick = { onSettingsChange(settings.copy(marginMode = MarginMode.CUSTOM)) }
                )
            }
            if (settings.marginMode == MarginMode.CUSTOM) {
                PrintMarginFields(settings, onSettingsChange)
            }

            SheetSectionLabel("Scaling")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "100%", 75 to "75%", 50 to "50%", 125 to "125%", 150 to "150%")
                    .forEach { (value, label) ->
                        SheetChoiceButton(
                            label = label,
                            selected = settings.scalePercent == value,
                            onClick = { onSettingsChange(settings.copy(scalePercent = value)) }
                        )
                    }
            }

            SheetSectionLabel("Pages")
            PageRangeField(
                value = settings.pageRange,
                onValueChange = { onSettingsChange(settings.copy(pageRange = it)) }
            )
            Text(
                "Use “all”, “current”, or ranges like 1,3-5.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )

            SheetSectionLabel("Copies & duplex")
            Text(
                "Copies and duplex are managed by the system print dialog — " +
                        "apps cannot set them on Android.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            PrintSettingsResolver.validate(settings).forEach { problem ->
                Text(
                    problem,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 16.dp)
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                TextButton(onClick = onPrint, modifier = Modifier.weight(1f)) {
                    Text("Print")
                }
            }
        }
    }
}

/** Custom top/bottom/left/right margin inputs for the print sheet. */
@Composable
private fun PrintMarginFields(
    settings: PrintSettings,
    onSettingsChange: (PrintSettings) -> Unit
) {
    val m: PrintMarginValues = settings.customMargins
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        MarginPtField("Top", m.topPt, Modifier.weight(1f)) {
            onSettingsChange(settings.copy(customMargins = m.copy(topPt = it)))
        }
        MarginPtField("Bottom", m.bottomPt, Modifier.weight(1f)) {
            onSettingsChange(settings.copy(customMargins = m.copy(bottomPt = it)))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        MarginPtField("Left", m.leftPt, Modifier.weight(1f)) {
            onSettingsChange(settings.copy(customMargins = m.copy(leftPt = it)))
        }
        MarginPtField("Right", m.rightPt, Modifier.weight(1f)) {
            onSettingsChange(settings.copy(customMargins = m.copy(rightPt = it)))
        }
    }
}

/**
 * Stable selection control for sheet choices; replaces experimental chips.
 */
@Composable
internal fun SheetChoiceButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
            else Color.Transparent
        )
    ) {
        Text(label)
    }
}
