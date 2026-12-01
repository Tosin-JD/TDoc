package com.tosin.docprocessor.data.parser.common

import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CrossReferenceKind
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.NoteMetadata
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.TocEntry
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WF-L round-trip coverage: rich inline/block nodes must survive the flat
 * [DocumentElement] projection used by the editor (TODOL3–TODOL17).
 */
class LegacyElementAdapterWfLTest {

    private fun text(value: String) = InlineNode.Text(value)

    private fun sampleDocument(): ParsedDocument = ParsedDocument(
        blocks = listOf(
            BlockNode.Paragraph(
                listOf(
                    InlineNode.MailMergeField(fieldName = "FirstName", displayText = "Ada"),
                    text(" "),
                    InlineNode.CrossReference(
                        referenceKind = CrossReferenceKind.HEADING,
                        targetAnchor = "h-intro-0",
                        text = "Introduction",
                        includesPageNumber = true,
                        includeHyperlink = true
                    ),
                    text(" "),
                    InlineNode.Citation(
                        sourceId = "s1", sourceKey = "Smith2020", text = "(Smith 2020)"
                    ),
                    text(" "),
                    InlineNode.Field(
                        kind = "PAGE", instruction = "PAGE",
                        result = listOf(text("2")), shading = "#ffff00"
                    ),
                    text(" "),
                    InlineNode.NoteReference(NoteKind.FOOTNOTE, "fn-1")
                )
            ),
            BlockNode.Heading(
                inlines = listOf(text("Introduction")),
                level = 1,
                anchorName = "h-intro-0"
            ),
            BlockNode.IndexBlock(
                kind = IndexKind.TABLE_OF_CONTENTS,
                title = "Table of Contents",
                entries = listOf(
                    TocEntry(text = "Introduction", level = 1, pageNumber = 2, anchorName = "h-intro-0")
                ),
                fieldInstruction = "TOC \\o \"1-3\" \\h \\z \\u"
            ),
            BlockNode.NoteSeparator(NoteKind.FOOTNOTE)
        ),
        notes = mapOf(
            "fn-1" to BlockNode.NoteBody(
                kind = NoteKind.FOOTNOTE,
                noteId = "fn-1",
                blocks = listOf(BlockNode.Paragraph(listOf(text("note body"))))
            )
        ),
        noteMetadata = mapOf(
            "fn-1" to NoteMetadata(kind = NoteKind.FOOTNOTE, noteId = "fn-1")
        )
    )

    @Test
    fun `rich inline and block nodes survive the flat round trip`() {
        val doc = sampleDocument()
        val elements = LegacyElementAdapter().adapt(doc)
        val exported = LegacyDocumentExportAdapter().adapt(elements, doc)

        // The IndexBlock projects entry lines for display but exports once.
        assertEquals(1, exported.blocks.count { it is BlockNode.IndexBlock })
        val toc = exported.blocks.filterIsInstance<BlockNode.IndexBlock>().single()
        assertEquals(IndexKind.TABLE_OF_CONTENTS, toc.kind)
        assertEquals("TOC \\o \"1-3\" \\h \\z \\u", toc.fieldInstruction)
        assertEquals("Introduction", toc.entries.single().text)
        assertEquals("h-intro-0", toc.entries.single().anchorName)

        // Specialised inline nodes are preserved verbatim.
        val paragraph = exported.blocks.filterIsInstance<BlockNode.Paragraph>()
            .first { block ->
                block.inlines.any { it is InlineNode.MailMergeField }
            }
        val inlines = paragraph.inlines
        val merge = inlines.filterIsInstance<InlineNode.MailMergeField>().single()
        assertEquals("FirstName", merge.fieldName)
        assertEquals("Ada", merge.displayText)

        val reference = inlines.filterIsInstance<InlineNode.CrossReference>().single()
        assertEquals(CrossReferenceKind.HEADING, reference.referenceKind)
        assertEquals("h-intro-0", reference.targetAnchor)
        assertTrue(reference.includeHyperlink)

        val citation = inlines.filterIsInstance<InlineNode.Citation>().single()
        assertEquals("Smith2020", citation.sourceKey)

        val field = inlines.filterIsInstance<InlineNode.Field>().single()
        assertEquals("PAGE", field.kind)
        assertEquals("#ffff00", field.shading)

        val noteRef = inlines.filterIsInstance<InlineNode.NoteReference>().single()
        assertEquals(NoteKind.FOOTNOTE, noteRef.kind)
        assertEquals("fn-1", noteRef.referenceId)

        // Heading anchor and note separator survive.
        val heading = exported.blocks.filterIsInstance<BlockNode.Heading>().single()
        assertEquals("h-intro-0", heading.anchorName)
        assertTrue(exported.blocks.any { it is BlockNode.NoteSeparator })

        // The note body round-trips through the notes map.
        val noteBody = exported.notes["fn-1"] as? BlockNode.NoteBody
        assertEquals("note body", BlockTreeMapperForTest.plainText(noteBody!!))
    }

