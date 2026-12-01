package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.TocEntry
import com.tosin.docprocessor.domain.editor.NoteEditPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for field-code validation, TOC generation and note editing
 * policies (WF-L series).
 */
class HeaderFooterFieldEvaluationPolicyTest {

    private fun paragraph(text: String) = BlockNode.Paragraph(
        inlines = listOf(InlineNode.Text(text))
    )

    // --- FieldCodePolicy (WF-L4) ---

    @Test
    fun `field code validation accepts and rejects instructions`() {
        assertTrue(FieldCodePolicy.validate("PAGE").ok)
        assertTrue(!FieldCodePolicy.validate("PAGE \\* MERGEFORMAT").ok)
        assertTrue(FieldCodePolicy.validate("""TOC \o "1-3" \h""").ok)
        assertTrue(!FieldCodePolicy.validate("""TOC \q "1-3"""").ok)
        assertTrue(FieldCodePolicy.validate("""STYLEREF "Heading 1"""").ok)
        assertTrue(FieldCodePolicy.validate("""DATE \@ "MMMM d, yyyy"""").ok)
        assertTrue(FieldCodePolicy.validate("CUSTOMFIELD").unsupported)
    }

    // --- TocGenerator (WF-L6) ---

    @Test
    fun `toc generator collects headings with levels and page numbers`() {
        val parsed = ParsedDocument(
            blocks = listOf(
                BlockNode.Heading(listOf(InlineNode.Text("Intro")), level = 1),
                paragraph("body"),
                BlockNode.Heading(listOf(InlineNode.Text("Details")), level = 2),
                BlockNode.Heading(listOf(InlineNode.Text("Hidden")), level = 5)
            )
        )
        val toc = TocGenerator.generate(
            parsed,
            pageNumberByHeading = { if (it.level == 1) 3 else 7 },
            minLevel = 1,
            maxLevel = 3
        )
        assertEquals(IndexKind.TABLE_OF_CONTENTS, toc.kind)
        assertEquals(2, toc.entries.size)
        assertEquals(
            TocEntry("Intro", level = 1, pageNumber = 3, anchorName = toc.entries[0].anchorName),
            toc.entries[0]
        )
        assertEquals("Details", toc.entries[1].text)
        assertTrue(toc.fieldInstruction!!.startsWith("TOC"))
    }

    // --- NoteEditPolicy (WF-L13/L14) ---

    @Test
    fun `note edit policy inserts and removes note bodies`() {
        val blocks = listOf(paragraph("body"))
        val inserted = NoteEditPolicy.insert(NoteKind.FOOTNOTE, "footnote text")
        val withBody = blocks + inserted.body
        val body = NoteEditPolicy.bodyOf(withBody, inserted.noteId)
        assertNotNull(body)
        assertEquals("footnote text", NoteEditPolicy.bodyText(body!!))
        val removed = NoteEditPolicy.removeBody(withBody, inserted.noteId)
        assertEquals(1, removed.size)
        assertNull(NoteEditPolicy.bodyOf(removed, inserted.noteId))
    }
}
