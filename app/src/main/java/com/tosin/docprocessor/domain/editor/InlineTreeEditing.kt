package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/**
 * Structure-preserving inline text editing for the rich document model.
 *
 * Unlike a flatten-and-rebuild approach, this walks the inline tree so that
 * container boundaries (`Span`, `Hyperlink`, `Revision`, `ContentControl`,
 * `Field`) survive an edit. A caret inside a revision stays inside the
 * revision and a deletion that only partially covers a container edits its
 * children instead of destroying the wrapper.
 *
 * Offsets are UTF-16 string offsets in document order, matching
 * `TextSpanPolicy` and the layout fragments.
 */
object InlineTreeEditing {

    /** Flattened text length of [inlines] using the editable text projection. */
    fun length(inlines: List<InlineNode>): Int = inlines.sumOf { length(it) }

    fun length(node: InlineNode): Int = when (node) {
        is InlineNode.Text -> node.text.length
        is InlineNode.Span -> length(node.children)
        is InlineNode.Hyperlink -> length(node.children)
        is InlineNode.Revision -> length(node.children)
        is InlineNode.ContentControl -> length(node.children)
        is InlineNode.Field -> length(node.result)
        is InlineNode.Ruby -> length(node.base)
        is InlineNode.CrossReference -> node.text.orEmpty().length
        is InlineNode.Citation -> node.text.orEmpty().length
        is InlineNode.MailMergeField -> node.displayText.orEmpty().length
        else -> 0
    }

    /**
     * Inserts [text] at [offset].
     *
     * A caret in the middle of a container is inserted into that container so
     * the surrounding boundary remains. A caret exactly at the end of a
     * container places the text after the container (outside it), which avoids
     * silently extending a revision or content control.
     */
    fun insertText(
        inlines: List<InlineNode>,
        offset: Int,
        text: String,
        style: TextStyle = typingStyleAt(inlines, offset)
    ): List<InlineNode> {
        if (text.isEmpty()) return inlines
        val target = offset.coerceIn(0, length(inlines))
        return mergeAdjacentText(insertInto(inlines, target, text, style))
    }

    private fun insertInto(
        nodes: List<InlineNode>,
        offset: Int,
        text: String,
        style: TextStyle
    ): List<InlineNode> {
        val out = mutableListOf<InlineNode>()
        var remaining = offset
        var done = false
        for (node in nodes) {
            if (done) {
                out += node
                continue
            }
            val nodeLength = length(node)
            when {
                remaining < nodeLength -> {
                    out += insertWithin(node, remaining, text, style)
                    done = true
                }

                remaining == nodeLength -> {
                    out += node
                    out += InlineNode.Text(text, style)
                    done = true
                }

                else -> {
                    out += node
                    remaining -= nodeLength
                }
            }
        }
        if (!done) out += InlineNode.Text(text, style)
        return out
    }

    private fun insertWithin(
        node: InlineNode,
        offset: Int,
        text: String,
        style: TextStyle
    ): List<InlineNode> = when (node) {
        is InlineNode.Text -> {
            val before = node.text.take(offset)
            val after = node.text.drop(offset)
            buildList {
                if (before.isNotEmpty()) add(node.copy(text = before))
                add(InlineNode.Text(text, style))
                if (after.isNotEmpty()) add(node.copy(text = after))
            }
        }

        is InlineNode.Span -> listOf(
            node.copy(children = insertInto(node.children, offset, text, style))
        )

        is InlineNode.Hyperlink -> listOf(
            node.copy(children = insertInto(node.children, offset, text, style))
        )

        is InlineNode.Revision -> listOf(
            node.copy(children = insertInto(node.children, offset, text, style))
        )

        is InlineNode.ContentControl -> listOf(
            node.copy(children = insertInto(node.children, offset, text, style))
        )

        is InlineNode.Field -> listOf(
            node.copy(result = insertInto(node.result, offset, text, style))
        )

        is InlineNode.Ruby -> listOf(
            node.copy(base = insertInto(node.base, offset, text, style))
        )

        // Atomic inline objects/text cannot be split; keep them intact and add
        // the new text immediately after so surrounding structure is preserved.
        else -> listOf(node, InlineNode.Text(text, style))
    }

