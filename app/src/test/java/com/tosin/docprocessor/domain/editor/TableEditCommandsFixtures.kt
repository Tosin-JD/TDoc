package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.rendering.table.TablePresentation

/** Shared element builders for the table edit-command suites. */
internal fun tableTestParagraph(text: String) =
    DocumentElement.Paragraph(spans = listOf(TextSpan(text)))

internal fun tableTestCell(text: String) =
    RichTableCell(spans = listOf(TextSpan(text)))

internal fun tableTestElement(
    rows: List<List<String>>,
    richRows: List<List<RichTableCell>> = emptyList()
) = DocumentElement.Table(rows = rows, richRows = richRows)

internal fun tableTestElements(table: DocumentElement.Table) =
    listOf<DocumentElement>(tableTestParagraph("before"), table, tableTestParagraph("after"))

internal fun tableTestWithPresentation(): DocumentElement.Table {
    val table = tableTestElement(listOf(listOf("a")))
    val presentation = TablePresentation(
        columnCount = 1,
        widthPoints = null,
        alignment = null,
        shading = null,
        borders = CellBorders(),
        insideBorders = null,
        cellMargins = null,
        gridColumnWidthsPt = emptyList(),
        caption = null,
        description = null,
        rows = emptyList()
    )
    return table.copy(presentation = presentation)
}
