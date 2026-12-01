package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * Deterministic text rendering of a [ParseResult] used by the RTF parity corpus
 * test. The dump deliberately covers structure, styles (via data-class
 * `toString`) and diagnostics so a refactor that changes any observable output
 * fails the golden comparison.
 */
internal object RtfParityDump {

    fun dump(result: ParseResult): String = buildString {
        val doc = result.document
        appendLine("format=${doc.sourceFormat}")
        appendLine("compatibility=${result.compatibility}")
        appendLine("sourceMimeType=${result.sourceMimeType}")
        appendLine("metadata=${doc.metadata}")
        appendLine("settings=${doc.settings}")
        doc.blocks.forEach { appendBlock(it, 0) }
        doc.sections.forEach { appendLine("section=$it") }
        doc.headerFooters.forEach { story ->
            appendLine("story=${story.kind}/${story.variant}")
            story.blocks.forEach { appendBlock(it, 1) }
        }
        doc.comments.toSortedMap().forEach { (id, comment) ->
            appendLine("comment=$id author=${comment.author} text=${comment.text}")
            comment.blocks.forEach { appendBlock(it, 1) }
        }
        doc.notes.toSortedMap().forEach { (id, body) ->
            appendLine("note=$id")
            appendBlock(body, 1)
        }
        doc.resources.toSortedMap().forEach { (id, resource) ->
            appendLine("resource=$id mime=${resource.mimeType} hash=${resource.contentHash}")
        }
        appendLine("styles.paragraph=${doc.styles.paragraphStyles.keys.sorted()}")
        appendLine("styles.text=${doc.styles.textStyles.keys.sorted()}")
        appendLine("styles.list=${doc.styles.listStyles.keys.sorted()}")
        appendLine("outline=${doc.outline}")
        appendLine("diagnostics=")
        result.diagnostics.forEach { appendDiagnostic(it) }
    }

    private fun StringBuilder.appendDiagnostic(diagnostic: ParseDiagnostic) {
        appendLine(
            "  ${diagnostic.severity}|${diagnostic.code}|${diagnostic.construct}|" +
                diagnostic.message
        )
    }

    private fun StringBuilder.appendBlock(block: BlockNode, depth: Int) {
        val pad = "  ".repeat(depth)
        when (block) {
            is BlockNode.Paragraph -> {
                appendLine("${pad}Paragraph(style=${block.style}, marker=${block.listMarker})")
                block.inlines.forEach { appendInline(it, depth + 1) }
            }

            is BlockNode.Heading -> {
                appendLine("${pad}Heading(level=${block.level}, style=${block.style})")
                block.inlines.forEach { appendInline(it, depth + 1) }
            }

            is BlockNode.Table -> {
                appendLine("${pad}Table(style=${block.style}, columns=${block.gridColumns})")
                block.rows.forEach { row ->
                    row.cells.forEach { cell ->
                        appendLine("${pad}  Cell(style=${cell.style})")
                        cell.blocks.forEach { appendBlock(it, depth + 2) }
                    }
                }
            }

            is BlockNode.SectionBreak -> appendLine("${pad}SectionBreak(${block.style})")

            is BlockNode.NoteBody -> {
                appendLine("${pad}NoteBody(kind=${block.kind}, id=${block.noteId})")
                block.blocks.forEach { appendBlock(it, depth + 1) }
            }

            else -> appendLine("$pad${block}")
        }
    }

    private fun StringBuilder.appendInline(inline: InlineNode, depth: Int) {
        val pad = "  ".repeat(depth)
        when (inline) {
            is InlineNode.Text -> appendLine("${pad}Text('${inline.text}', ${inline.style})")
            is InlineNode.Span -> {
                appendLine("${pad}Span(${inline.style})")
                inline.children.forEach { appendInline(it, depth + 1) }
            }

            is InlineNode.Hyperlink -> {
                appendLine("${pad}Hyperlink(target=${inline.target}, anchor=${inline.anchorName})")
                inline.children.forEach { appendInline(it, depth + 1) }
            }

            is InlineNode.Field -> {
                appendLine(
                    "${pad}Field(kind=${inline.kind}, instruction=${inline.instruction}, " +
                        "simple=${inline.isSimple}, locked=${inline.locked}, " +
                        "args=${inline.arguments})"
                )
                inline.result.forEach { appendInline(it, depth + 1) }
            }

            is InlineNode.Drawing -> appendLine(
                "${pad}Drawing(resource=${inline.resourceId}, alt=${inline.altText})"
            )

            is InlineNode.NoteReference -> appendLine(
                "${pad}NoteReference(${inline.kind}, ${inline.referenceId})"
            )

            is InlineNode.CommentReference -> appendLine(
                "${pad}CommentReference(${inline.commentId})"
            )

            else -> appendLine("$pad$inline")
        }
    }
}
