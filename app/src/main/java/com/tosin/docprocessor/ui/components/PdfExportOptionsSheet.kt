package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.export.pdf.PdfArchivalMode
import com.tosin.docprocessor.domain.export.pdf.PdfExportOptions
import com.tosin.docprocessor.domain.export.pdf.PdfExportOptionsResolver
import com.tosin.docprocessor.domain.export.pdf.PdfImageQuality
import com.tosin.docprocessor.domain.print.MarginMode
import com.tosin.docprocessor.domain.print.PaperSizePresets
import com.tosin.docprocessor.domain.print.PrintMarginValues
import com.tosin.docprocessor.domain.print.PrintOrientation

/**
 * Body of [PdfExportOptionsSheet]: page size, orientation, margins,
 * headers/footers, image quality, page range and archival mode.
 */
@Composable
internal fun PdfExportOptionsSheetContent(
    options: PdfExportOptions,
    onOptionsChange: (PdfExportOptions) -> Unit,
    onExport: () -> Unit,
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
                "PDF options", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            SheetSectionLabel("Paper size")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetChoiceButton(
                    label = "Document",
                    selected = options.paperSize == null,
                    onClick = { onOptionsChange(options.copy(paperSize = null, orientation = null)) }
                )
                PaperSizePresets.ALL.forEach { preset ->
                    SheetChoiceButton(
                        label = preset.label,
                        selected = options.paperSize?.id == preset.id,
                        onClick = {
                            onOptionsChange(
                                options.copy(paperSize = preset, orientation = null)
                            )
                        }
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                SheetChoiceButton(
                    label = "Portrait",
                    selected = options.orientation != PrintOrientation.LANDSCAPE,
                    onClick = {
                        onOptionsChange(
                            options.copy(
                                orientation = if (options.paperSize == null) null
                                else PrintOrientation.PORTRAIT
                            )
                        )
                    }
                )
                SheetChoiceButton(
                    label = "Landscape",
                    selected = options.orientation == PrintOrientation.LANDSCAPE,
                    onClick = {
                        onOptionsChange(
                            options.copy(
                                orientation = if (options.paperSize == null) null
                                else PrintOrientation.LANDSCAPE
                            )
                        )
                    }
                )
            }

            SheetSectionLabel("Margins")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetChoiceButton(
                    label = "Document",
                    selected = options.marginMode == MarginMode.DOCUMENT_DEFAULTS,
                    onClick = {
                        onOptionsChange(options.copy(marginMode = MarginMode.DOCUMENT_DEFAULTS))
                    }
                )
                SheetChoiceButton(
                    label = "None",
                    selected = options.marginMode == MarginMode.NONE,
                    onClick = { onOptionsChange(options.copy(marginMode = MarginMode.NONE)) }
                )
                SheetChoiceButton(
                    label = "Custom",
                    selected = options.marginMode == MarginMode.CUSTOM,
                    onClick = { onOptionsChange(options.copy(marginMode = MarginMode.CUSTOM)) }
                )
            }
            if (options.marginMode == MarginMode.CUSTOM) {
                PdfMarginFields(options, onOptionsChange)
            }

            SheetSectionLabel("Content")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Include headers & footers",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = options.includeHeadersFooters,
                    onCheckedChange = {
                        onOptionsChange(options.copy(includeHeadersFooters = it))
                    }
                )
            }

            SheetSectionLabel("Image quality")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PdfImageQuality.entries.forEach { quality ->
                    SheetChoiceButton(
                        label = quality.label,
                        selected = options.imageQuality == quality,
                        onClick = { onOptionsChange(options.copy(imageQuality = quality)) }
                    )
                }
            }

            SheetSectionLabel("Pages")
            PageRangeField(
                value = options.pageRange,
                onValueChange = { onOptionsChange(options.copy(pageRange = it)) }
            )
            Text(
                "Use “all”, “current”, or ranges like 1,3-5.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )

            SheetSectionLabel("Archival")
            PdfArchivalMode.entries.forEach { mode ->
                SheetChoiceButton(
                    label = mode.label,
                    selected = options.archivalMode == mode,
                    onClick = { onOptionsChange(options.copy(archivalMode = mode)) },
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    mode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                )
            }

            PdfExportOptionsResolver.validate(options).forEach { problem ->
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
                TextButton(onClick = onExport, modifier = Modifier.weight(1f)) {
                    Text("Export PDF")
                }
            }
        }
    }
}

/** Custom top/bottom/left/right margin inputs for the PDF sheet. */
@Composable
private fun PdfMarginFields(
    options: PdfExportOptions,
    onOptionsChange: (PdfExportOptions) -> Unit
) {
    val m: PrintMarginValues = options.customMargins
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        MarginPtField("Top", m.topPt, Modifier.weight(1f)) {
            onOptionsChange(options.copy(customMargins = m.copy(topPt = it)))
        }
        MarginPtField("Bottom", m.bottomPt, Modifier.weight(1f)) {
            onOptionsChange(options.copy(customMargins = m.copy(bottomPt = it)))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        MarginPtField("Left", m.leftPt, Modifier.weight(1f)) {
            onOptionsChange(options.copy(customMargins = m.copy(leftPt = it)))
        }
        MarginPtField("Right", m.rightPt, Modifier.weight(1f)) {
            onOptionsChange(options.copy(customMargins = m.copy(rightPt = it)))
        }
    }
}
