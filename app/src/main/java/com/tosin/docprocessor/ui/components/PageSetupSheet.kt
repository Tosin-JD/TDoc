package com.tosin.docprocessor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.editor.SectionEditPolicy

/**
 * Page setup sheet (WF-J7/J9/J10/J15/J17/J18): paper size, orientation,
 * margins/gutter, header/footer distances, columns, vertical alignment,
 * section variants, page numbering, line numbering and print scale.
 * All edits apply to every section in one undo step via [onApply].
 */
@Composable
fun PageSetupSheet(
    properties: SectionProperties,
    printScalePercent: Int?,
    onApply: ((SectionProperties) -> SectionProperties) -> Unit,
    onPrintScale: (Int?) -> Unit,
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
                "Page setup", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            // --- Paper size + orientation (WF-J7/J17) ---
            SheetSectionLabel("Paper size")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionEditPolicy.PaperPreset.entries.forEach { preset ->
                    val selected = properties.pageWidth == preset.widthTwips &&
                            properties.pageHeight == preset.heightTwips
                    SheetChoiceButton(
                        label = preset.label,
                        selected = selected,
                        onClick = {
                            onApply(
                                SectionEditPolicy.withPaperSize(
                                    preset, null, null,
                                    properties.orientation == "landscape"
                                )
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
                    selected = properties.orientation != "landscape",
                    onClick = { onApply(SectionEditPolicy.withOrientation(false)) }
                )
                SheetChoiceButton(
                    label = "Landscape",
                    selected = properties.orientation == "landscape",
                    onClick = { onApply(SectionEditPolicy.withOrientation(true)) }
                )
            }

            // --- Margins in mm (WF-J7/J15) ---
            SheetSectionLabel("Margins (mm)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MmField("Top", properties.margins.top, Modifier.weight(1f)) {
                    onApply(SectionEditPolicy.withMargins(top = it, right = null, bottom = null, left = null))
                }
                MmField("Bottom", properties.margins.bottom, Modifier.weight(1f)) {
                    onApply(SectionEditPolicy.withMargins(top = null, right = null, bottom = it, left = null))
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                MmField("Left", properties.margins.left, Modifier.weight(1f)) {
                    onApply(SectionEditPolicy.withMargins(top = null, right = null, bottom = null, left = it))
                }
                MmField("Right", properties.margins.right, Modifier.weight(1f)) {
                    onApply(SectionEditPolicy.withMargins(top = null, right = it, bottom = null, left = null))
                }
                MmField("Gutter", properties.gutter, Modifier.weight(1f)) {
                    onApply(
                        SectionEditPolicy.withMargins(
                            top = null,
                            right = null,
                            bottom = null,
                            left = null,
                            gutter = it
                        )
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                MmField("Header", properties.headerEdge, Modifier.weight(1f)) {
                    onApply(
                        SectionEditPolicy.withMargins(
                            top = null,
                            right = null,
                            bottom = null,
                            left = null,
                            header = it
                        )
                    )
                }
                MmField("Footer", properties.footerEdge, Modifier.weight(1f)) {
                    onApply(
                        SectionEditPolicy.withMargins(
                            top = null,
                            right = null,
                            bottom = null,
                            left = null,
                            footer = it
                        )
                    )
                }
            }

            // --- Columns (WF-J8) ---
            SheetSectionLabel("Columns")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3).forEach { count ->
                    SheetChoiceButton(
                        label = if (count == 1) "1" else "$count",
                        selected = (properties.columnCount ?: 1) == count,
                        onClick = { onApply(SectionEditPolicy.withColumns(if (count == 1) null else count)) }
                    )
                }
            }

            PageSetupAdvancedSection(properties, printScalePercent, onApply, onPrintScale)

            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Done")
            }
        }
    }
}
