package com.tosin.docprocessor.domain.security.inspection

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument

/**
 * Document Inspector (WF-R8): scans a [ParsedDocument] for removable hidden
 * data categories and reports counts. Pure Kotlin, no Android types.
 */

enum class InspectionCategory {
    COMMENTS,
    REVISIONS,
    HIDDEN_TEXT,
    PERSONAL_METADATA,
    NOTES,
    CUSTOM_PROPERTIES
}

data class InspectionFinding(
    val category: InspectionCategory,
    val count: Int,
    val description: String
)

data class InspectionReport(val findings: List<InspectionFinding>) {
    val totalFindings: Int get() = findings.sumOf { it.count }
    fun count(category: InspectionCategory): Int =
        findings.firstOrNull { it.category == category }?.count ?: 0
}

object DocumentInspector {

    fun inspect(document: ParsedDocument): InspectionReport {
        val findings = mutableListOf<InspectionFinding>()

        val commentRefs = document.blocks.sumOf { block -> countCommentRefs(block) }
        val commentDefs = document.comments.size
        val commentTotal = commentRefs + commentDefs
        if (commentTotal > 0) {
            findings += InspectionFinding(
                InspectionCategory.COMMENTS, commentTotal,
                "$commentTotal comment(s)/reference(s)"
            )
        }

        val revisions = document.blocks.sumOf { countRevisions(it) }
        if (revisions > 0) {
            findings += InspectionFinding(
                InspectionCategory.REVISIONS, revisions,
                "$revisions tracked revision(s)/markup"
            )
        }

        val hidden = document.blocks.sumOf { countHiddenText(it) }
        if (hidden > 0) {
            findings += InspectionFinding(
                InspectionCategory.HIDDEN_TEXT, hidden,
                "$hidden hidden text run(s)"
            )
        }

        val meta = personalMetadataCount(document.metadata)
        if (meta > 0) {
            findings += InspectionFinding(
                InspectionCategory.PERSONAL_METADATA, meta,
                "$meta personal/document metadata field(s)"
            )
        }

        val notes = document.notes.size + document.noteMetadata.size
        if (notes > 0) {
            findings += InspectionFinding(
                InspectionCategory.NOTES, notes,
                "$notes footnote/endnote(s)"
            )
        }

        val customProps = document.opaqueParts.count { it.path.contains("custom", true) }
        if (customProps > 0) {
            findings += InspectionFinding(
                InspectionCategory.CUSTOM_PROPERTIES, customProps,
                "$customProps custom property part(s)"
            )
        }

        return InspectionReport(findings)
    }

    private fun countCommentRefs(block: BlockNode): Int = when (block) {
        is BlockNode.Paragraph -> block.inlines.count { it is InlineNode.CommentReference || it is InlineNode.CommentBoundary }
        is BlockNode.Heading -> block.inlines.count { it is InlineNode.CommentReference || it is InlineNode.CommentBoundary }
        is BlockNode.RevisionBlock -> block.blocks.sumOf { countCommentRefs(it) }
        is BlockNode.NoteBody -> block.blocks.sumOf { countCommentRefs(it) }
        else -> 0
    }

    private fun countRevisions(block: BlockNode): Int = when (block) {
        is BlockNode.RevisionBlock -> 1 + block.blocks.sumOf { countRevisions(it) }
        is BlockNode.Paragraph -> block.inlines.count { it is InlineNode.Revision }
        is BlockNode.Heading -> block.inlines.count { it is InlineNode.Revision }
        is BlockNode.NoteBody -> block.blocks.sumOf { countRevisions(it) }
        else -> 0
    }

    private fun countHiddenText(block: BlockNode): Int {
        fun hidden(inline: InlineNode): Boolean = when (inline) {
            is InlineNode.Text -> inline.style.hidden == true
            is InlineNode.Span -> inline.children.any { hidden(it) } || inline.style.hidden == true
            is InlineNode.Revision -> inline.children.any { hidden(it) }
            is InlineNode.Hyperlink -> inline.children.any { hidden(it) }
            else -> false
        }
        return when (block) {
            is BlockNode.Paragraph -> block.inlines.count { hidden(it) }
            is BlockNode.Heading -> block.inlines.count { hidden(it) }
            is BlockNode.RevisionBlock -> block.blocks.sumOf { countHiddenText(it) }
            is BlockNode.NoteBody -> block.blocks.sumOf { countHiddenText(it) }
            else -> 0
        }
    }

    private fun personalMetadataCount(meta: DocumentMetadata): Int {
        var n = 0
        if (!meta.creator.isNullOrBlank()) n++
        if (!meta.company.isNullOrBlank()) n++
        if (!meta.lastModifiedBy.isNullOrBlank()) n++
        if (!meta.revision.isNullOrBlank()) n++
        if (meta.category != null) n++
        return n
    }
}
