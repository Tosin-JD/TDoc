package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Serializes a [DocumentSelection] into clipboard payloads (WF-C14).
 *
 * Produces three representations:
 *  - [ClipboardPayload.plainText]: blocks joined by a single `\n`
 *    (Word-compatible paragraph separator on the plain-text clipboard).
 *  - [ClipboardPayload.html]: one `<p>`/`<hN>` per block with inline styles.
 *  - [ClipboardPayload.blocks]: per-element styled slices so a TDoc-native
 *    paste (WF-C16) can restore exact `TextSpan` formatting.
 *
 * Non-text elements inside a multi-block selection contribute their
 * placeholder text ([Image.altText], table cell text) — see
 * [placeholderTextFor]; structural metadata elements are never selected.
 */
object SelectionSerializer {

    /** Rich cell slice inside a serialized table block. */
    data class TableCell(
        val paragraphs: List<List<TextSpan>> = emptyList(),
        val text: String = ""
    )

    /** Styled slice of one element covered by the selection. */
    data class Block(
        val elementId: String,
        val kind: DocumentSelection.Kind,
        /** Styled spans for paragraphs; null for plain-text blocks. */
        val spans: List<TextSpan>?,
        /** Plain text for non-span blocks (headings). */
        val text: String,
        /** Heading level for `<hN>` emission; 0 → `<p>`. */
        val headingLevel: Int = 0,
        /** Rich table rows/cells when [kind] is [DocumentSelection.Kind.TABLE]. */
        val tableRows: List<List<TableCell>>? = null
    ) {
        val plainText: String get() = spans?.let(TextSpanPolicy::text) ?: text
    }

    data class ClipboardPayload(
        val plainText: String,
        val html: String,
        val blocks: List<Block>
    )

    /**
     * Serializes [selection] against [elements]. Returns null for null or
     * fully-collapsed selections. Parts are emitted in document order.
     */
    fun serialize(
        elements: List<DocumentElement>,
        selection: DocumentSelection?
    ): ClipboardPayload? {
        if (selection == null || selection.collapsed) return null
        val slices = CrossSelectionPolicy.slices(selection.normalized())
        if (slices.isEmpty()) return null
        val order = elements.withIndex().associate { it.value.id to it.index }
        val blocks = slices.entries
            .sortedBy { order[it.key] ?: Int.MAX_VALUE }
            .mapNotNull { (elementId, range) -> blockFor(elements, elementId, range) }
            .toMutableList()

        // Non-text elements lying inside the selected index span contribute
        // placeholder blocks (WF-C13 copy semantics).
        val partIndexes = slices.keys.mapNotNull { id -> order[id] }
        if (partIndexes.isNotEmpty()) {
            val lo = partIndexes.min()
            val hi = partIndexes.max()
            elements.forEachIndexed { index, element ->
                if (index !in (lo + 1) until hi) return@forEachIndexed
                if (slices.containsKey(element.id)) return@forEachIndexed
                val placeholder = placeholderTextFor(element) ?: return@forEachIndexed
                blocks += Block(
                    elementId = element.id,
                    kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                    spans = listOf(TextSpan(placeholder)),
                    text = ""
                )
            }
            blocks.sortBy { order[it.elementId] ?: Int.MAX_VALUE }
        }
        if (blocks.isEmpty()) return null

        val plainText = blocks.joinToString("\n") { it.plainText }
        val body = blocks.joinToString("") { block ->
            if (block.tableRows != null) {
                tableToHtml(block.tableRows)
            } else {
                val inner = block.spans?.let(HtmlSpanSerializer::spansToHtml)
                    ?: HtmlSpanSerializer.escape(block.text)
                HtmlSpanSerializer.blockToHtml(inner, block.headingLevel)
            }
        }
        val html = "<!DOCTYPE html><html><head><meta charset=\"utf-8\"></head><body>$body</body></html>"
        return ClipboardPayload(plainText = plainText, html = html, blocks = blocks)
    }

