package com.tosin.docprocessor.ui.components.table

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TableColumnSizerTest {

    @Test
    fun `3-column table with narrow first column fits 390dp phone viewport without clipping`() {
        val config = TableLayoutConfig.Default.copy(minColumnWidthDp = 44f)
        val result = TableColumnSizer.compute(
            columnWeights = listOf(1f, 1f, 1f),
            availableWidthDp = 390f,
            config = config,
            preferredWidthsDp = listOf(40f, 240f, 120f)
        )

        assertFalse(result.requiresScroll)
        assertEquals(390f, result.totalWidthDp, 0.5f)
        assertTrue(result.columnWidthsDp[0] >= 44f)
        assertEquals(390f, result.columnWidthsDp.sum(), 0.5f)
    }
}
