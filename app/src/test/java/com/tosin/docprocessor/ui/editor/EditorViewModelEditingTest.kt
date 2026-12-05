package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.BlockTreeMapper
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import com.tosin.docprocessor.domain.editor.DocumentBreakPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotSame
import org.junit.Test

/** Paragraph/section mutations, fragment edits and block break/merge commands. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelEditingTest : EditorViewModelTestSupport() {

    // --- Mutation guards (WF-B6/B8) ---

    @Test
    fun `updateParagraph is ignored in preview mode`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        assertEquals(EditorMode.PREVIEW, viewModel.uiState.value.editorMode)

        viewModel.updateParagraph(0, AnnotatedString("Changed"))

        assertEquals("Hello world", paragraphText(viewModel.documentElements[0]))
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
        Unit
    }

    @Test
    fun `updateParagraph marks dirty and updates content in edit mode`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()

        viewModel.updateParagraph(0, AnnotatedString("Edited"))

        assertEquals("Edited", paragraphText(viewModel.documentElements[0]))
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        Unit
    }

    @Test
    fun `updateParagraph ignores non-paragraph elements and bad indices`() = runBlocking {
        val repository = FakeDocumentRepository()
        val viewModel = createViewModel(repository)
        openDocument(viewModel)
        viewModel.enterEditMode()

        viewModel.updateParagraph(99, AnnotatedString("Nope"))
        assertEquals("Hello world", paragraphText(viewModel.documentElements[0]))
        Unit
    }

    @Test
    fun `updateSectionHeader updates header text in edit mode`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val header = viewModel.documentElements[1] as DocumentElement.SectionHeader

        viewModel.updateSectionHeader(1, "New heading")

        val updated = viewModel.documentElements[1] as DocumentElement.SectionHeader
        assertEquals("New heading", updated.text)
        assertEquals(header.id, updated.id)
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        Unit
    }

    @Test
    fun `updateSectionHeader is ignored in preview mode`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)

        viewModel.updateSectionHeader(1, "Sneaky")

        assertEquals("Heading", (viewModel.documentElements[1] as DocumentElement.SectionHeader).text)
        Unit
    }

    // --- Fragment edits (WF-B8) ---

    @Test
    fun `updateParagraphFragment merges prefix suffix and replacement`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph

        // "Hello world": replace chars 6..11 ("world") with "there".
        viewModel.updateParagraphFragment(
            logicalId = paragraph.id,
            fragmentIndex = 0,
            isFragment = true,
            charStart = 6,
            charEnd = 11,
            updatedFragmentContent = AnnotatedString("there")
        )

        assertEquals("Hello there", paragraphText(viewModel.documentElements[0]))
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        Unit
    }

    @Test
    fun `updateParagraphFragment ignores unknown element id`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()

        viewModel.updateParagraphFragment(
            logicalId = "missing",
            fragmentIndex = 0,
            isFragment = true,
            charStart = 0,
            charEnd = 5,
            updatedFragmentContent = AnnotatedString("changed")
        )

        assertEquals("Hello world", paragraphText(viewModel.documentElements[0]))
        Unit
    }

    @Test
    fun `updateParagraphFragment non-fragment delegates to full update`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph

        viewModel.updateParagraphFragment(
            logicalId = paragraph.id,
            fragmentIndex = 0,
            isFragment = false,
            charStart = 0,
            charEnd = 0,
            updatedFragmentContent = AnnotatedString("Whole new text")
        )

        assertEquals("Whole new text", paragraphText(viewModel.documentElements[0]))
        Unit
    }

    // --- Block editing commands (WF-C4/C7/C9/C10) ---

    @Test
    fun `splitBlockAtCaret splits paragraph and requests focus on new block`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph

        viewModel.splitBlockAtCaret(paragraph.id, 6)

        assertEquals(3, viewModel.documentElements.size)
        assertEquals("Hello ", paragraphText(viewModel.documentElements[0]))
        assertEquals("world", paragraphText(viewModel.documentElements[1]))
        val focused = viewModel.documentElements[1] as DocumentElement.Paragraph
        assertEquals(focused.id, viewModel.uiState.value.pendingFocusElementId)
        assertEquals(focused.id, viewModel.uiState.value.activeEditingElementId)
        assertEquals(0, viewModel.uiState.value.pendingFocusOffset)
        Unit
    }

    @Test
    fun `splitBlockAtCaret keeps heading level`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()

        viewModel.splitBlockAtCaret("h1", 3)

        val second = viewModel.documentElements[2] as DocumentElement.SectionHeader
        assertEquals(1, second.level)
        assertEquals("ding", second.text)
        Unit
    }

    @Test
    fun `mergeBlockBackward joins heading into previous paragraph`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()

        viewModel.mergeBlockBackward("h1")

        assertEquals(1, viewModel.documentElements.size)
        val merged = viewModel.documentElements[0] as DocumentElement.Paragraph
        assertEquals("Hello worldHeading", paragraphText(merged))
        assertEquals(merged.id, viewModel.uiState.value.pendingFocusElementId)
        assertEquals(11, viewModel.uiState.value.pendingFocusOffset)
        Unit
    }

    @Test
    fun `insertBreak splits at caret and inserts page break`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 3, 3))

        viewModel.insertBreak(DocumentBreakPolicy.BreakKind.PAGE)

        assertEquals(4, viewModel.documentElements.size)
        assertEquals("Hel", paragraphText(viewModel.documentElements[0]))
        assertTrue(viewModel.documentElements[1] is DocumentElement.PageBreak)
        assertEquals("lo world", paragraphText(viewModel.documentElements[2]))
        Unit
    }

    @Test
    fun `leaving edit mode clears active selection and pending focus`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 1, 2))
        viewModel.splitBlockAtCaret(paragraph.id, 6)

        viewModel.toggleEditorMode()

        assertEquals(EditorMode.PREVIEW, viewModel.uiState.value.editorMode)
        assertNull(viewModel.uiState.value.activeSelection)
        assertNull(viewModel.uiState.value.pendingFocusElementId)
        Unit
    }

    @Test
    fun `projected in-place edit preserves untouched rich blocks`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        val session = viewModel.session
        // A rich list block projects to flat list-labelled paragraph elements;
        // a whole-list adapt would flatten the ListBlock back into marker
        // paragraphs on the next commit.
        session.replaceRichDocument(
            ParsedDocument(
                sourceFormat = SourceFormat.DOCX,
                blocks = listOf(
                    BlockNode.ListBlock(
                        kind = ListKind.UNORDERED,
                        style = ListStyle(),
                        items = listOf(
                            BlockNode.ListItem(
                                blocks = listOf(
                                    BlockNode.Paragraph(
                                        inlines = listOf(InlineNode.Text("item"))
                                    )
                                ),
                                marker = ListMarker(
                                    text = "•", level = 0, ordered = false
                                )
                            )
                        )
                    ),
                    BlockNode.Paragraph(inlines = listOf(InlineNode.Text("tail")))
                )
            )
        )
        val before = session.richDocumentStore.document
        assertTrue(before.blocks[0] is BlockNode.ListBlock)

        // In-place text edit on the trailing paragraph through the migration
        // gateway; the diff path must install only that block's conversion.
        val elements = session.documentElements
        val tailIndex = elements.indexOfLast {
            it is DocumentElement.Paragraph
        }
        val tail = elements[tailIndex] as DocumentElement.Paragraph
        val modified = elements.mapIndexed { index, element ->
            if (index == tailIndex) {
                tail.copy(spans = tail.spans + TextSpan("!"))
            } else element
        }
        assertTrue(session.commitProjectedTransform("edit tail", modified))

        val after = session.richDocumentStore.document
        assertEquals(2, after.blocks.size)
        assertTrue(after.blocks[0] is BlockNode.ListBlock)
        assertNotSame(before.blocks[1], after.blocks[1])
        assertEquals(
            "tail!",
            BlockTreeMapper.inlineText(
                (after.blocks[1] as BlockNode.Paragraph).inlines
            )
        )
    }

    @Test
    fun `projected structural edit still uses whole-list adapt`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        val session = viewModel.session
        val elements = session.documentElements
        val modified = elements + DocumentElement.Paragraph(
            spans = listOf(TextSpan("appended"))
        )
        assertTrue(session.commitProjectedTransform("append", modified))
        assertEquals(
            "appended",
            paragraphText(session.documentElements.last())
        )
    }

    // --- TODO10A A.6: typing bursts coalesce into one undo step ---

    @Test
    fun `typing burst on one element coalesces into a single undo step`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()

        viewModel.updateParagraph(0, AnnotatedString("Hello world!"))
        viewModel.updateParagraph(0, AnnotatedString("Hello world!!"))
        viewModel.updateParagraph(0, AnnotatedString("Hello world!!!"))

        viewModel.undo()

        assertEquals("Hello world", paragraphText(viewModel.documentElements[0]))
        Unit
    }

    @Test
    fun `edits on different elements stay separate undo steps`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()

        viewModel.updateParagraph(0, AnnotatedString("Changed paragraph"))
        viewModel.updateSectionHeader(1, "Changed heading")

        viewModel.undo()
        assertEquals(
            "Heading",
            (viewModel.documentElements[1] as DocumentElement.SectionHeader).text
        )

        viewModel.undo()
        assertEquals("Hello world", paragraphText(viewModel.documentElements[0]))
        Unit
    }
}
