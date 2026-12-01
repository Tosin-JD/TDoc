package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * Applies HTML whitespace rules across inline boundaries: runs collapse to a
 * single space, block-edge spaces are dropped, and `pre` runs stay untouched
 * (callers simply skip [normalize] for them).
 */
internal class HtmlWhitespaceNormalizer {

    /**
     * Applies HTML whitespace collapsing across inline boundaries: a space at
     * the start of a run is dropped when the previous emitted content already
     * ended with a space (or a forced break / block edge), and a trailing
     * space at the end of the run is removed.
     */
    fun normalize(inlines: List<InlineNode>): List<InlineNode> {
        val state = WsState()
        val out = mutableListOf<InlineNode>()
        inlines.forEach { emitNormalized(it, state, out) }
        return trimTrailingSpace(out)
    }

    private fun emitNormalized(
        inline: InlineNode,
        state: WsState,
        out: MutableList<InlineNode>
    ) {
        when (inline) {
            is InlineNode.Text -> {
                var text = inline.text
                if (text.isEmpty()) return
                if (state.atBoundary && text.startsWith(" ")) {
                    text = text.drop(1)
                }
                if (text.isEmpty()) return
                out += inline.copy(text = text)
                state.atBoundary = text.endsWith(" ")
            }
            is InlineNode.Break -> {
                out += inline
                state.atBoundary = true
            }
            is InlineNode.Span -> {
                val children = normalizeChildren(inline.children, state)
                if (children.isNotEmpty()) out += inline.copy(children = children)
            }
            is InlineNode.Hyperlink -> {
                val children = normalizeChildren(inline.children, state)
                if (children.isNotEmpty()) out += inline.copy(children = children)
            }
            is InlineNode.Revision -> {
                val children = normalizeChildren(inline.children, state)
                if (children.isNotEmpty()) out += inline.copy(children = children)
            }
            is InlineNode.ContentControl -> {
                val children = normalizeChildren(inline.children, state)
                if (children.isNotEmpty()) out += inline.copy(children = children)
            }
            is InlineNode.Ruby -> {
                val base = normalizeChildren(inline.base, state)
                val ruby = normalizeChildren(inline.rubyText, state)
                if (base.isNotEmpty() || ruby.isNotEmpty()) {
                    out += inline.copy(base = base, rubyText = ruby)
                }
            }
            else -> {
                out += inline
                state.atBoundary = false
            }
        }
    }

    private fun normalizeChildren(
        children: List<InlineNode>,
        state: WsState
    ): List<InlineNode> {
        val out = mutableListOf<InlineNode>()
        children.forEach { emitNormalized(it, state, out) }
        return out
    }

    /**
     * Removes the collapsed trailing space at the end of the inline run,
     * descending into the last container when needed. Returns a rebuilt list.
     */
    private fun trimTrailingSpace(inlines: List<InlineNode>): List<InlineNode> {
        val result = inlines.toMutableList()
        var i = result.lastIndex
        while (i >= 0) {
            when (val node = result[i]) {
                is InlineNode.Text -> {
                    val trimmed = node.text.trimEnd(' ')
                    if (trimmed.isEmpty()) {
                        result.removeAt(i)
                        i--
                        continue
                    }
                    if (trimmed != node.text) result[i] = node.copy(text = trimmed)
                    return result
                }
                is InlineNode.Span -> {
                    val children = trimTrailingSpace(node.children)
                    if (children.isEmpty()) {
                        result.removeAt(i)
                        i--
                        continue
                    }
                    result[i] = node.copy(children = children)
                    return result
                }
                is InlineNode.Hyperlink -> {
                    val children = trimTrailingSpace(node.children)
                    if (children.isEmpty()) {
                        result.removeAt(i)
                        i--
                        continue
                    }
                    result[i] = node.copy(children = children)
                    return result
                }
                is InlineNode.Revision -> {
                    val children = trimTrailingSpace(node.children)
                    if (children.isEmpty()) {
                        result.removeAt(i)
                        i--
                        continue
                    }
                    result[i] = node.copy(children = children)
                    return result
                }
                is InlineNode.ContentControl -> {
                    val children = trimTrailingSpace(node.children)
                    if (children.isEmpty()) {
                        result.removeAt(i)
                        i--
                        continue
                    }
                    result[i] = node.copy(children = children)
                    return result
                }
                is InlineNode.Ruby -> {
                    val base = trimTrailingSpace(node.base)
                    val ruby = if (base.isEmpty()) trimTrailingSpace(node.rubyText) else node.rubyText
                    if (base.isEmpty() && ruby.isEmpty()) {
                        result.removeAt(i)
                        i--
                        continue
                    }
                    result[i] = node.copy(base = base, rubyText = ruby)
                    return result
                }
                // A non-text leaf (Break, Drawing, Tab, …) ends the run: any
                // space before it is interior content, not a block-edge space.
                else -> return result
            }
        }
        return result
    }

    private class WsState(var atBoundary: Boolean = true)
}
