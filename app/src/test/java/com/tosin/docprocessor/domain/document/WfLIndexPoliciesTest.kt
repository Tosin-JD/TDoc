package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.IndexEntry
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-L6–L10, L12, L16 index and reference generation coverage. */
class WfLIndexPoliciesTest {

    private fun text(value: String) = InlineNode.Text(value)

    private fun para(vararg inlines: InlineNode) =
        BlockNode.Paragraph(inlines.toList())

    // ---- WF-L8/L12: anchors ----

    @Test
    fun `ensureAnchors assigns stable anchors and preserves existing`() {
        val blocks = listOf(
            BlockNode.Heading(inlines = listOf(text("Intro")), level = 1),
            BlockNode.Heading(
                inlines = listOf(text("Existing")),
                level = 2,
                anchorName = "custom-anchor"
            ),
            BlockNode.Figure(caption = listOf(text("Figure 1: Chart"))),
            BlockNode.Table(
                caption = listOf(text("Table 1: Data")),
                rows = listOf(
                    BlockNode.TableRow(
                        cells = listOf(
                            BlockNode.TableCell(
                                blocks = listOf(
                                    BlockNode.Figure(caption = listOf(text("Nested")))
                                )
                            )
                        )
                    )
                )
            ),
            BlockNode.Equation(linear = "x^2", caption = listOf(text("Equation 1")))
        )
        val anchored = ReferenceAnchorPolicy.ensureAnchors(blocks)
        val headings = anchored.filterIsInstance<BlockNode.Heading>()
        assertEquals("h-intro-0", headings[0].anchorName)
        assertEquals("custom-anchor", headings[1].anchorName)
        assertEquals("fig-0", (anchored[2] as BlockNode.Figure).anchorName)
        assertEquals("tbl-0", (anchored[3] as BlockNode.Table).anchorName)
        assertEquals("eq-0", (anchored[4] as BlockNode.Equation).anchorName)

        // Nested figure inside the table cell is numbered too.
        val nested = (anchored[3] as BlockNode.Table).rows[0].cells[0].blocks[0]
                as BlockNode.Figure
        assertEquals("fig-1", nested.anchorName)
    }

    // ---- WF-L6–L8: TOC ----

    @Test
    fun `TocGenerator produces entries with page numbers and anchors`() {
        val blocks = ReferenceAnchorPolicy.ensureAnchors(
            listOf(
                BlockNode.Heading(inlines = listOf(text("Alpha")), level = 1),
                BlockNode.Heading(inlines = listOf(text("Beta")), level = 2)
            )
        )
        val toc = TocGenerator.generate(
            parsed = ParsedDocument(blocks = blocks),
            pageNumberByHeading = { heading ->
                if (BlockTreeMapper.inlineText(heading.inlines) == "Alpha") 3 else 4
            }
        )
        assertEquals(IndexKind.TABLE_OF_CONTENTS, toc.kind)
        assertEquals(2, toc.entries.size)
        assertEquals("Alpha", toc.entries[0].text)
        assertEquals(1, toc.entries[0].level)
        assertEquals(3, toc.entries[0].pageNumber)
        assertEquals("h-alpha-0", toc.entries[0].anchorName)
        assertEquals("Beta", toc.entries[1].text)
        assertTrue(toc.fieldInstruction!!.startsWith("TOC"))
    }

    // ---- WF-L9: tables of figures/tables/equations ----

    @Test
    fun `TofGenerator collects captioned blocks per kind`() {
        val blocks = ReferenceAnchorPolicy.ensureAnchors(
            listOf(
                BlockNode.Figure(caption = listOf(text("Figure 1: Chart"))),
                BlockNode.Figure(), // no caption -> skipped
                BlockNode.Table(caption = listOf(text("Table 1: Data")), rows = emptyList()),
                BlockNode.Equation(linear = "x", caption = listOf(text("Equation 1: Pythagoras")))
            )
        )
        val (figures, tables, equations) = TofGenerator.collect(blocks)
        // Only captioned blocks are collected.
        assertEquals(1, figures.size)
        assertEquals(1, tables.size)
        assertEquals(1, equations.size)

        val generated = TofGenerator.generate(
            figures = figures, tables = tables, equations = equations,
            pageNumberByAnchor = { 5 }
        )
        val kinds = generated.map { it.kind }.toSet()
        assertTrue(IndexKind.TABLE_OF_FIGURES in kinds)
        assertTrue(IndexKind.TABLE_OF_TABLES in kinds)
        assertTrue(IndexKind.TABLE_OF_EQUATIONS in kinds)
        val figBlock = generated.first { it.kind == IndexKind.TABLE_OF_FIGURES }
        assertEquals(1, figBlock.entries.size)
        assertEquals("Figure 1: Chart", figBlock.entries[0].text)
        assertEquals(5, figBlock.entries[0].pageNumber)
        assertEquals("fig-0", figBlock.entries[0].anchorName)
    }

    // ---- WF-L10: alphabetical index ----

    @Test
    fun `IndexGenerator sorts entries and resolves page numbers`() {
        val entries = listOf(
            IndexEntry(id = "2", text = "zebra", pageNumber = 9),
            IndexEntry(
                id = "1", text = "apple",
                subEntries = listOf(IndexEntry(id = "1a", text = "red", anchorName = "a1"))
            )
        )
        val index = IndexGenerator.generate(
            markedEntries = entries,
            pageNumberByAnchor = { if (it == "a1") 4 else null }
        )
        assertEquals(IndexKind.ALPHABETICAL, index.kind)
        assertEquals(listOf("apple", "zebra"), index.entries.map { it.text })
        assertEquals("red", index.entries[0].subEntries[0].text)
        assertEquals(4, index.entries[0].subEntries[0].pageNumber)
        assertEquals(9, index.entries[1].pageNumber)
    }

    // ---- WF-L16: bibliography ----

    @Test
    fun `BibliographyGenerator collects citations in first-citation order`() {
        val blocks = listOf(
            para(
                InlineNode.Citation(sourceId = "s1", sourceKey = "Smith2020", text = "Smith (2020)"),
                text(" and "),
                InlineNode.Citation(sourceId = "s2", sourceKey = "Jones2021", text = "Jones (2021)"),
                text(" again "),
                InlineNode.Citation(sourceId = "s1", sourceKey = "Smith2020", text = "Smith (2020)")
            )
        )
        val citations = BibliographyGenerator.collectCitations(blocks)
        assertEquals(3, citations.size)
        val bib = BibliographyGenerator.generate(citations) { 8 }
        assertEquals(IndexKind.BIBLIOGRAPHY, bib.kind)
        assertEquals(listOf("Smith (2020)", "Jones (2021)"), bib.entries.map { it.text })
        assertEquals(8, bib.entries[0].pageNumber)
    }
}
