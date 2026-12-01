package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * Collapses redundant blank paragraphs imported from word-processor formats.
 *
 * Empty paragraphs can be layout-significant in Word (deliberate gaps,
 * bookmarks/comments/fields anchored to the paragraph mark, borders/shading,
 * section properties), so this policy only removes blanks that carry no
 * semantic or layout payload, keeps one representative per run, and trims
 * blanks that trail the body or sit directly before trailing section breaks.
 * Table cells are never descended into.
 */
object BlankParagraphPolicy {

    /** Paragraph style ids that carry no named-style semantics. */
    private val DEFAULT_STYLE_IDS = setOf("normal", "normal table", "default paragraph font")

    /** True when [node] is a plain paragraph with no visible or semantic content. */
    fun isRedundantBlank(node: BlockNode): Boolean {
        if (node !is BlockNode.Paragraph) return false
        if (node.listMarker != null) return false
        if (node.inlines.any { !isIgnorableBlank(it) }) return false
        val style = node.style
        if (style.borders.isNotEmpty() || style.shading != null) return false
        if (style.pageBreakBefore == true || style.keepNext == true || style.keepLines == true) return false
        if (style.tabs.isNotEmpty()) return false
        if (style.lineSpacing != null || style.lineSpacingRule != null) return false
        if (style.spaceBeforePoints != null || style.spaceAfterPoints != null) return false
        if (style.indentationStartPoints != null || style.indentationEndPoints != null ||
            style.firstLineIndentPoints != null || style.hangingIndentPoints != null
        ) return false
        // Other authored paragraph switches can carry layout or structural
        // intent even on an otherwise empty paragraph.
        if (style.contextualSpacing == true || style.beforeAutospacing == true ||
            style.afterAutospacing == true || style.widowControl == false
        ) return false
        if (style.outlineLevel != null || style.masterPageName != null || style.direction != null) return false
        if (style.autoHyphenate == true || style.hyphenationZonePoints != null) return false
        if (style.linkedStyleId != null || style.qFormat == true || style.uiPriority != null) return false
        // A paragraph-mark run style (e.g. <w:pPr><w:rPr>) steers the format of
        // text typed after the mark, so it is semantic even with no inlines.
        if (style.defaultRunStyle != null) return false
        val styleId = style.styleId?.trim()?.lowercase()
        if (styleId != null && styleId !in DEFAULT_STYLE_IDS) return false
        return true
    }

    /**
     * Collapses runs of redundant blank paragraphs to a single blank, drops
     * trailing blanks (including blanks directly before trailing
     * [BlockNode.SectionBreak]s), and guarantees at least one body block.
     */
    fun normalize(nodes: List<BlockNode>): List<BlockNode> {
        val out = mutableListOf<BlockNode>()
        var pendingBlank = false
        for (node in nodes) {
            if (isRedundantBlank(node)) {
                pendingBlank = true
                continue
            }
            if (pendingBlank) {
                out += BlockNode.Paragraph(inlines = emptyList())
                pendingBlank = false
            }
            out += node
        }
        // pendingBlank at end of input is dropped: trailing blanks are removed.

        // Drop redundant blanks that trail the body or sit directly before
        // trailing section breaks; interior section breaks keep their gap.
        var i = out.size
        while (i > 0) {
            val node = out[i - 1]
            when {
                node is BlockNode.SectionBreak -> i--
                isRedundantBlank(node) -> {
                    out.removeAt(i - 1)
                    i--
                }

                else -> i = 0
            }
        }

        if (out.none { it !is BlockNode.SectionBreak }) {
            return listOf(BlockNode.Paragraph(inlines = emptyList())) + out
        }
        return out
    }

    private fun isIgnorableBlank(inline: InlineNode): Boolean = when (inline) {
        is InlineNode.Text -> inline.text.isBlank()
        is InlineNode.Span -> inline.children.all(::isIgnorableBlank)
        else -> false
    }
}
