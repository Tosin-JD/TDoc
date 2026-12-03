package com.tosin.docprocessor.domain.editor

/**
 * Pure accessibility text for the native editing surface and document tables
 * (P5-T08).
 *
 * Keeping wording here makes TalkBack output deterministic and unit-testable
 * without an Android device; the view/composable layers only supply geometry
 * and selection state.
 */
object DocumentAccessibilityPolicy {

    const val EDITING_HINT: String =
        "Document text editor. Use arrow keys to move the caret, shift with arrows to select, " +
            "and press Enter to start a new paragraph."

    const val TABLE_HINT: String =
        "Document table. Move between cells with the arrow keys or Tab."

    /** Root node label for a document surface holding [blockCount] blocks. */
    fun documentDescription(blockCount: Int): String =
        "Document. ${blockCount.coerceAtLeast(0)} blocks. $EDITING_HINT"

    /** Label for a non-table block (paragraph, heading, object). */
    fun blockDescription(text: String, blockIndex: Int, blockCount: Int): String {
        val body = text.ifBlank { "Empty block" }
        return "$body Block ${blockIndex + 1} of ${blockCount.coerceAtLeast(1)}."
    }

    fun surfaceDescription(
        text: String,
        selectionStart: Int,
        selectionEnd: Int
    ): String {
        val start = selectionStart.coerceAtLeast(0)
        val end = selectionEnd.coerceAtLeast(0)
        val body = text.ifBlank { "Empty paragraph" }
        val selection = when {
            start == end -> "Caret at character ${start.coerceAtMost(text.length)} of ${text.length}."
            else -> {
                val from = minOf(start, end).coerceAtMost(text.length)
                val to = maxOf(start, end).coerceAtMost(text.length)
                "Selected characters $from to $to of ${text.length}."
            }
        }
        return "$body $selection $EDITING_HINT"
    }

    fun tableCellDescription(
        row: Int,
        column: Int,
        text: String,
        rowSpan: Int = 1,
        columnSpan: Int = 1
    ): String {
        val position = buildString {
            append("Row ${row + 1}, column ${column + 1}")
            if (rowSpan > 1) append(", spans $rowSpan rows")
            if (columnSpan > 1) append(", spans $columnSpan columns")
        }
        val body = text.ifBlank { "Empty cell" }
        return "$position: $body"
    }

    fun tableDescription(rowCount: Int, columnCount: Int): String {
        val rows = rowCount.coerceAtLeast(0)
        val columns = columnCount.coerceAtLeast(0)
        return "$TABLE_HINT $rows rows, $columns columns."
    }
}
