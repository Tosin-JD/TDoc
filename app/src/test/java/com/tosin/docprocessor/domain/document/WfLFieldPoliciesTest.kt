package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CrossReferenceKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-L3–L5, L12, L16/L17 field-node policy coverage. */
class WfLFieldPoliciesTest {

    private fun text(value: String) = InlineNode.Text(value)

    private fun para(vararg inlines: InlineNode) =
        BlockNode.Paragraph(inlines.toList())

    private fun pageField(result: String = "1", locked: Boolean = false) = InlineNode.Field(
        kind = "PAGE",
        instruction = "PAGE",
        result = listOf(text(result)),
        locked = locked
    )

    private fun fieldResultText(field: InlineNode.Field): String =
        BlockTreeMapper.inlineText(field.result)

    // ---- WF-L3: update all fields ----

    @Test
    fun `updateAllFields reevaluates unlocked fields and keeps locked results`() {
        val blocks = listOf(
            para(pageField(result = "stale")),
            para(pageField(result = "keep-me", locked = true)),
            para(
                InlineNode.Field(
                    kind = "UNKNOWN",
                    instruction = "MACRO foo",
                    result = listOf(text("cached"))
                )
            )
        )
        val context = FieldEvaluator.FieldContext(
            pageNumber = 7, pageCount = 9, date = "2026-01-01"
        )
        val updated = FieldNodePolicy.updateAllFields(blocks, context)
        val fields = FieldNodePolicy.fieldsOf(updated).map { it.second }

        assertEquals("7", fieldResultText(fields[0]))
        assertEquals("keep-me", fieldResultText(fields[1]))
        assertEquals("cached", fieldResultText(fields[2]))
    }

    // ---- WF-L4/L5: descriptors, update, lock, shading ----

    @Test
    fun `descriptors and updateField address fields by document order`() {
        val blocks = listOf(
            para(text("a "), pageField(result = "1")),
            BlockNode.Heading(
                inlines = listOf(
                    InlineNode.Field(
                        kind = "NUMPAGES",
                        instruction = "NUMPAGES",
                        result = listOf(text("3"))
                    )
                ),
                level = 1
            )
        )
        val descriptors = FieldNodePolicy.descriptors(blocks)
        assertEquals(2, descriptors.size)
        assertEquals(0, descriptors[0].ordinal)
        assertEquals("PAGE", descriptors[0].kind)

        val updated = FieldNodePolicy.updateField(blocks, 1) { field ->
            field.copy(shading = "#ff0000", locked = true)
        }
        val fields = FieldNodePolicy.fieldsOf(updated).map { it.second }
        assertTrue(fields[1].locked)
        assertEquals("#ff0000", fields[1].shading)
        assertEquals("PAGE", fields[0].kind)
    }

    // ---- WF-L12/L16/L17: normalizing imported fields ----

    @Test
    fun `normalizeDynamicFields converts mergefield ref and citation`() {
        val blocks = listOf(
            para(
                InlineNode.Field(
                    kind = "MERGEFIELD",
                    instruction = " MERGEFIELD FirstName ",
                    result = listOf(text("Ada"))
                ),
                text(" "),
                InlineNode.Field(
                    kind = "REF",
                    instruction = " REF h-intro-0 ",
                    result = listOf(text("Introduction"))
                ),
                text(" "),
                InlineNode.Field(
                    kind = "CITATION",
                    instruction = " CITATION Smith2020 ",
                    result = listOf(text("(Smith 2020)"))
                ),
                text(" "),
                pageField(result = "4")
            )
        )
        val normalized = FieldNodePolicy.normalizeDynamicFields(blocks)
        val inlines = (normalized[0] as BlockNode.Paragraph).inlines

        val merge = inlines.filterIsInstance<InlineNode.MailMergeField>().single()
        assertEquals("FirstName", merge.fieldName)
        assertEquals("Ada", merge.displayText)

        val reference = inlines.filterIsInstance<InlineNode.CrossReference>().single()
        assertEquals(CrossReferenceKind.BOOKMARK, reference.referenceKind)
        assertEquals("h-intro-0", reference.targetAnchor)
        assertEquals("Introduction", reference.text)
        assertFalse(reference.includesPageNumber)

        val citation = inlines.filterIsInstance<InlineNode.Citation>().single()
        assertEquals("Smith2020", citation.sourceKey)
        assertEquals("(Smith 2020)", citation.text)

        // PAGE stays a generic field.
        assertTrue(inlines.any { it is InlineNode.Field && it.kind == "PAGE" })
    }

    @Test
    fun `normalizeDynamicFields maps PAGEREF to page-numbered reference`() {
        val blocks = listOf(
            para(
                InlineNode.Field(
                    kind = "PAGEREF",
                    instruction = " PAGEREF h-intro-0 ",
                    result = listOf(text("2"))
                )
            )
        )
        val inlines = (FieldNodePolicy.normalizeDynamicFields(blocks)[0] as BlockNode.Paragraph).inlines
        val ref = inlines.filterIsInstance<InlineNode.CrossReference>().single()
        assertTrue(ref.includesPageNumber)
    }

    // ---- WF-L4: field code validation ----

    @Test
    fun `FieldCodePolicy validates supported grammars`() {
        assertTrue(FieldCodePolicy.validate("PAGE", "PAGE").ok)
        assertFalse(FieldCodePolicy.validate("PAGE 3", "PAGE").ok)
        assertTrue(FieldCodePolicy.validate("STYLEREF \"Heading 1\"", "STYLEREF").ok)
        assertFalse(FieldCodePolicy.validate("STYLEREF Heading1", "STYLEREF").ok)
        assertTrue(FieldCodePolicy.validate("DATE \\@ \"yyyy-MM-dd\"", "DATE").ok)
        assertTrue(FieldCodePolicy.validate("TOC \\o \"1-3\" \\h \\z \\u", "TOC").ok)
        assertFalse(FieldCodePolicy.validate("TOC \\q \"x\"", "TOC").ok)
        // Recognised but limited-support kinds warn rather than fail.
        val merge = FieldCodePolicy.validate("MERGEFIELD FirstName", "MERGEFIELD")
        assertTrue(merge.ok)
        assertTrue(merge.unsupported)
    }

    // ---- WF-L13/L14/L15: note blocks ----

    @Test
    fun `note bodies and separators survive tree mapping`() {
        val blocks = listOf(
            para(text("body"), InlineNode.NoteReference(NoteKind.FOOTNOTE, "fn-1")),
            BlockNode.NoteSeparator(NoteKind.FOOTNOTE),
            BlockNode.NoteBody(
                kind = NoteKind.FOOTNOTE,
                noteId = "fn-1",
                blocks = listOf(para(text("note text")))
            )
        )
        // mapInlines must reach into note bodies.
        val mapped = BlockTreeMapper.mapInlines(blocks) { node ->
            if (node is InlineNode.Text && node.text == "note text") text("edited") else node
        }
        val body = mapped[2] as BlockNode.NoteBody
        assertEquals(
            "edited", BlockTreeMapper.inlineText(
                (body.blocks[0] as BlockNode.Paragraph).inlines
            )
        )
        // removeInlines reaches note references in body paragraphs.
        val removed = BlockTreeMapper.removeInlines(blocks) { node ->
            node is InlineNode.NoteReference
        }
        val paraInlines = (removed[0] as BlockNode.Paragraph).inlines
        assertTrue(paraInlines.none { it is InlineNode.NoteReference })
        assertTrue(paraInlines.any { it is InlineNode.Text && it.text == "body" })
    }
}
