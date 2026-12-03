package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.style.SectionStyle

/**
 * Pure-Kotlin policy for rich section/page break transactions.
 *
 * Insert/delete reuse the generic rich block operations; update and
 * page↔section conversion go through [UpdateRichSectionBreak] and
 * [UpdateRichBreak] so break identity stays anchored to the source node.
 */
object RichBreakPolicy {

    fun insertPageBreak(
        store: RichDocumentStore,
        afterBlockId: StableNodeId? = null
    ): DocumentEditResult = commit(
        store,
        "break-page-insert",
        "Insert page break",
        InsertRichBlock(block = BlockNode.PageBreak(), afterBlockId = afterBlockId)
    )

    fun insertSectionBreak(
        store: RichDocumentStore,
        sectionStyle: SectionStyle,
        afterBlockId: StableNodeId? = null
    ): DocumentEditResult = commit(
        store,
        "break-section-insert-${sectionStyle.index}",
        "Insert section break",
        InsertRichBlock(
            block = BlockNode.SectionBreak(style = sectionStyle),
            afterBlockId = afterBlockId
        )
    )

    fun deleteBreak(
        store: RichDocumentStore,
        blockId: StableNodeId
    ): DocumentEditResult = commit(
        store,
        "break-delete-${blockId.value}",
        "Delete break",
        DeleteRichBlock(blockId = blockId)
    )

    /** Update type (`nextPage`/`continuous`/`oddPage`/`evenPage`), page-number start/format, header/footer variants. */
    fun updateSectionBreak(
        store: RichDocumentStore,
        blockId: StableNodeId,
        style: SectionStyle
    ): DocumentEditResult = commit(
        store,
        "break-section-update-${blockId.value}",
        "Update section break",
        UpdateRichSectionBreak(blockId = blockId, style = style)
    )

    fun convertToPageBreak(
        store: RichDocumentStore,
        blockId: StableNodeId
    ): DocumentEditResult = commit(
        store,
        "break-convert-page-${blockId.value}",
        "Convert to page break",
        UpdateRichBreak(blockId = blockId, replacement = BlockNode.PageBreak())
    )

    fun convertToSectionBreak(
        store: RichDocumentStore,
        blockId: StableNodeId,
        sectionStyle: SectionStyle
    ): DocumentEditResult = commit(
        store,
        "break-convert-section-${blockId.value}",
        "Convert to section break",
        UpdateRichBreak(
            blockId = blockId,
            replacement = BlockNode.SectionBreak(style = sectionStyle)
        )
    )

    private fun commit(
        store: RichDocumentStore,
        idSuffix: String,
        label: String,
        operation: DocumentOperation
    ): DocumentEditResult = store.commit(
        DocumentTransaction(
            id = TransactionId("rich-$idSuffix-${System.nanoTime()}"),
            revisionBefore = store.revision,
            label = label,
            operations = listOf(operation)
        )
    )
}
