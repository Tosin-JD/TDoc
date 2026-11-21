package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.domain.document.BibliographyGenerator
import com.tosin.docprocessor.domain.document.BlockTreeMapper
import com.tosin.docprocessor.domain.document.FieldContextBuilder
import com.tosin.docprocessor.domain.document.FieldEvaluator
import com.tosin.docprocessor.domain.document.FieldNodePolicy
import com.tosin.docprocessor.domain.document.IndexGenerator
import com.tosin.docprocessor.domain.document.ReferenceAnchorPolicy
import com.tosin.docprocessor.domain.document.TocGenerator
import com.tosin.docprocessor.domain.document.TofGenerator
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.IndexEntry
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.displayText
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * Provides rich-document helpers shared by the field, index, reference and merge commands.
 */
class RichDocumentSupport(
    private val session: EditorSession,
    private val layoutSnapshot: () -> List<PageModel>,
    private val currentPageModel: () -> PageModel?
) {
    private val richAdapter = LegacyElementAdapter()

    /** User-marked alphabetical index entries (WF-L10); session-scoped. */
    val markedIndexEntries = mutableListOf<IndexEntry>()

    /**
     * Rebuilds [session.parsedDocument] from the editable flat elements, applies
     * [transform] to the rich document and projects the result back into
     * the elements through the single mutation funnel. Returns false
     * when the transform produced no change or edits are not allowed.
     */
    fun mutateRichDocument(
        label: String,
        transform: (ParsedDocument) -> ParsedDocument
    ): Boolean {
        if (!session.canEditBlocks()) return false
        val synced = session.exportAdapter.adapt(session.documentElements, session.parsedDocument)
        val updated = transform(synced)
        if (updated == synced) return false
        session.parsedDocument = updated
        val elements = richAdapter.adapt(updated)
        session.applyMutation(elements, label, refreshOutline = true)
        return true
    }

    /** Plain text of the block matching the active editing element, if any. */
    fun activeBlockText(): String? {
        val state = session._uiState.value
        val elementId = state.activeSelection?.elementId ?: state.activeEditingElementId
        ?: return null
        val element = session.documentElements.firstOrNull { it.id == elementId } ?: return null
        return when (element) {
            is DocumentElement.Paragraph -> element.spans.joinToString("") { it.text }
            is DocumentElement.SectionHeader -> element.text
            else -> null
        }
    }

    /** First top-level block index whose text matches [text], depth-first. */
    fun blockIndexForText(blocks: List<BlockNode>, text: String?): Int {
        if (text.isNullOrEmpty()) return -1
        fun visit(nodes: List<BlockNode>): Int {
            nodes.forEachIndexed { index, block ->
                val own = when (block) {
                    is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
                    is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
                    else -> null
                }
                if (own == text) return index
            }
            return -1
        }
        return visit(blocks)
    }

    /** elementId → display page number lookup built from the current layout. */
    fun pageNumberForElementText(): (String) -> Int? {
        val textToPage = mutableMapOf<String, Int>()
        layoutSnapshot().forEach { page: PageModel ->
            page.elements.forEach { positioned ->
                val text = when (val element: DocumentElement = positioned.element) {
                    is DocumentElement.SectionHeader -> element.text
                    is DocumentElement.Paragraph -> element.spans.joinToString("") { it.text }
                    is DocumentElement.Table -> element.caption
                        ?: element.rows.flatten().joinToString(" ")

                    is DocumentElement.Image -> element.caption
                    is DocumentElement.Equation -> element.caption ?: element.latex ?: element.linear
                    else -> null
                } ?: return@forEach
                textToPage.putIfAbsent(text, page.displayPageNumber)
            }
        }
        return { key -> textToPage[key] }
    }

    /** anchorName → display page number for TOF/index/bibliography entries. */
    fun anchorPageNumbers(): Map<String, Int> {
        val lookup = pageNumberForElementText()
        val out = mutableMapOf<String, Int>()
        fun visitInlines(nodes: List<InlineNode>) {
            nodes.forEach { node ->
                when (node) {
                    is InlineNode.Span -> visitInlines(node.children)
                    is InlineNode.Hyperlink -> visitInlines(node.children)
                    is InlineNode.Revision -> visitInlines(node.children)
                    is InlineNode.ContentControl -> visitInlines(node.children)
                    is InlineNode.Ruby -> visitInlines(node.base)
                    is InlineNode.Field -> visitInlines(node.result)
                    else -> Unit
                }
            }
        }

        fun visitBlock(block: BlockNode) {
            when (block) {
                is BlockNode.Heading -> {
                    block.anchorName?.let { anchor ->
                        lookup(BlockTreeMapper.inlineText(block.inlines))?.let { out[anchor] = it }
                    }
                }

                is BlockNode.Figure -> {
                    block.anchorName?.let { anchor ->
                        lookup(BlockTreeMapper.inlineText(block.caption))?.let { out[anchor] = it }
                    }
                }

                is BlockNode.Table -> {
                    block.anchorName?.let { anchor ->
                        lookup(BlockTreeMapper.inlineText(block.caption))?.let { out[anchor] = it }
                    }
                }

                is BlockNode.Equation -> {
                    block.anchorName?.let { anchor ->
                        lookup(block.displayText())?.let { out[anchor] = it }
                    }
                }

                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(::visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(::visitBlock)
                is BlockNode.TextBox -> block.blocks.forEach(::visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(::visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }
        session.exportAdapter.adapt(session.documentElements, session.parsedDocument).blocks.forEach(::visitBlock)
        return out
    }

    fun currentFieldContext(): FieldEvaluator.FieldContext {
        val pageCount = session.printPages.size.takeIf { it > 0 }
            ?: session._uiState.value.pageLayout.pageCount.coerceAtLeast(1)
        val page = currentPageModel()
        return if (page != null) {
            FieldContextBuilder.printContext(page, pageCount)
        } else {
            FieldEvaluator.FieldContext(
                pageNumber = session._uiState.value.pageLayout.currentPage,
                pageCount = pageCount,
                date = FieldContextBuilder.defaultDate()
            )
        }
    }

    fun generateToc(doc: ParsedDocument): BlockNode.IndexBlock {
        val anchored = doc.copy(blocks = ReferenceAnchorPolicy.ensureAnchors(doc.blocks))
        val lookup = pageNumberForElementText()
        return TocGenerator.generate(
            parsed = anchored,
            pageNumberByHeading = { heading ->
                lookup(BlockTreeMapper.inlineText(heading.inlines))
            }
        )
    }

    /**
     * Regenerates every generated index block (TOC, tables of figures/tables/
     * equations, alphabetical index, bibliography) in place with page numbers
     * resolved from the latest layout snapshot (WF-L7/L9/L10/L16).
     */
    fun refreshGeneratedIndexes() {
        mutateRichDocument("refresh indexes") { doc ->
            val anchored = doc.copy(blocks = ReferenceAnchorPolicy.ensureAnchors(doc.blocks))
            val anchorPages = anchorPageNumbers()
            val (figures, tables, equations) = TofGenerator.collect(anchored.blocks)
            val tofBlocks = TofGenerator.generate(
                figures = figures,
                tables = tables,
                equations = equations,
                pageNumberByAnchor = { anchor -> anchorPages[anchor] }
            )
            var tocReplaced = false
            val blocks = anchored.blocks.map { block ->
                if (block !is BlockNode.IndexBlock) return@map block
                when (block.kind) {
                    com.tosin.docprocessor.domain.document.model.IndexKind.TABLE_OF_CONTENTS -> {
                        if (tocReplaced) block else {
                            tocReplaced = true
                            generateToc(anchored)
                        }
                    }

                    com.tosin.docprocessor.domain.document.model.IndexKind.TABLE_OF_FIGURES,
                    com.tosin.docprocessor.domain.document.model.IndexKind.TABLE_OF_TABLES,
                    com.tosin.docprocessor.domain.document.model.IndexKind.TABLE_OF_EQUATIONS -> {
                        tofBlocks.firstOrNull { it.kind == block.kind } ?: block.copy(entries = emptyList())
                    }

                    com.tosin.docprocessor.domain.document.model.IndexKind.ALPHABETICAL ->
                        IndexGenerator.generate(
                            markedEntries = markedIndexEntries.toList(),
                            pageNumberByAnchor = { anchor -> anchor?.let { anchorPages[it] } }
                        )

                    com.tosin.docprocessor.domain.document.model.IndexKind.BIBLIOGRAPHY ->
                        BibliographyGenerator.generate(
                            citations = BibliographyGenerator.collectCitations(anchored.blocks),
                            pageNumberByAnchor = { anchor -> anchorPages[anchor] }
                        )

                    else -> block
                }
            }
            anchored.copy(blocks = blocks)
        }
    }

    fun adaptForDisplay(synced: ParsedDocument, showFieldCodes: Boolean): List<DocumentElement> =
        richAdapter.adapt(synced, showFieldCodes = showFieldCodes)

    fun textToInlines(text: String): List<InlineNode> {
        val out = mutableListOf<InlineNode>()
        var start = 0
        text.forEachIndexed { index, char ->
            if (char == '\n') {
                if (index > start) out += InlineNode.Text(text.substring(start, index))
                out += InlineNode.Break(BreakKind.LINE)
                start = index + 1
            }
        }
        if (start < text.length) out += InlineNode.Text(text.substring(start))
        return out.ifEmpty { listOf(InlineNode.Text("")) }
    }
}
