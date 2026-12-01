package com.tosin.docprocessor.ui.components

import androidx.compose.runtime.Composable
import com.tosin.docprocessor.domain.export.pdf.PdfExportOptions
import com.tosin.docprocessor.domain.print.PrintSettings

/**
 * Print settings sheet (WF-S10): paper size, orientation, margins, scaling
 * and page range. Copies/duplex are shown as system-managed because Android's
 * print framework does not let apps control them.
 *
 * The sheet body lives in [PrintSettingsSheetContent]; this facade keeps the
 * public entry point at its original name.
 */
@Composable
fun PrintSettingsSheet(
    settings: PrintSettings,
    onSettingsChange: (PrintSettings) -> Unit,
    onPrint: () -> Unit,
    onDismiss: () -> Unit
) {
    PrintSettingsSheetContent(settings, onSettingsChange, onPrint, onDismiss)
}

/**
 * PDF export options sheet (WF-S11/S12/S14): page size, orientation,
 * margins, headers/footers, image quality, page range and archival mode.
 *
 * The sheet body lives in [PdfExportOptionsSheetContent].
 */
@Composable
fun PdfExportOptionsSheet(
    options: PdfExportOptions,
    onOptionsChange: (PdfExportOptions) -> Unit,
    onExport: () -> Unit,
    onDismiss: () -> Unit
) {
    PdfExportOptionsSheetContent(options, onOptionsChange, onExport, onDismiss)
}
