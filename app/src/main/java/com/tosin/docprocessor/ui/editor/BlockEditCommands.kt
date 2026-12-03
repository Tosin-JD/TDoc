package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.data.parser.common.legacy.LegacySectionProjector
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.data.writer.common.LegacyStyleProjection
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentPosition
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import com.tosin.docprocessor.domain.editor.DocumentOperation
import com.tosin.docprocessor.domain.editor.DocumentTransaction
import com.tosin.docprocessor.domain.editor.InsertRichBlock
import com.tosin.docprocessor.domain.editor.RichBlockLocation
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal
import com.tosin.docprocessor.domain.editor.SectionEditPolicy
import com.tosin.docprocessor.domain.editor.SplitRichBlock
import com.tosin.docprocessor.domain.editor.TransactionId

/**
 * Applies draft-block, horizontal-rule and page-setup edits.
 *
 * Mutations run against the rich `ParsedDocument` authority: block inserts go
 * through [DocumentTransaction] operations and page setup through a
 * [ParsedDocument] transform, so the flat projection stays a derived view.
 */
class BlockEditCommands(
    private val session: EditorSession,
    private val markIndexesForRefresh: () -> Unit
) {
    private val sectionProjector = LegacySectionProjector()
    private val styleProjection = LegacyStyleProjection()

    /** Inserts a horizontal rule after the active/selected block (WF-O4). */
    fun insertHorizontalRule() {
        if (!session.canEditBlocks()) return
        val state = session._uiState.value
        val anchorId = state.activeSelection?.elementId
            ?: state.activeEditingElementId
        val caret = state.activeSelection
            ?.takeIf { it.elementId == anchorId && it.collapsed }
            ?.end
        val store = session.richDocumentStore
        val location = anchorId?.let { id ->
            RichDocumentTraversal.find(store.document, StableNodeId(id), includeStories = false)
        }
        val target = location ?: lastBodyBlockLocation(store.document) ?: return

        val operations = mutableListOf<DocumentOperation>()
        val split = splitPositionFor(target, caret)
        if (split != null) operations += SplitRichBlock(split)
        operations += InsertRichBlock(
            block = BlockNode.HorizontalRule(),
            afterBlockId = target.id
        )
        session.commitRichTransaction(
            DocumentTransaction(
                id = TransactionId("horizontal-rule:${System.nanoTime()}"),
                revisionBefore = store.revision,
                operations = operations,
                selectionBefore = session.richSelectionRange(),
                label = "insert horizontal line"
            )
        )
    }

    /** Current effective page setup (first section or defaults). */
    fun pageSetupProperties(): SectionProperties =
        SectionEditPolicy.currentProperties(session.documentElements)
            ?: SectionEditPolicy.defaultProperties()

    /** Applies a page-setup transform to every section in one undo step. */
    fun updatePageSetup(transform: (SectionProperties) -> SectionProperties) {
        if (!session.canEditBlocks()) return
        val applied = session.commitRichTransform("page setup", refreshOutline = true) { doc ->
            updateRichSections(doc, transform)
        }
        // WF-L7: page geometry changes pagination, so generated indexes get a
        // deferred refresh once the next layout snapshot is available.
        if (applied && session.parsedDocument.blocks
                .filterIsInstance<BlockNode.IndexBlock>().isNotEmpty()
        ) {
            markIndexesForRefresh()
        }
    }

    /** Block kinds that can host a trailing horizontal rule (WF-O4). */
    private fun isRuleAnchor(block: BlockNode): Boolean = when (block) {
        is BlockNode.Paragraph,
        is BlockNode.Heading,
        is BlockNode.Table,
        is BlockNode.Figure,
        is BlockNode.HorizontalRule -> true

        else -> false
    }

    /** Last top-level body block mirroring the flat `isBody` fallback. */
    private fun lastBodyBlockLocation(
        document: ParsedDocument
    ): RichBlockLocation? {
        val locations = RichDocumentTraversal.allBlocks(document, includeStories = false)
            .filter { it.parentId == null }
        return locations.lastOrNull { isRuleAnchor(it.block) }
    }

    /**
     * Mid-text carets split the paragraph/heading first so the rule lands
     * between the halves, matching [HorizontalRulePolicy] semantics.
     */
    private fun splitPositionFor(
        target: RichBlockLocation,
        caret: Int?
    ): DocumentPosition? {
        val block = target.block
        if (block !is BlockNode.Paragraph && block !is BlockNode.Heading) return null
        val length = RichDocumentTraversal.textLength(block)
        val offset = caret?.coerceIn(0, length) ?: return null
        if (offset <= 0 || offset >= length) return null
        return DocumentPosition(target.id, utf16Offset = offset)
    }

    /**
     * Applies [transform] to every rich section style (`ParsedDocument.sections`
     * plus each `SectionBreak` style) through the same properties round-trip the
     * flat page-setup sheet uses. Documents without any section gain a leading
     * [BlockNode.SectionBreak] carrying the transformed defaults so the setup
     * applies from the document start on every format.
     */
    private fun updateRichSections(
        doc: ParsedDocument,
        transform: (SectionProperties) -> SectionProperties
    ): ParsedDocument {
        fun SectionStyle.transformed(): SectionStyle {
            val properties = sectionProjector.sectionProperties(this)
            val next = transform(properties)
            if (next == properties) return this
            return styleProjection.sectionStyle(next).copy(
                masterPageName = masterPageName
            )
        }

        val hasSectionContext = doc.sections.isNotEmpty() ||
                doc.blocks.any { it is BlockNode.SectionBreak }
        if (!hasSectionContext) {
            val created = styleProjection.sectionStyle(
                transform(SectionEditPolicy.defaultProperties())
            )
            return doc.copy(
                sections = listOf(created),
                blocks = listOf(BlockNode.SectionBreak(created)) + doc.blocks
            )
        }

        val sections = doc.sections.map { it.transformed() }
        var blocksChanged = false
        val blocks = doc.blocks.map { block ->
            if (block is BlockNode.SectionBreak) {
                val updated = block.style.transformed()
                if (updated != block.style) {
                    blocksChanged = true
                    block.copy(style = updated)
                } else block
            } else block
        }
        if (sections == doc.sections && !blocksChanged) return doc
        return doc.copy(
            sections = sections.ifEmpty { doc.sections },
            blocks = blocks
        )
    }
}