    /**
     * Deletes `[start, end)` while keeping partially covered containers.
     *
     * Fully covered containers are removed (the author deleted the whole
     * revision/content control); partially covered containers keep their
     * wrapper and edit only the overlapping children.
     */
    fun deleteRange(
        inlines: List<InlineNode>,
        start: Int,
        end: Int
    ): List<InlineNode> {
        val total = length(inlines)
        val safeStart = start.coerceIn(0, total)
        val safeEnd = end.coerceIn(safeStart, total)
        if (safeStart == safeEnd) return inlines
        return mergeAdjacentText(deleteInto(inlines, safeStart, safeEnd, 0))
    }

    private fun deleteInto(
        nodes: List<InlineNode>,
        start: Int,
        end: Int,
        base: Int
    ): List<InlineNode> {
        val out = mutableListOf<InlineNode>()
        var cursor = base
        for (node in nodes) {
            val nodeLength = length(node)
            val nodeStart = cursor
            val nodeEnd = cursor + nodeLength
            cursor = nodeEnd
            when {
                nodeEnd <= start || nodeStart >= end -> out += node
                nodeStart >= start && nodeEnd <= end -> Unit // fully covered: drop
                else -> out += deletePartially(node, nodeStart, nodeEnd, start, end)
            }
        }
        return out
    }

    private fun deletePartially(
        node: InlineNode,
        nodeStart: Int,
        nodeEnd: Int,
        start: Int,
        end: Int
    ): List<InlineNode> {
        val localStart = (start - nodeStart).coerceIn(0, nodeEnd - nodeStart)
        val localEnd = (end - nodeStart).coerceIn(localStart, nodeEnd - nodeStart)
        return when (node) {
            is InlineNode.Text -> {
                val remaining = node.text.removeRange(localStart, localEnd)
                if (remaining.isEmpty()) emptyList() else listOf(node.copy(text = remaining))
            }

            is InlineNode.Span -> listOf(
                node.copy(children = deleteInto(node.children, localStart, localEnd, 0))
            )

            is InlineNode.Hyperlink -> listOf(
                node.copy(children = deleteInto(node.children, localStart, localEnd, 0))
            )

            is InlineNode.Revision -> listOf(
                node.copy(children = deleteInto(node.children, localStart, localEnd, 0))
            )

            is InlineNode.ContentControl -> listOf(
                node.copy(children = deleteInto(node.children, localStart, localEnd, 0))
            )

            is InlineNode.Field -> listOf(
                node.copy(result = deleteInto(node.result, localStart, localEnd, 0))
            )

            is InlineNode.Ruby -> listOf(
                node.copy(base = deleteInto(node.base, localStart, localEnd, 0))
            )

            // Atomic inline nodes are preserved rather than partially corrupted.
            else -> listOf(node)
        }
    }

    /** Typing style at [offset], used when the caller does not supply one. */
    fun typingStyleAt(inlines: List<InlineNode>, offset: Int): TextStyle {
        var remaining = offset.coerceAtLeast(0)
        fun find(nodes: List<InlineNode>): TextStyle? {
            for (node in nodes) {
                when (node) {
                    is InlineNode.Text -> {
                        if (remaining <= node.text.length) return node.style
                        remaining -= node.text.length
                    }

                    is InlineNode.Span -> find(node.children)?.let { return it }
                    is InlineNode.Hyperlink -> find(node.children)?.let { return it }
                    is InlineNode.Revision -> find(node.children)?.let { return it }
                    is InlineNode.ContentControl -> find(node.children)?.let { return it }
                    is InlineNode.Field -> find(node.result)?.let { return it }
                    is InlineNode.Ruby -> find(node.base)?.let { return it }
                    else -> Unit
                }
            }
            return nodes.lastOrNull { it is InlineNode.Text }
                ?.let { (it as InlineNode.Text).style }
        }
        return find(inlines) ?: TextStyle()
    }

    private fun mergeAdjacentText(nodes: List<InlineNode>): List<InlineNode> {
        val merged = mutableListOf<InlineNode>()
        nodes.forEach { node ->
            val previous = merged.lastOrNull()
            if (node is InlineNode.Text && previous is InlineNode.Text &&
                previous.style == node.style && previous.anchor == null && node.anchor == null
            ) {
                merged[merged.lastIndex] = previous.copy(text = previous.text + node.text)
            } else {
                merged += node
            }
        }
        return merged
    }
}
