package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.SelectionGranularityPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Selection tracking, plain-text extraction, delete, select-all and granularity. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelSelectionTest : EditorViewModelTestSupport() {

    // --- Selection actions (WF-C4) ---

    @Test
    fun `selectedPlainText returns covered range of paragraph`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 0, 5))

        assertEquals("Hello", viewModel.selectedPlainText())
        Unit
    }

    @Test
    fun `selectedPlainText returns null for collapsed or missing selection`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)

        assertNull(viewModel.selectedPlainText())
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 3, 3))
        assertNull(viewModel.selectedPlainText())
        Unit
    }

    @Test
    fun `deleteActiveSelection removes range and requests caret focus`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 6, 11))

        viewModel.deleteActiveSelection()

        assertEquals("Hello ", paragraphText(viewModel.documentElements[0]))
        val caret = viewModel.uiState.value.activeSelection!!
        assertTrue(caret.collapsed)
        assertEquals(6, caret.min)
        assertEquals(paragraph.id, viewModel.uiState.value.pendingFocusElementId)
        assertEquals(6, viewModel.uiState.value.pendingFocusOffset)
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        Unit
    }

    @Test
    fun `deleteActiveSelection removes heading range and refreshes outline`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val header = viewModel.documentElements[1] as DocumentElement.SectionHeader
        viewModel.setActiveSelection(DocumentSelection(header.id, 0, 3))

        viewModel.deleteActiveSelection()

        assertEquals("ding", (viewModel.documentElements[1] as DocumentElement.SectionHeader).text)
        assertTrue(viewModel.uiState.value.outline.none { it.text == "Heading" })
        Unit
    }

    @Test
    fun `deleteActiveSelection merges survivors of a cross-block range`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0]
        val heading = viewModel.documentElements[1]
        viewModel.setActiveSelection(
            DocumentSelection.Parts(
                listOf(
                    DocumentSelection.Range(paragraph.id, 6, 11),
                    DocumentSelection.Range(
                        heading.id, 0, 4, DocumentSelection.Kind.HEADING_TEXT
                    )
                )
            )
        )

        viewModel.deleteActiveSelection()

        val survivor = viewModel.documentElements.single()
        assertTrue(survivor is DocumentElement.Paragraph)
        assertEquals("Hello ing", paragraphText(survivor))
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        Unit
    }

    @Test
    fun `selection commands are ignored in preview mode`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 0, 5))

        viewModel.deleteActiveSelection()
        viewModel.pastePlainText("x")

        assertEquals("Hello world", paragraphText(viewModel.documentElements[0]))
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
        Unit
    }

    @Test
    fun `requestSelectAll selects whole document body`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()

        viewModel.requestSelectAll()

        val selection = viewModel.uiState.value.activeSelection
        assertNotNull(selection)
        val elementIds = when (selection) {
            is DocumentSelection.Range -> listOf(selection.elementId)
            is DocumentSelection.Parts -> selection.parts.map { it.elementId }
            null -> emptyList()
        }
        assertEquals(
            viewModel.documentElements.filter {
                it is DocumentElement.Paragraph || it is DocumentElement.SectionHeader
            }.map { it.id },
            elementIds
        )

        viewModel.consumeSelectAllRequest()
        assertNull(viewModel.uiState.value.pendingSelectAllElementId)
        Unit
    }

    // --- Selection actions (WF-C11–C15) ---

    @Test
    fun `expandSelectionTo word expands caret to word boundaries`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 8, 8))

        viewModel.expandSelectionTo(SelectionGranularityPolicy.Granularity.WORD)

        assertEquals(DocumentSelection.Range(paragraph.id, 6, 11), viewModel.uiState.value.activeSelection)
        Unit
    }

    @Test
    fun `expandSelectionTo paragraph selects whole block`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 2, 2))

        viewModel.expandSelectionTo(SelectionGranularityPolicy.Granularity.PARAGRAPH)

        assertEquals(
            DocumentSelection.Range(paragraph.id, 0, 11),
            viewModel.uiState.value.activeSelection
        )
        Unit
    }

    @Test
    fun `expandSelectionTo all selects every text block`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()

        viewModel.expandSelectionTo(SelectionGranularityPolicy.Granularity.ALL)

        val selection = viewModel.uiState.value.activeSelection
        assertTrue(selection is DocumentSelection.Parts)
        assertEquals(2, (selection as DocumentSelection.Parts).parts.size)
        Unit
    }

    @Test
    fun `focusCaretAt sets caret focus request and document selection`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val heading = viewModel.documentElements[1]

        viewModel.focusCaretAt(heading.id, 3, DocumentSelection.Kind.HEADING_TEXT)

        val state = viewModel.uiState.value
        assertEquals(heading.id, state.activeEditingElementId)
        assertEquals(heading.id, state.pendingFocusElementId)
        assertEquals(3, state.pendingFocusOffset)
        assertEquals(
            DocumentSelection.Range(heading.id, 3, 3, DocumentSelection.Kind.HEADING_TEXT),
            state.activeSelection
        )
        Unit
    }

    @Test
    fun `setActiveSelection follows first part without clearing selection`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val first = viewModel.documentElements[0]
        val heading = viewModel.documentElements[1]
        val selection = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range(first.id, 2, 5),
                DocumentSelection.Range(
                    heading.id, 0, 3, DocumentSelection.Kind.HEADING_TEXT
                )
            )
        )

        viewModel.setActiveSelection(selection)

        assertEquals(first.id, viewModel.uiState.value.activeEditingElementId)
        assertEquals(selection, viewModel.uiState.value.activeSelection)
        Unit
    }
}
