package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain-text paste and rich clipboard copy/cut payloads with no-op guards. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelClipboardTest : EditorViewModelTestSupport() {

    @Test
    fun `pastePlainText replaces selection and lands caret after insert`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 6, 11))

        viewModel.pastePlainText("there")

        assertEquals("Hello there", paragraphText(viewModel.documentElements[0]))
        val caret = viewModel.uiState.value.activeSelection!!
        assertTrue(caret.collapsed)
        assertEquals(11, caret.min)
        assertEquals(paragraph.id, viewModel.uiState.value.pendingFocusElementId)
        Unit
    }

    @Test
    fun `pastePlainText inserts at collapsed caret and normalizes newlines`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 5, 5))

        viewModel.pastePlainText("!\nnew")

        assertEquals("Hello!\nnew world", paragraphText(viewModel.documentElements[0]))
        assertEquals(10, viewModel.uiState.value.activeSelection!!.min)
        Unit
    }

    @Test
    fun `pastePlainText works on heading`() = runBlocking {
        val viewModel = createViewModel()
        openDocument(viewModel)
        viewModel.enterEditMode()
        val header = viewModel.documentElements[1] as DocumentElement.SectionHeader
        viewModel.setActiveSelection(DocumentSelection(header.id, 0, 0, DocumentSelection.Kind.HEADING_TEXT))

        viewModel.pastePlainText("Big ")

        assertEquals("Big Heading", (viewModel.documentElements[1] as DocumentElement.SectionHeader).text)
        Unit
    }

    @Test
    fun `copySelection writes rich payload to clipboard`() = runBlocking {
        val clipboard = RecordingClipboardGateway()
        val viewModel = createViewModel(clipboardGateway = clipboard)
        openDocument(viewModel)
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 0, 5))

        viewModel.copySelection()

        assertEquals("Hello", clipboard.lastPayload?.plainText)
        assertTrue(clipboard.lastPayload!!.html.contains("<p>Hello</p>"))
        Unit
    }

    @Test
    fun `copySelection serializes a range spanning paragraph and heading`() = runBlocking {
        val clipboard = RecordingClipboardGateway()
        val viewModel = createViewModel(clipboardGateway = clipboard)
        openDocument(viewModel)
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

        viewModel.copySelection()

        assertEquals("world\nHead", clipboard.lastPayload?.plainText)
        assertTrue(clipboard.lastPayload!!.html.contains("<p>world</p>"))
        assertTrue(clipboard.lastPayload!!.html.contains("<h1>Head</h1>"))
        Unit
    }

    @Test
    fun `copySelection is a no-op for collapsed selection`() = runBlocking {
        val clipboard = RecordingClipboardGateway()
        val viewModel = createViewModel(clipboardGateway = clipboard)
        openDocument(viewModel)
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 2, 2))

        viewModel.copySelection()

        assertNull(clipboard.lastPayload)
        Unit
    }

    @Test
    fun `cutSelection copies then deletes and places caret`() = runBlocking {
        val clipboard = RecordingClipboardGateway()
        val viewModel = createViewModel(clipboardGateway = clipboard)
        openDocument(viewModel)
        viewModel.enterEditMode()
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 6, 11))

        viewModel.cutSelection()

        assertEquals("world", clipboard.lastPayload?.plainText)
        assertEquals("Hello ", paragraphText(viewModel.documentElements[0]))
        val caret = viewModel.uiState.value.activeSelection!!
        assertTrue(caret.collapsed)
        assertEquals(6, caret.min)
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        Unit
    }

    @Test
    fun `cutSelection is ignored outside edit mode`() = runBlocking {
        val clipboard = RecordingClipboardGateway()
        val viewModel = createViewModel(clipboardGateway = clipboard)
        openDocument(viewModel)
        val paragraph = viewModel.documentElements[0] as DocumentElement.Paragraph
        viewModel.setActiveSelection(DocumentSelection(paragraph.id, 0, 5))

        viewModel.cutSelection()

        assertNull(clipboard.lastPayload)
        assertEquals("Hello world", paragraphText(viewModel.documentElements[0]))
        Unit
    }
}
