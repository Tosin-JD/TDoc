package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Paste planning and insertion (WF-C16/C17/C18).
 *
 * A [PasteBlock] is one normalized clipboard block: [headingLevel] 0 means a
 * paragraph, 1–6 a heading; [spans] carries styled content (null → derive
 * unstyled spans from plain [text]).
 *
 * Insertion semantics (Word-like):
 *  - A single paragraph block splices inline at the caret (no split).
 *  - Multiple blocks split the target at the caret; the first paragraph-like
 *    block merges into the head and the last into the tail, so no empty
 *    paragraph is left behind. Heading blocks always stand alone.
 *  - Pasting into a [DocumentElement.SectionHeader] keeps the head text in
 *    the heading (with its run styles); tail content becomes a normal
 *    paragraph.
 */
object PastePolicy {

    data class PasteBlock(
        val headingLevel: Int = 0,
        val spans: List<TextSpan>? = null,
        val text: String = ""
    ) {
        val isHeading: Boolean get() = headingLevel in 1..6
        val contentSpans: List<TextSpan>
            get() = spans ?: listOf(TextSpan(text))
        val plainText: String get() = TextSpanPolicy.text(contentSpans)
    }

    data class InsertResult(
        val elements: List<DocumentElement>,
        val caretElementId: String,
        val caretOffset: Int,
        val caretKind: DocumentSelection.Kind
    )

    /** Clipboard blocks → normalized paste blocks (drops fully-empty blocks). */
    fun blocksFromClipboard(payload: SelectionSerializer.ClipboardPayload): List<PasteBlock> =
        payload.blocks.mapNotNull { block ->
            if (block.spans == null && block.text.isEmpty()) return@mapNotNull null
            PasteBlock(
                headingLevel = block.headingLevel.coerceIn(0, 6),
                spans = block.spans,
                text = block.text
            )
        }.filter { it.plainText.isNotEmpty() }

    /** Parsed document elements (e.g. HTML clipboard) → paste blocks. */
    fun blocksFromElements(elements: List<DocumentElement>): List<PasteBlock> =
        elements.mapNotNull { element ->
            when (element) {
                is DocumentElement.Paragraph -> PasteBlock(spans = element.spans)

                is DocumentElement.SectionHeader -> PasteBlock(
                    headingLevel = element.level.coerceIn(1, 6),
                    spans = element.spans.ifEmpty { null },
                    text = element.text
                )

                else -> {
                    val placeholder = placeholderTextFor(element) ?: return@mapNotNull null
                    PasteBlock(spans = listOf(TextSpan(placeholder)))
                }
            }
        }.filter { it.plainText.isNotEmpty() }

    /**
     * Inserts [blocks] into [elements] at ([elementId], [caretOffset]).
     * The caller must have already removed any active selection. Returns null
     * when the target is missing or not a text block.
     */
    fun insertBlocks(
        elements: List<DocumentElement>,
        elementId: String,
        caretOffset: Int,
        blocks: List<PasteBlock>
    ): InsertResult? {
        if (blocks.isEmpty()) return null
        val index = elements.indexOfFirst { it.id == elementId }
        if (index < 0) return null
        return when (val element = elements[index]) {
            is DocumentElement.Paragraph -> insertIntoParagraph(
                elements, index, element, caretOffset, blocks
            )

            is DocumentElement.SectionHeader -> insertIntoHeading(
                elements, index, element, caretOffset, blocks
            )

            else -> null
        }
    }

    // -----------------------------------------------------------------------------------------
    // Paragraph target
    // -----------------------------------------------------------------------------------------

    private fun insertIntoParagraph(
        elements: List<DocumentElement>,
        index: Int,
        element: DocumentElement.Paragraph,
        caretOffset: Int,
        blocks: List<PasteBlock>
    ): InsertResult {
        val (head, tail) = TextSpanPolicy.splitSpans(element.spans, caretOffset)

        // Single paragraph block → pure inline splice, no split.
        if (blocks.size == 1 && !blocks[0].isHeading) {
            val block = blocks[0]
            val merged = TextSpanPolicy.concat(head, block.contentSpans, tail)
            val newElements = elements.toMutableList().also {
                it[index] = element.copy(spans = merged)
            }
            return InsertResult(
                elements = newElements,
                caretElementId = element.id,
                caretOffset = TextSpanPolicy.length(head) + TextSpanPolicy.length(block.contentSpans),
                caretKind = DocumentSelection.Kind.PARAGRAPH_TEXT
            )
        }

        val first = blocks.first()
        val last = blocks.last()
        val out = mutableListOf<DocumentElement>()
        out += elements.subList(0, index)

        // Head paragraph: original element (keeps style/list metadata) with
        // the first pasted block merged in when it is paragraph-like.
        val headSpans = if (first.isHeading) head else TextSpanPolicy.concat(head, first.contentSpans)
        val headParagraph = element.copy(
            spans = headSpans.ifEmpty { listOf(TextSpan("")) }
        )
        // Emit the head paragraph when it carries text, when the first block
        // is a heading (it needs a preceding block only if head is non-empty —
        // an empty head before a heading is dropped), or as a last resort.
        val emitHead = TextSpanPolicy.text(headSpans).isNotEmpty()
        if (emitHead) out += headParagraph

        // Standalone middle blocks: everything except a merged first/last
        // paragraph block.
        for (i in 1 until blocks.lastIndex) {
            out += blockToElement(blocks[i])
        }
        if (first.isHeading) out += blockToElement(first)

        // Caret lands at the end of the pasted content: inside the tail
        // paragraph right after the last block's spans (paragraph case) or
        // at the end of the last heading's text.
        var caretId = element.id
        var caretOffsetOut = 0
        var caretKind = DocumentSelection.Kind.PARAGRAPH_TEXT

        if (last.isHeading) {
            out += blockToElement(last)
            caretId = out.last().id
            caretOffsetOut = last.plainText.length
            caretKind = DocumentSelection.Kind.HEADING_TEXT
            if (TextSpanPolicy.text(tail).isNotEmpty() || out.none {
                    it is DocumentElement.Paragraph || it is DocumentElement.SectionHeader
                }
            ) {
                val tailParagraph = DocumentElement.Paragraph(
                    spans = tail.ifEmpty { listOf(TextSpan("")) }
                )
                out += tailParagraph
            }
        } else {
            // Last paragraph block merges with the tail spans.
            val tailSpans = TextSpanPolicy.concat(last.contentSpans, tail)
            val tailParagraph = DocumentElement.Paragraph(
                spans = tailSpans.ifEmpty { listOf(TextSpan("")) }
            )
            val emitTail = TextSpanPolicy.text(tail).isNotEmpty() ||
                    blocks.size > 1 || emitHead.not()
            if (emitTail || out.isEmpty()) {
                out += tailParagraph
                caretId = tailParagraph.id
                caretOffsetOut = TextSpanPolicy.length(last.contentSpans)
            } else {
                // Degenerate: everything merged into the head paragraph.
                caretId = headParagraph.id
                caretOffsetOut = TextSpanPolicy.length(headParagraph.spans)
            }
        }

        out += elements.subList(index + 1, elements.size)
        return InsertResult(out.toList(), caretId, caretOffsetOut, caretKind)
    }

