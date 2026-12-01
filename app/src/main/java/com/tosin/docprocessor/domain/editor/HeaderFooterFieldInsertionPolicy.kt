package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.HeaderFooterFieldsPolicy
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.HeaderFooterFieldKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/**
 * Pure insertion/formatting policy for header/footer fields (WF-K8).
 * Operates on the flat [TextSpan] story model; field occurrences are recorded
 * alongside so live evaluation and export can locate them.
 */
object HeaderFooterFieldInsertionPolicy {

    /** Field kinds the toolbar can insert. */
    enum class PageFieldKind(val occurrenceKind: HeaderFooterFieldKind, val cachedText: String) {
        PAGE(HeaderFooterFieldKind.PAGE, "1"),
        SECTION(HeaderFooterFieldKind.SECTION, "1"),
        NUMPAGES(HeaderFooterFieldKind.NUMPAGES, "1"),
        SECTIONPAGES(HeaderFooterFieldKind.SECTIONPAGES, "1")
    }

    data class InsertionResult(
        val spans: List<TextSpan>,
        /** Caret offset (UTF-16) just after the inserted field. */
        val caretOffset: Int
    )

    data class TextStylePatch(
        val isBold: Boolean? = null,
        val isItalic: Boolean? = null,
        val fontSize: Float? = null,
        val color: String? = null,
        val isUnderline: Boolean? = null
    )

    private fun plainText(spans: List<TextSpan>): String = spans.joinToString("") { it.text }

    /**
     * Inserts a field carrying [style] at [offset], replacing the selected
     * range `[selectionStart, selectionEnd)` when one is provided. Invalid
     * offsets clamp to the text bounds; an empty result keeps one empty span.
     */
    fun insertField(
        spans: List<TextSpan>,
        offset: Int,
        kind: PageFieldKind,
        style: TextSpan = TextSpan(""),
        selectionStart: Int = offset,
        selectionEnd: Int = offset
    ): InsertionResult {
        val text = plainText(spans)
        val clampedOffset = offset.coerceIn(0, text.length)
        val selStart = selectionStart.coerceIn(0, text.length)
        val selEnd = selectionEnd.coerceIn(selStart, text.length)
        val hasSelection = selStart != selEnd
        val insertAt = if (hasSelection) selStart else clampedOffset
        val removeEnd = if (hasSelection) selEnd else insertAt
        // A collapsed caret outside the selection is still honoured at its
        // own position only when there is no selection.
        val effectiveInsert = insertAt
        val effectiveRemove = removeEnd

        val fieldSpan = style.copy(text = kind.cachedText)
        val rebuilt = mutableListOf<TextSpan>()

        // Emit styled text before the insertion point.
        rebuilt += sliceSpans(spans, 0, effectiveInsert)
        rebuilt += fieldSpan
        // Emit styled text after the removed range.
        rebuilt += sliceSpans(spans, effectiveRemove, text.length)

        return InsertionResult(
            spans = rebuilt.filter { it.text.isNotEmpty() }.ifEmpty { listOf(TextSpan("")) },
            caretOffset = effectiveInsert + kind.cachedText.length
        )
    }

    /**
     * Applies [patch] to the span covering [offset] only — used to format a
     * field independently of surrounding text. Invalid offsets are a no-op.
     */
    fun formatField(
        spans: List<TextSpan>,
        offset: Int,
        patch: TextStylePatch
    ): List<TextSpan> {
        val text = plainText(spans)
        if (text.isEmpty()) return spans
        val clamped = offset.coerceIn(0, text.length - 1)
        var position = 0
        var changed = false
        val updated = spans.map { span ->
            val end = position + span.text.length
            val covers = clamped >= position && clamped < end
            position = end
            if (!covers || span.text.isEmpty()) {
                span
            } else {
                changed = true
                span.copy(
                    isBold = patch.isBold ?: span.isBold,
                    isItalic = patch.isItalic ?: span.isItalic,
                    fontSize = patch.fontSize ?: span.fontSize,
                    color = patch.color ?: span.color,
                    isUnderline = patch.isUnderline ?: span.isUnderline
                )
            }
        }
        return if (changed) updated else spans
    }

    /**
     * Converts flat story [spans] into paragraph [BlockNode]s so text-only
     * stories can carry real [InlineNode.Field] nodes (WF-K3/K12).
     */
    fun spansToBlocks(spans: List<TextSpan>): List<BlockNode> {
        val inlines = spans.flatMap { span ->
            val style = TextStyle(
                bold = span.isBold.takeIf { it },
                italic = span.isItalic.takeIf { it },
                underline = if (span.isUnderline) {
                    com.tosin.docprocessor.domain.document.model.style.UnderlineKind.SINGLE
                } else null,
                fontSizePoints = span.fontSize?.toDouble(),
                color = span.color?.let { if (it.startsWith("#")) it else "#$it" }
            )
            listOf(InlineNode.Text(span.text, style))
        }
        return listOf(BlockNode.Paragraph(inlines = inlines))
    }