    @Test
    fun `field code display projects instructions instead of results`() {
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(
                        InlineNode.Field(
                            kind = "PAGE", instruction = "PAGE",
                            result = listOf(text("2"))
                        )
                    )
                )
            )
        )
        val adapter = LegacyElementAdapter()
        val normal = adapter.adapt(doc).filterIsInstance<DocumentElement.Paragraph>().single()
        assertEquals("2", normal.spans.joinToString("") { it.text })

        val codes = adapter.adapt(doc, showFieldCodes = true)
            .filterIsInstance<DocumentElement.Paragraph>().single()
        assertEquals("{ PAGE }", codes.spans.joinToString("") { it.text })
        // richInline still carries the field so export is unaffected.
        assertTrue(codes.spans.single().richInline is InlineNode.Field)
    }

    @Test
    fun `imported mergefield ref and citation fields normalise on projection`() {
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(
                        InlineNode.Field(
                            kind = "MERGEFIELD",
                            instruction = " MERGEFIELD FirstName ",
                            result = listOf(text("Ada"))
                        ),
                        InlineNode.Field(
                            kind = "REF",
                            instruction = " REF h-x-0 ",
                            result = listOf(text("Target"))
                        ),
                        InlineNode.Field(
                            kind = "CITATION",
                            instruction = " CITATION Key1 ",
                            result = listOf(text("(Key1)"))
                        )
                    )
                )
            )
        )
        val elements = LegacyElementAdapter().adapt(doc)
        val exported = LegacyDocumentExportAdapter().adapt(elements, doc)
        val inlines = (exported.blocks.single() as BlockNode.Paragraph).inlines
        assertTrue(inlines.any { it is InlineNode.MailMergeField && it.fieldName == "FirstName" })
        assertTrue(inlines.any { it is InlineNode.CrossReference && it.targetAnchor == "h-x-0" })
        assertTrue(inlines.any { it is InlineNode.Citation && it.sourceKey == "Key1" })
    }

    @Test
    fun `note references display sequential numbers per kind`() {
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(
                        InlineNode.NoteReference(NoteKind.FOOTNOTE, "a"),
                        InlineNode.NoteReference(NoteKind.FOOTNOTE, "b"),
                        InlineNode.NoteReference(NoteKind.ENDNOTE, "c")
                    )
                )
            ),
            notes = mapOf(
                "a" to BlockNode.NoteBody(NoteKind.FOOTNOTE, "a", listOf(BlockNode.Paragraph(listOf(text("A"))))),
                "b" to BlockNode.NoteBody(NoteKind.FOOTNOTE, "b", listOf(BlockNode.Paragraph(listOf(text("B"))))),
                "c" to BlockNode.NoteBody(NoteKind.ENDNOTE, "c", listOf(BlockNode.Paragraph(listOf(text("C")))))
            )
        )
        val paragraph = LegacyElementAdapter().adapt(doc)
            .filterIsInstance<DocumentElement.Paragraph>().single()
        val texts = paragraph.spans.map { it.text }
        assertEquals(listOf("1", "2", "1"), texts)
        assertTrue(paragraph.spans.all { it.isSuperscript })
        assertTrue(paragraph.spans.all { it.richInline is InlineNode.NoteReference })
    }

    /** Tiny local helper so the test does not depend on mapper internals. */
    private object BlockTreeMapperForTest {
        fun plainText(body: BlockNode.NoteBody): String =
            body.blocks.filterIsInstance<BlockNode.Paragraph>()
                .flatMap { it.inlines }
                .filterIsInstance<InlineNode.Text>()
                .joinToString("") { it.text }
    }
}
