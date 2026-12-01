package com.tosin.docprocessor.domain.rendering.table

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TableLookFlags
import com.tosin.docprocessor.domain.document.model.style.TableRegion
import com.tosin.docprocessor.domain.document.model.style.TableRegionStyle
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TableCellStyleResolverTest {

    @Test
    fun `applies conditional region text style while keeping direct span formatting`() {
        val cell = BlockNode.TableCell(blocks = emptyList())
        val anchor = TableGridNormalizer.Anchor(cell = cell, row = 0, col = 0, cellIndex = 0, colSpan = 1, rowSpan = 1)
        val grid = arrayOf(arrayOf<TableGridNormalizer.Anchor?>(anchor))
        val table = TableStyle(
            look = TableLookFlags(firstRow = true),
            regions = mapOf(
                TableRegion.FIRST_ROW to TableRegionStyle(
                    runStyle = TextStyle(
                        fontAscii = "Region Font",
                        fontSizePoints = 15.0,
                        color = "112233",
                        bold = true,
                        italic = true
                    )
                )
            )
        )

        val result = TableCellStyleResolver.resolveCell(
            table, anchor, 0, 1, 1, grid,
            listOf(TextSpan(text = "header", isBold = false, color = "AABBCC"))
        )

        assertEquals("Region Font", result.spans.single().fontFamily)
        assertEquals(15f, result.spans.single().fontSize!!, 0f)
        assertEquals("AABBCC", result.spans.single().color)
        assertEquals(true, result.spans.single().isBold)
        assertEquals(true, result.spans.single().isItalic)
    }

    @Test
    fun `applies FIRST_ROW and BAND1_HORIZONTAL only when enabled by TableLookFlags`() {
        val cell = BlockNode.TableCell(blocks = emptyList())
        val anchor0 = TableGridNormalizer.Anchor(cell = cell, row = 0, col = 0, cellIndex = 0, colSpan = 1, rowSpan = 1)
        val anchor2 = TableGridNormalizer.Anchor(cell = cell, row = 2, col = 0, cellIndex = 0, colSpan = 1, rowSpan = 1)
        val grid = arrayOf(
            arrayOf<TableGridNormalizer.Anchor?>(anchor0),
            arrayOf<TableGridNormalizer.Anchor?>(null),
            arrayOf<TableGridNormalizer.Anchor?>(anchor2)
        )
        val regions = mapOf(
            TableRegion.FIRST_ROW to TableRegionStyle(shading = Shading(fill = "4472C4")),
            TableRegion.BAND1_HORIZONTAL to TableRegionStyle(shading = Shading(fill = "D9E2F3"))
        )

        val enabledTable = TableStyle(
            regions = regions,
            look = TableLookFlags(firstRow = true, noHorizontalBanding = false)
        )
        val row0Enabled = TableCellStyleResolver.resolveCell(enabledTable, anchor0, 0, 3, 1, grid, emptyList())
        val row2Enabled = TableCellStyleResolver.resolveCell(enabledTable, anchor2, 2, 3, 1, grid, emptyList())
        assertEquals("4472C4", row0Enabled.shading?.fill)
        assertEquals("D9E2F3", row2Enabled.shading?.fill)

        val disabledTable = TableStyle(
            regions = regions,
            look = TableLookFlags(firstRow = false, noHorizontalBanding = true)
        )
        val row0Disabled = TableCellStyleResolver.resolveCell(disabledTable, anchor0, 0, 3, 1, grid, emptyList())
        val row2Disabled = TableCellStyleResolver.resolveCell(disabledTable, anchor2, 2, 3, 1, grid, emptyList())
        assertNull(row0Disabled.shading)
        assertNull(row2Disabled.shading)
    }
}
