package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.document.BlockTreeMapper
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.mailmerge.MailMergePolicy
import com.tosin.docprocessor.domain.mailmerge.MergeDataSource

/**
 * Inserts merge fields and applies non-destructive mail-merge previews.
 */
class MailMergeCommands(
    private val session: EditorSession,
    private val support: RichDocumentSupport
) {
    /** Inserts a merge field at the active paragraph (WF-L17). */
    fun insertMailMergeField(fieldName: String, displayText: String? = null) {
        val name = fieldName.trim()
        if (name.isEmpty()) return
        support.mutateRichDocument("insert merge field") { doc ->
            val node = InlineNode.MailMergeField(
                fieldName = name,
                displayText = displayText?.takeIf { it.isNotBlank() } ?: "«$name»"
            )
            val activeText = support.activeBlockText()
            val inserted = BlockTreeMapper.insertInlineInto(doc.blocks, { block ->
                val text = when (block) {
                    is BlockNode.Paragraph -> BlockTreeMapper.inlineText(block.inlines)
                    is BlockNode.Heading -> BlockTreeMapper.inlineText(block.inlines)
                    else -> null
                }
                text != null && text == activeText
            }, node)
            doc.copy(blocks = inserted ?: (doc.blocks + BlockNode.Paragraph(listOf(node))))
        }
    }

    /** Merge-field names available from the connected data source headers. */
    fun mergeFieldNames(): List<String> =
        session._uiState.value.mailMerge.dataSource?.headers ?: emptyList()

    /** Merge-field names authored in the document plus source headers. */
    fun documentMergeFieldNames(): List<String> {
        val names = mutableListOf<String>()
        fun visitInline(node: InlineNode) {
            when (node) {
                is InlineNode.MailMergeField -> if (node.fieldName !in names) names += node.fieldName
                is InlineNode.Span -> node.children.forEach(::visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(::visitInline)
                is InlineNode.Revision -> node.children.forEach(::visitInline)
                is InlineNode.ContentControl -> node.children.forEach(::visitInline)
                is InlineNode.Ruby -> {
                    node.base.forEach(::visitInline)
                    node.rubyText.forEach(::visitInline)
                }

                is InlineNode.Field -> node.result.forEach(::visitInline)
                else -> Unit
            }
        }

        fun visitBlock(block: BlockNode) {
            when (block) {
                is BlockNode.Paragraph -> block.inlines.forEach(::visitInline)
                is BlockNode.Heading -> block.inlines.forEach(::visitInline)
                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(::visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(::visitBlock)
                is BlockNode.Table -> {
                    block.caption.forEach(::visitInline)
                    block.rows.forEach { row -> row.cells.forEach { it.blocks.forEach(::visitBlock) } }
                }

                is BlockNode.Figure -> block.caption.forEach(::visitInline)
                is BlockNode.Equation -> block.caption.forEach(::visitInline)
                is BlockNode.TextBox -> block.blocks.forEach(::visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(::visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }
        session.exportAdapter.adapt(session.documentElements, session.parsedDocument).blocks.forEach(::visitBlock)
        return names
    }

    /** Applies merge record [recordIndex] as a non-destructive preview (WF-L17). */
    fun applyMergePreview(recordIndex: Int) {
        val source = session._uiState.value.mailMerge.dataSource ?: return
        val index = MailMergePolicy.clampRecordIndex(recordIndex, source)
        val record = source.records.getOrNull(index) ?: return
        support.mutateRichDocument("merge preview") { doc ->
            doc.copy(
                blocks = BlockTreeMapper.mapInlines(doc.blocks) { node ->
                    if (node is InlineNode.MailMergeField) {
                        node.copy(
                            displayText = record.valueFor(node.fieldName)
                                ?: "«${node.fieldName}»"
                        )
                    } else node
                }
            )
        }
        session._uiState.value = session._uiState.value.copy(
            mailMerge = session._uiState.value.mailMerge.copy(
                previewEnabled = true,
                selectedRecordIndex = index
            )
        )
    }

    /** Restores «field» placeholders after a merge preview (WF-L17). */
    fun clearMergePreview() {
        support.mutateRichDocument("clear merge preview") { doc ->
            doc.copy(
                blocks = BlockTreeMapper.mapInlines(doc.blocks) { node ->
                    if (node is InlineNode.MailMergeField && node.displayText?.startsWith("«") != true) {
                        node.copy(displayText = "«${node.fieldName}»")
                    } else node
                }
            )
        }
        session._uiState.value = session._uiState.value.copy(
            mailMerge = session._uiState.value.mailMerge.copy(previewEnabled = false)
        )
    }

    /** Connects a merge data source (CSV/TSV already parsed by the caller). */
    fun setMergeDataSource(source: MergeDataSource?) {
        session._uiState.value = session._uiState.value.copy(
            mailMerge = session._uiState.value.mailMerge.copy(
                dataSource = source,
                selectedRecordIndex = 0,
                previewEnabled = false,
                errorMessage = null
            )
        )
    }
}
