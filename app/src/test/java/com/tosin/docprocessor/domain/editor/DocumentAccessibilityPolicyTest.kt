package com.tosin.docprocessor.domain.editor

import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentAccessibilityPolicyTest {

    @Test
    fun `surface description includes text caret and editing hint`() {
        val description = DocumentAccessibilityPolicy.surfaceDescription(
            text = "Hello world",
            selectionStart = 5,
            selectionEnd = 5
        )
        assertTrue(description.contains("Hello world"))
        assertTrue(description.contains("Caret at character 5"))
        assertTrue(description.contains(DocumentAccessibilityPolicy.EDITING_HINT))
    }

    @Test
    fun `surface description reports selection range`() {
        val description = DocumentAccessibilityPolicy.surfaceDescription(
            text = "Hello",
            selectionStart = 4,
            selectionEnd = 1
        )
        assertTrue(description.contains("Selected characters 1 to 4"))
    }

    @Test
    fun `empty surface is announced as empty paragraph`() {
        val description = DocumentAccessibilityPolicy.surfaceDescription("", 0, 0)
        assertTrue(description.contains("Empty paragraph"))
    }

    @Test
    fun `table cell description carries one-based row and column`() {
        val description = DocumentAccessibilityPolicy.tableCellDescription(
            row = 1,
            column = 2,
            text = "Quarterly total",
            rowSpan = 2,
            columnSpan = 3
        )
        assertTrue(description.contains("Row 2, column 3"))
        assertTrue(description.contains("spans 2 rows"))
        assertTrue(description.contains("spans 3 columns"))
        assertTrue(description.contains("Quarterly total"))
    }

    @Test
    fun `table description reports dimensions and navigation hint`() {
        val description = DocumentAccessibilityPolicy.tableDescription(4, 3)
        assertTrue(description.contains("4 rows, 3 columns"))
        assertTrue(description.contains(DocumentAccessibilityPolicy.TABLE_HINT))
    }
}
