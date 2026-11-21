package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.editor.DocumentEditCommands
import com.tosin.docprocessor.domain.editor.DraftBlockKind
import com.tosin.docprocessor.domain.editor.HorizontalRulePolicy
import com.tosin.docprocessor.domain.editor.SectionEditPolicy
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Applies draft-block, horizontal-rule and page-setup edits.
 */
class BlockEditCommands(
    private val session: EditorSession,
    private val markIndexesForRefresh: () -> Unit
) {
    /** Identifies body elements that can host a horizontal rule. */
    private object MobileContentPolicyLike {
        fun isBody(element: DocumentElement): Boolean = when (element) {
            is DocumentElement.Paragraph,
            is DocumentElement.SectionHeader,
            is DocumentElement.Table,
            is DocumentElement.Image,
            is DocumentElement.HorizontalRule -> true

            else -> false
        }
    }

    fun insertDraftBlock(kind: DraftBlockKind, afterIndex: Int) {
        val elements = session.documentElements
        val next = when (kind) {
            DraftBlockKind.PARAGRAPH -> DocumentEditCommands.insertParagraph(elements, afterIndex)
            DraftBlockKind.HEADING -> DocumentEditCommands.insertHeading(elements, afterIndex)
            DraftBlockKind.LIST_ITEM -> DocumentEditCommands.insertListItem(elements, afterIndex)
            DraftBlockKind.TABLE -> DocumentEditCommands.insertTablePlaceholder(elements, afterIndex)
            DraftBlockKind.IMAGE,
            DraftBlockKind.OBJECT,
            DraftBlockKind.OTHER -> DocumentEditCommands.insertImagePlaceholder(elements, afterIndex)
        }
        session.applyDraftMutation(next, "insert ${kind.name.lowercase()}")
    }

    /** Inserts a horizontal rule after the active/selected block (WF-O4). */
    fun insertHorizontalRule() {
        if (!session.canEditBlocks()) return
        val anchorId = session._uiState.value.activeSelection?.elementId
            ?: session._uiState.value.activeEditingElementId
        val index = anchorId?.let { id -> session.documentElements.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 }
            ?: session.documentElements.indexOfLast { MobileContentPolicyLike.isBody(it) }
        if (index < 0) return
        val caret = session._uiState.value.activeSelection
            ?.takeIf { it.elementId == anchorId && it.collapsed }
            ?.let { it.end }
        val next = HorizontalRulePolicy.insert(session.documentElements, index, caret)
        session.applyMutation(next, "insert horizontal line", refreshOutline = true)
    }

    /** Current effective page-setup properties (first section or defaults). */
    fun pageSetupProperties(): SectionProperties =
        SectionEditPolicy.currentProperties(session.documentElements)
            ?: SectionEditPolicy.defaultProperties()

    /** Applies a page-setup transform to every section in one undo step. */
    fun updatePageSetup(transform: (SectionProperties) -> SectionProperties) {
        if (!session.canEditBlocks()) return
        val next = SectionEditPolicy.updateAll(session.documentElements, transform)
        session.applyMutation(next, "page setup", refreshOutline = true)
        // WF-L7: page geometry changes pagination, so generated indexes get a
        // deferred refresh once the next layout snapshot is available.
        if (session.exportAdapter.adapt(session.documentElements, session.parsedDocument).blocks
                .filterIsInstance<BlockNode.IndexBlock>().isNotEmpty()
        ) {
            markIndexesForRefresh()
        }
    }
}
