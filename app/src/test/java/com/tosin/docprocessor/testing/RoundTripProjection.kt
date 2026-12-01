package com.tosin.docprocessor.testing

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/**
 * A deliberately small, normalised view of [ParsedDocument] used by fidelity
 * tests. Volatile data (timestamps, generated relationship ids, diagnostic
 * prose) is excluded so that a diff describes *semantic* loss only.
 */
data class RoundTripProjection(
    val texts: List<String> = emptyList(),
    val formats: List<String> = emptyList(),
    val structure: List<String> = emptyList(),
    val styleIds: List<String> = emptyList(),
    val resources: List<String> = emptyList(),
    val headerFooters: List<String> = emptyList(),
    val comments: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
    val opaqueParts: List<String> = emptyList(),
    val packageParts: List<String> = emptyList(),
    val diagnostics: List<String> = emptyList()
) {
    companion object {
        fun of(result: ParseResult): RoundTripProjection = of(
            result.document,
            packageParts = result.packageInventory.entries.map { it.path },
            diagnostics = result.diagnostics
        )

        fun of(
            document: ParsedDocument,
            packageParts: Collection<String> = emptySet(),
            diagnostics: Collection<ParseDiagnostic> = document.diagnostics
        ): RoundTripProjection = RoundTripProjection(
            texts = document.blocks.flatMap(::textsOf),
            formats = document.blocks.flatMap(::formatsOf),
            structure = document.blocks.flatMap(::structureOf),
            styleIds = (
                    document.styles.paragraphStyles.keys +
                            document.styles.textStyles.keys +
                            document.styles.listStyles.keys +
                            document.blocks.flatMap(::styleIdsOf)
                    ).distinct().sorted(),
            resources = document.resources.keys.sorted(),
            headerFooters = document.headerFooters.map { story ->
                "${story.kind}/${story.variant}/${story.blocks.size}/${story.sectionIndices.sorted()}"
            }.sorted(),
            comments = document.comments.values.map { comment ->
                "${comment.id}|${comment.author.orEmpty()}|${comment.text}"
            }.sorted(),
            notes = document.notes.values.map { note ->
                "${note.javaClass.simpleName}|${textsOf(note).joinToString("")}"
            }.sorted(),
            opaqueParts = document.opaqueParts.map { it.path }.sorted(),
            packageParts = packageParts.distinct().sorted(),
            diagnostics = diagnostics.map(::normaliseDiagnostic).sorted()
        )

        private fun normaliseDiagnostic(diagnostic: ParseDiagnostic): String =
            "${diagnostic.severity}|${diagnostic.code ?: "-"}|${diagnostic.construct ?: "-"}"

        private fun textsOf(block: BlockNode): List<String> = when (block) {
            is BlockNode.Paragraph -> block.inlines.flatMap(::textsOf)
            is BlockNode.Heading -> block.inlines.flatMap(::textsOf)
            is BlockNode.ListBlock -> block.items.flatMap { item ->
                listOfNotNull(item.marker?.text) + item.blocks.flatMap(::textsOf)
            }

            is BlockNode.ListItem -> listOfNotNull(block.marker?.text) + block.blocks.flatMap(::textsOf)
            is BlockNode.Table -> block.rows.flatMap { row ->
                row.cells.flatMap { cell -> cell.blocks.flatMap(::textsOf) }
            }

            is BlockNode.TableRow -> block.cells.flatMap { cell -> cell.blocks.flatMap(::textsOf) }
            is BlockNode.TableCell -> block.blocks.flatMap(::textsOf)
            is BlockNode.Figure -> block.caption.flatMap(::textsOf)
            is BlockNode.TextBox -> block.blocks.flatMap(::textsOf)
            is BlockNode.RevisionBlock -> block.blocks.flatMap(::textsOf)
            is BlockNode.NoteBody -> block.blocks.flatMap(::textsOf)
            is BlockNode.WordArt -> listOf(block.text)
            is BlockNode.Media -> listOfNotNull(block.caption)
            else -> emptyList()
        }

        private fun textsOf(inline: InlineNode): List<String> = when (inline) {
            is InlineNode.Text -> listOf(inline.text)
            is InlineNode.Span -> inline.children.flatMap(::textsOf)
            is InlineNode.Hyperlink -> inline.children.flatMap(::textsOf)
            is InlineNode.Revision -> inline.children.flatMap(::textsOf)
            is InlineNode.ContentControl -> inline.children.flatMap(::textsOf)
            is InlineNode.Field -> inline.result.flatMap(::textsOf)
            is InlineNode.Ruby -> (inline.base + inline.rubyText).flatMap(::textsOf)
            is InlineNode.TextBox -> inline.blocks.flatMap(::textsOf)
            is InlineNode.Shape -> listOfNotNull(inline.text)
            else -> emptyList()
        }

        private fun formatsOf(block: BlockNode): List<String> = when (block) {
            is BlockNode.Paragraph ->
                listOf("paragraph:${block.style.styleId.orEmpty()}") + block.inlines.flatMap(::formatsOf)

            is BlockNode.Heading ->
                listOf("heading:${block.level}:${block.style.styleId.orEmpty()}") + block.inlines.flatMap(::formatsOf)

            is BlockNode.ListBlock -> block.items.flatMap { it.blocks.flatMap(::formatsOf) }
            is BlockNode.ListItem -> block.blocks.flatMap(::formatsOf)
            is BlockNode.Table -> block.rows.flatMap { row ->
                row.cells.flatMap { cell -> cell.blocks.flatMap(::formatsOf) }
            }

            is BlockNode.TableRow -> block.cells.flatMap { cell -> cell.blocks.flatMap(::formatsOf) }
            is BlockNode.TableCell -> block.blocks.flatMap(::formatsOf)
            is BlockNode.Figure -> block.caption.flatMap(::formatsOf)
            is BlockNode.TextBox -> block.blocks.flatMap(::formatsOf)
            is BlockNode.RevisionBlock -> block.blocks.flatMap(::formatsOf)
            is BlockNode.NoteBody -> block.blocks.flatMap(::formatsOf)
            else -> emptyList()
        }

        private fun formatsOf(inline: InlineNode): List<String> = when (inline) {
            is InlineNode.Text -> listOf("run:${signatureOf(inline.style)}")
            is InlineNode.Span ->
                listOf("span:${signatureOf(inline.style)}") + inline.children.flatMap(::formatsOf)

            is InlineNode.Hyperlink ->
                listOf("link:${inline.target.orEmpty()}") + inline.children.flatMap(::formatsOf)

            is InlineNode.Revision -> inline.children.flatMap(::formatsOf)
            is InlineNode.ContentControl -> inline.children.flatMap(::formatsOf)
            is InlineNode.Field ->
                listOf("field:${inline.kind.orEmpty()}:${inline.instruction.trim()}") +
                        inline.result.flatMap(::formatsOf)

            is InlineNode.Break -> listOf("break:${inline.kind}")
            is InlineNode.Tab -> listOf("tab")
            is InlineNode.Ruby -> (inline.base + inline.rubyText).flatMap(::formatsOf)
            is InlineNode.TextBox -> inline.blocks.flatMap(::formatsOf)
            else -> emptyList()
        }

        private fun signatureOf(style: TextStyle): String = buildList {
            style.fontAscii?.let { add("font=$it") }
            style.fontSizePoints?.let { add("size=$it") }
            style.bold?.let { add("bold=$it") }
            style.italic?.let { add("italic=$it") }
            style.underline?.let { add("underline=$it") }
            style.strike?.let { add("strike=$it") }
            style.color?.let { add("color=$it") }
            style.highlight?.let { add("highlight=$it") }
            style.characterStyleId?.let { add("charStyle=$it") }
        }.sorted().joinToString(",")

        private fun structureOf(block: BlockNode): List<String> {
            val self = when (block) {
                is BlockNode.Paragraph -> "P${block.listMarker?.let { ":list(${it.numId},${it.level})" }.orEmpty()}"
                is BlockNode.Heading -> "H${block.level}"
                is BlockNode.ListBlock -> "List(${block.kind},${block.items.size})"
                is BlockNode.ListItem -> "Item(${block.marker?.level ?: -1})"
                is BlockNode.Table ->
                    "Table(${block.rows.size}x${block.rows.firstOrNull()?.cells?.size ?: 0}," +
                            "header=${block.rows.count { it.isHeader }},grid=${block.gridColumns.size})"

                is BlockNode.TableRow -> "Row(${block.cells.size},header=${block.isHeader})"
                is BlockNode.TableCell ->
                    "Cell(span=${block.style.gridSpan},merge=${block.style.verticalMerge})"

                is BlockNode.Figure ->
                    "Figure(${block.resourceId},${block.altText},${block.frameStyle.anchor}," +
                            "${block.frameStyle.wrapStyle},${block.frameStyle.rotationDegrees})"

                is BlockNode.SectionBreak ->
                    "Section(${block.style.index},${block.style.page.orientation}," +
                            "${block.style.page.widthPoints},${block.style.page.heightPoints}," +
                            "first=${block.style.hasDifferentFirstPage},even=${block.style.hasDifferentEvenOdd})"

                is BlockNode.PageBreak -> "PageBreak"
                is BlockNode.RevisionBlock -> "Revision(${block.kind},${block.author})"
                is BlockNode.NoteBody -> "Note(${block.kind},${block.noteId})"
                is BlockNode.TextBox -> "TextBox"
                is BlockNode.Opaque -> "Opaque(${block.node.localName})"
                else -> block::class.simpleName ?: "Unknown"
            }
            val children = when (block) {
                is BlockNode.ListBlock -> block.items.flatMap(::structureOf)
                is BlockNode.ListItem -> block.blocks.flatMap(::structureOf)
                is BlockNode.Table -> block.rows.flatMap(::structureOf)
                is BlockNode.TableRow -> block.cells.flatMap(::structureOf)
                is BlockNode.TableCell -> block.blocks.flatMap(::structureOf)
                is BlockNode.TextBox -> block.blocks.flatMap(::structureOf)
                is BlockNode.RevisionBlock -> block.blocks.flatMap(::structureOf)
                is BlockNode.NoteBody -> block.blocks.flatMap(::structureOf)
                else -> emptyList()
            }
            return listOf(self) + children
        }

        private fun styleIdsOf(block: BlockNode): List<String> = when (block) {
            is BlockNode.Paragraph -> listOfNotNull(block.style.styleId) + block.inlines.flatMap(::styleIdsOf)
            is BlockNode.Heading -> listOfNotNull(block.style.styleId) + block.inlines.flatMap(::styleIdsOf)
            is BlockNode.ListBlock -> block.style.styleId?.let { listOf(it) } ?: emptyList()
            is BlockNode.ListItem -> block.blocks.flatMap(::styleIdsOf)
            is BlockNode.Table -> listOfNotNull(block.style.styleId) + block.rows.flatMap(::styleIdsOf)
            is BlockNode.TableRow -> block.cells.flatMap(::styleIdsOf)
            is BlockNode.TableCell -> block.blocks.flatMap(::styleIdsOf)
            is BlockNode.TextBox -> block.blocks.flatMap(::styleIdsOf)
            is BlockNode.RevisionBlock -> block.blocks.flatMap(::styleIdsOf)
            is BlockNode.NoteBody -> block.blocks.flatMap(::styleIdsOf)
            else -> emptyList()
        }

        private fun styleIdsOf(inline: InlineNode): List<String> = when (inline) {
            is InlineNode.Text -> listOfNotNull(inline.style.characterStyleId)
            is InlineNode.Span -> listOfNotNull(inline.style.characterStyleId) + inline.children.flatMap(::styleIdsOf)
            is InlineNode.Hyperlink -> inline.children.flatMap(::styleIdsOf)
            is InlineNode.Revision -> inline.children.flatMap(::styleIdsOf)
            is InlineNode.Field -> inline.result.flatMap(::styleIdsOf)
            else -> emptyList()
        }
    }
}