    /**
     * Inserts a real [InlineNode.Field] into [blocks] at story-text [offset]
     * (UTF-16, `\n`-separated like [HeaderFooterFieldsPolicy.storyText]).
     * Returns the updated blocks and the caret offset just after the field.
     * Offsets beyond the text append a new field paragraph at the end.
     */
    fun insertFieldIntoBlocks(
        blocks: List<BlockNode>,
        offset: Int,
        kind: PageFieldKind
    ): Pair<List<BlockNode>, Int> {
        val field = InlineNode.Field(
            kind = kind.occurrenceKind.name,
            instruction = kind.occurrenceKind.name,
            result = listOf(InlineNode.Text(kind.cachedText)),
            isSimple = true
        )
        val total = HeaderFooterFieldsPolicy.storyText(blocks).length
        val clamped = offset.coerceIn(0, total)
        if (blocks.isEmpty()) {
            val paragraph = BlockNode.Paragraph(inlines = listOf(field))
            return listOf(paragraph) to kind.cachedText.length
        }
        // Locate the block containing the offset.
        var cursor = 0
        blocks.forEachIndexed { index, block ->
            val blockLen = HeaderFooterFieldsPolicy.storyText(listOf(block)).length
            val blockEnd = cursor + blockLen
            if (clamped < blockEnd || index == blocks.lastIndex) {
                val local = (clamped - cursor).coerceIn(0, blockLen)
                val updated = when (block) {
                    is BlockNode.Paragraph -> block.copy(
                        inlines = insertIntoInlines(block.inlines, local, field)
                    ).let { listOf(it) }

                    is BlockNode.Heading -> block.copy(
                        inlines = insertIntoInlines(block.inlines, local, field)
                    ).let { listOf(it) }

                    else -> listOf(block, BlockNode.Paragraph(inlines = listOf(field)))
                }
                val newBlocks = blocks.toMutableList()
                newBlocks.removeAt(index)
                newBlocks.addAll(index, updated)
                return newBlocks to (clamped + kind.cachedText.length)
            }
            cursor = blockEnd + 1 // '\n' separator
        }
        return blocks + BlockNode.Paragraph(inlines = listOf(field)) to
                (clamped + kind.cachedText.length)
    }

    private fun insertIntoInlines(
        inlines: List<InlineNode>,
        offset: Int,
        field: InlineNode.Field
    ): List<InlineNode> {
        val out = mutableListOf<InlineNode>()
        var cursor = 0
        var inserted = false
        fun emitPrefix(node: InlineNode, nodeText: String, localOffset: Int) {
            if (localOffset > 0) {
                out += when (node) {
                    is InlineNode.Text -> node.copy(text = nodeText.substring(0, localOffset))
                    else -> InlineNode.Text(nodeText.substring(0, localOffset))
                }
            }
            out += field
            inserted = true
            val rest = nodeText.substring(localOffset)
            if (rest.isNotEmpty()) {
                out += when (node) {
                    is InlineNode.Text -> node.copy(text = rest)
                    else -> InlineNode.Text(rest)
                }
            }
        }
        inlines.forEach { node ->
            if (inserted) {
                out += node
                return@forEach
            }
            val nodeText = HeaderFooterFieldsPolicy.inlineText(listOf(node))
            val nodeEnd = cursor + nodeText.length
            if (offset < nodeEnd && nodeText.isNotEmpty()) {
                emitPrefix(node, nodeText, offset - cursor)
            } else {
                out += node
            }
            cursor = nodeEnd
        }
        if (!inserted) out += field
        return out
    }

    /**
     * Extracts the styled sub-spans covering flat range `[from, to)` of
     * [spans], preserving each source span's style on the sliced text.
     */
    private fun sliceSpans(spans: List<TextSpan>, from: Int, to: Int): List<TextSpan> {
        if (to <= from) return emptyList()
        val result = mutableListOf<TextSpan>()
        var cursor = 0
        spans.forEach { span ->
            val spanEnd = cursor + span.text.length
            val takeStart = maxOf(cursor, from)
            val takeEnd = minOf(spanEnd, to)
            if (takeEnd > takeStart) {
                result += span.copy(
                    text = span.text.substring(takeStart - cursor, takeEnd - cursor)
                )
            }
            cursor = spanEnd
        }
        return result
    }
}
