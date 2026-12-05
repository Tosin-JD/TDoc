package com.tosin.docprocessor.ui.editor.layouts

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import com.tosin.docprocessor.domain.typography.TypographyMode
import com.tosin.docprocessor.ui.components.DocumentTable
import com.tosin.docprocessor.ui.components.table.model.TableCellUi
import com.tosin.docprocessor.ui.components.table.model.TableRowUi
import com.tosin.docprocessor.ui.components.table.model.TableUiModel
import com.tosin.docprocessor.ui.editor.selection.LocalSelectionSurfaceRegistry
import com.tosin.docprocessor.ui.editor.selection.SelectionSurfaceRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * TODO10E E.4 — table-cell selection-surface geometry (TODO10D D.2 follow-up).
 *
 * Painted cell text registers a [SelectionSurfaceRegistry] record whose
 * [Record.bounds] is the text's own bounds (already inside cell padding) and
 * whose layout origin must coincide with that bounds' top-left. This test
 * mounts a real [DocumentTable] with a live registry and asserts every cell
 * record's `TextLayoutResult` fits inside its registered bounds — the
 * rect-vs-glyph consistency check deferred from §14.
 */
class TableCellGeometryTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun model(): TableUiModel = TableUiModel(
        columnCount = 2,
        rows = listOf(
            TableRowUi(
                isHeader = false,
                cells = listOf(
                    TableCellUi("Alpha cell text", isCellEditable = true),
                    TableCellUi("Beta cell text that is a bit longer", isCellEditable = true)
                )
            ),
            TableRowUi(
                isHeader = false,
                cells = listOf(
                    TableCellUi("Gamma", isCellEditable = true),
                    TableCellUi("Delta cell text", isCellEditable = true)
                )
            )
        ),
        columnWeights = listOf(1f, 1f)
    )

    @Test
    fun cellTextSurfacesRegisterWithLayoutInsideBounds() {
        val registry = SelectionSurfaceRegistry()
        val tableId = "table-1"

        composeTestRule.setContent {
            CompositionLocalProvider(LocalSelectionSurfaceRegistry provides registry) {
                DocumentTable(
                    model = model(),
                    isEditable = true,
                    onCellEdit = { _, _, _ -> },
                    tableId = tableId,
                    elementIndex = 0,
                    typographyMode = TypographyMode.MOBILE_REFLOW
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            registry.surfacesInDocumentOrder().count { it.cell != null } == 4
        }

        val cellRecords = registry.surfacesInDocumentOrder().filter { it.cell != null }
        assertEquals(4, cellRecords.size)

        cellRecords.forEach { record ->
            val cell = record.cell!!
            assertEquals(tableId, cell.tableId)
            assertTrue(
                "unexpected surface key ${record.surfaceKey}",
                record.surfaceKey == "cell:$tableId:${cell.row}:${cell.column}"
            )
            assertNotNull("cell ${record.surfaceKey} has no layout", record.layout)
            val layout = record.layout!!
            val b = record.bounds
            val eps = 0.5f
            assertTrue(
                "layout left ${record.layoutLeft} outside bounds ${b.left} for ${record.surfaceKey}",
                record.layoutLeft >= b.left - eps
            )
            assertTrue(
                "layout top ${record.layoutTop} outside bounds ${b.top} for ${record.surfaceKey}",
                record.layoutTop >= b.top - eps
            )
            assertTrue(
                "layout right ${record.layoutLeft + layout.size.width} exceeds " +
                        "bounds ${b.right} for ${record.surfaceKey}",
                record.layoutLeft + layout.size.width <= b.right + eps
            )
            assertTrue(
                "layout bottom ${record.layoutTop + layout.size.height} exceeds " +
                        "bounds ${b.bottom} for ${record.surfaceKey}",
                record.layoutTop + layout.size.height <= b.bottom + eps
            )
            // The D.2 padding concern: text must not start at the cell's
            // outer edge — the registered bounds ARE the inner text bounds,
            // so the layout origin equals the bounds origin exactly.
            assertEquals(b.left, record.layoutLeft, eps)
            assertEquals(b.top, record.layoutTop, eps)
        }
    }
}