    // -----------------------------------------------------------------------------------------
    // Heading target
    // -----------------------------------------------------------------------------------------

    private fun insertIntoHeading(
        elements: List<DocumentElement>,
        index: Int,
        element: DocumentElement.SectionHeader,
        caretOffset: Int,
        blocks: List<PasteBlock>
    ): InsertResult {
        val contentSpans = element.contentSpans()
        val caret = caretOffset.coerceIn(0, TextSpanPolicy.length(contentSpans))
        val (headSpans, tailSpans) = TextSpanPolicy.splitSpans(contentSpans, caret)
        val headText = TextSpanPolicy.text(headSpans)
        val tailText = TextSpanPolicy.text(tailSpans)

        // Single paragraph block → inline insert into the heading, keeping
        // the surrounding run styles.
        if (blocks.size == 1 && !blocks[0].isHeading) {
            val blockSpans = blocks[0].contentSpans
            val merged = TextSpanPolicy.concat(headSpans, blockSpans, tailSpans)
            val newElements = elements.toMutableList().also {
                it[index] = element.copy(
                    text = TextSpanPolicy.text(merged),
                    spans = merged
                )
            }
            return InsertResult(
                elements = newElements,
                caretElementId = element.id,
                caretOffset = caret + TextSpanPolicy.length(blockSpans),
                caretKind = DocumentSelection.Kind.HEADING_TEXT
            )
        }

        val first = blocks.first()
        val last = blocks.last()
        val out = mutableListOf<DocumentElement>()
        out += elements.subList(0, index)

        // Heading keeps head text plus a leading paragraph block's content;
        // run styles are preserved on both sides of the splice.
        val headingSpans = if (first.isHeading) {
            headSpans
        } else {
            TextSpanPolicy.concat(headSpans, first.contentSpans)
        }
        out += element.copy(
            text = TextSpanPolicy.text(headingSpans),
            spans = headingSpans
        )

        // Emit middle blocks; last paragraph block merges with the tail text
        // into a new normal paragraph.
        for (i in 1 until blocks.lastIndex) {
            out += blockToElement(blocks[i])
        }
        if (first.isHeading) out += blockToElement(first)

        var caretId = element.id
        var caretOffsetOut = caret + (if (first.isHeading) 0 else TextSpanPolicy.length(first.contentSpans))
        var caretKind = DocumentSelection.Kind.HEADING_TEXT

        if (last.isHeading) {
            out += blockToElement(last)
            caretId = out.last().id
            caretOffsetOut = last.plainText.length
            caretKind = DocumentSelection.Kind.HEADING_TEXT
            if (tailText.isNotEmpty()) {
                out += DocumentElement.Paragraph(spans = tailSpans.ifEmpty { listOf(TextSpan("")) })
            }
        } else {
            val tailParagraphSpans = TextSpanPolicy.concat(
                last.contentSpans,
                tailSpans
            )
            val tailParagraph = DocumentElement.Paragraph(
                spans = tailParagraphSpans.ifEmpty { listOf(TextSpan("")) }
            )
            out += tailParagraph
            caretId = tailParagraph.id
            caretOffsetOut = TextSpanPolicy.length(last.contentSpans)
            caretKind = DocumentSelection.Kind.PARAGRAPH_TEXT
        }

        out += elements.subList(index + 1, elements.size)
        return InsertResult(out.toList(), caretId, caretOffsetOut, caretKind)
    }

    private fun blockToElement(block: PasteBlock): DocumentElement =
        if (block.isHeading) {
            val contentSpans = block.contentSpans
            DocumentElement.SectionHeader(
                text = block.plainText,
                level = block.headingLevel.coerceIn(1, 6),
                spans = contentSpans
            )
        } else {
            DocumentElement.Paragraph(
                spans = block.contentSpans.ifEmpty { listOf(TextSpan("")) }
            )
        }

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
