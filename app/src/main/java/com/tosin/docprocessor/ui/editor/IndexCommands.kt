package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.document.BibliographyGenerator
import com.tosin.docprocessor.domain.document.BlockTreeMapper
import com.tosin.docprocessor.domain.document.IndexGenerator
import com.tosin.docprocessor.domain.document.ReferenceAnchorPolicy
import com.tosin.docprocessor.domain.document.TofGenerator
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.IndexEntry
import com.tosin.docprocessor.domain.document.model.IndexKind

/**
 * Generates and refreshes tables of contents, tables of figures and indexes.
 */
class IndexCommands(
    private val session: EditorSession,
    private val support: RichDocumentSupport,
    private val selectedPlainText: () -> String?
) {
    /** Inserts a generated TOC at the caret block (or document start) (WF-L6). */
    fun insertTableOfContents() {
        support.mutateRichDocument("insert table of contents") { doc ->
            val anchored = doc.copy(blocks = ReferenceAnchorPolicy.ensureAnchors(doc.blocks))
            val toc = support.generateToc(anchored)
            val blocks = anchored.blocks
                .filterNot { it is BlockNode.IndexBlock && it.kind == IndexKind.TABLE_OF_CONTENTS }
                .toMutableList()
            val matchIndex = support.blockIndexForText(blocks, support.activeBlockText())
            val insertAt = if (matchIndex >= 0) matchIndex + 1 else 0
            blocks.add(insertAt, toc)
            anchored.copy(blocks = blocks)
        }
    }

    /** Regenerates the existing TOC in place, or inserts one (WF-L7). */
    fun updateTableOfContents() {
        val hasToc = session.exportAdapter.adapt(session.documentElements, session.parsedDocument).blocks
            .filterIsInstance<BlockNode.IndexBlock>()
            .any { it.kind == IndexKind.TABLE_OF_CONTENTS }
        if (!hasToc) {
            insertTableOfContents()
            return
        }
        support.mutateRichDocument("update table of contents") { doc ->
            val anchored = doc.copy(blocks = ReferenceAnchorPolicy.ensureAnchors(doc.blocks))
            val toc = support.generateToc(anchored)
            var replaced = false
            val blocks = anchored.blocks.map { block ->
                if (!replaced && block is BlockNode.IndexBlock &&
                    block.kind == IndexKind.TABLE_OF_CONTENTS
                ) {
                    replaced = true
                    toc
                } else block
            }
            anchored.copy(blocks = blocks)
        }
    }

    /** Inserts (or replaces) a table of figures/tables/equations (WF-L9). */
    fun insertTableOf(kind: IndexKind) {
        support.mutateRichDocument("insert ${kind.name.lowercase().replace('_', ' ')}") { doc ->
            val anchored = doc.copy(blocks = ReferenceAnchorPolicy.ensureAnchors(doc.blocks))
            val (figures, tables, equations) = TofGenerator.collect(anchored.blocks)
            val anchorPages = support.anchorPageNumbers()
            val generated = TofGenerator.generate(
                figures = figures,
                tables = tables,
                equations = equations,
                pageNumberByAnchor = { anchor -> anchorPages[anchor] }
            )
            val wanted = generated.firstOrNull { it.kind == kind }
                ?: run {
                    val (title, instr) = when (kind) {
                        IndexKind.TABLE_OF_FIGURES -> "Table of Figures" to "TOC \\c \"Figure\" \\h"
                        IndexKind.TABLE_OF_TABLES -> "Table of Tables" to "TOC \\c \"Table\" \\h"
                        else -> "Table of Equations" to "TOC \\c \"Equation\" \\h"
                    }
                    BlockNode.IndexBlock(kind = kind, title = title, fieldInstruction = instr)
                }
            val blocks = anchored.blocks
                .filterNot { it is BlockNode.IndexBlock && it.kind == kind }
                .toMutableList()
            val matchIndex = support.blockIndexForText(blocks, support.activeBlockText())
            blocks.add(if (matchIndex >= 0) matchIndex + 1 else blocks.size, wanted)
            anchored.copy(blocks = blocks)
        }
    }

    fun indexMarkCount(): Int =
        support.markedIndexEntries.size + support.markedIndexEntries.sumOf { it.subEntries.size }

    /** Toggles an index mark for [text] (selection text when null) (WF-L10). */
    fun toggleIndexMark(text: String? = null): Boolean {
        val entryText = text?.takeIf { it.isNotBlank() } ?: selectedPlainText()?.trim()
            ?: return false
        val existing = support.markedIndexEntries.indexOfFirst { it.text.equals(entryText, true) }
        if (existing >= 0) {
            support.markedIndexEntries.removeAt(existing)
        } else {
            support.markedIndexEntries += IndexEntry(
                id = java.util.UUID.randomUUID().toString(),
                text = entryText
            )
        }
        return true
    }

    fun indexEntries(): List<IndexEntry> = support.markedIndexEntries.toList()

    /** Regenerates the alphabetical index block (WF-L10). */
    fun updateIndex() {
        val marks = support.markedIndexEntries.toList()
        support.mutateRichDocument("update index") { doc ->
            val anchorPages = support.anchorPageNumbers()
            val index = IndexGenerator.generate(
                markedEntries = marks,
                pageNumberByAnchor = { anchor -> anchor?.let { anchorPages[it] } }
            )
            val blocks = doc.blocks
                .filterNot { it is BlockNode.IndexBlock && it.kind == IndexKind.ALPHABETICAL }
                .toMutableList()
            blocks.add(blocks.size, index)
            doc.copy(blocks = blocks)
        }
    }

    /** Regenerates the bibliography from all citations (WF-L16). */
    fun updateBibliography() {
        support.mutateRichDocument("update bibliography") { doc ->
            val anchorPages = support.anchorPageNumbers()
            val bibliography = BibliographyGenerator.generate(
                citations = BibliographyGenerator.collectCitations(doc.blocks),
                pageNumberByAnchor = { anchor -> anchorPages[anchor] }
            )
            val blocks = doc.blocks
                .filterNot { it is BlockNode.IndexBlock && it.kind == IndexKind.BIBLIOGRAPHY }
                .toMutableList()
            blocks.add(blocks.size, bibliography)
            doc.copy(blocks = blocks)
        }
    }

}