    private fun blockFor(
        elements: List<DocumentElement>,
        elementId: String,
        range: DocumentSelection.Range
    ): Block? {
        val element = elements.firstOrNull { it.id == elementId } ?: return null
        return when (element) {
            is DocumentElement.Paragraph -> {
                val spans = sliceSpans(element.spans, range.min, range.max)
                if (TextSpanPolicy.text(spans).isEmpty() && range.min == range.max) {
                    return null
                }
                Block(
                    elementId = element.id,
                    kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                    spans = spans,
                    text = ""
                )
            }

            is DocumentElement.SectionHeader -> {
                val length = element.text.length
                val from = range.min.coerceIn(0, length)
                val to = range.max.coerceIn(from, length)
                Block(
                    elementId = element.id,
                    kind = DocumentSelection.Kind.HEADING_TEXT,
                    spans = if (element.spans.isEmpty()) {
                        null
                    } else {
                        sliceSpans(element.spans, from, to)
                    },
                    text = element.text.substring(from, to),
                    headingLevel = element.level
                )
            }

            is DocumentElement.Table -> {
                val tableText = element.rows.joinToString("\n") { row ->
                    row.joinToString("\t")
                }
                val tableRows = if (element.richRows.isNotEmpty()) {
                    element.richRows.map { row ->
                        row.map { cell ->
                            val paragraphs = listOf(cell.spans)
                            val cellText = TextSpanPolicy.text(cell.spans)
                            TableCell(paragraphs = paragraphs, text = cellText)
                        }
                    }
                } else {
                    element.rows.map { row ->
                        row.map { cellText ->
                            TableCell(
                                paragraphs = listOf(listOf(TextSpan(cellText))),
                                text = cellText
                            )
                        }
                    }
                }
                Block(
                    elementId = element.id,
                    kind = DocumentSelection.Kind.TABLE,
                    spans = null,
                    text = tableText,
                    tableRows = tableRows
                )
            }

            is DocumentElement.Image,
            is DocumentElement.Drawing,
            is DocumentElement.EmbeddedObject -> {
                val placeholder = placeholderTextFor(element) ?: return null
                Block(
                    elementId = element.id,
                    kind = DocumentSelection.Kind.OBJECT,
                    spans = null,
                    text = placeholder
                )
            }

            else -> {
                // Non-text elements reached via multi-block selections
                // contribute a placeholder line.
                val placeholder = placeholderTextFor(element) ?: return null
                Block(
                    elementId = element.id,
                    kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                    spans = listOf(TextSpan(placeholder)),
                    text = ""
                )
            }
        }
    }

    private fun tableToHtml(rows: List<List<TableCell>>): String {
        val rowsHtml = rows.joinToString("") { row ->
            val cellsHtml = row.joinToString("") { cell ->
                val inner = if (cell.paragraphs.isNotEmpty()) {
                    cell.paragraphs.joinToString("") { spans ->
                        HtmlSpanSerializer.blockToHtml(HtmlSpanSerializer.spansToHtml(spans), 0)
                    }
                } else {
                    HtmlSpanSerializer.escape(cell.text)
                }
                "<td>$inner</td>"
            }
            "<tr>$cellsHtml</tr>"
        }
        return "<table><tbody>$rowsHtml</tbody></table>"
    }

    /** Extracts spans covering [start, end) content offsets. */
    private fun sliceSpans(
        spans: List<TextSpan>,
        start: Int,
        end: Int
    ): List<TextSpan> {
        val (_, afterStart) = TextSpanPolicy.splitSpans(spans, start)
        val (slice, _) = TextSpanPolicy.splitSpans(afterStart, (end - start).coerceAtLeast(0))
        return slice
    }

    /** Best-effort text for non-text elements inside a selection. */
    private fun placeholderTextFor(element: DocumentElement): String? = when (element) {
        is DocumentElement.Image -> element.altText?.takeIf { it.isNotBlank() }
            ?: element.caption?.takeIf { it.isNotBlank() }
            ?: "[Image]"

        is DocumentElement.Table -> element.rows.joinToString("\n") { row ->
            row.joinToString("\t")
        }.ifBlank { "[Table]" }

        is DocumentElement.Drawing -> "[Drawing]"
        is DocumentElement.EmbeddedObject -> "[Object]"
        else -> null
    }
}
