package com.tosin.docprocessor.ui.home.screen

import android.net.FakeUri
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.ui.home.HomeDocumentItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM coverage for the UI-local Home state holder. */
class HomeScreenStateTest {

    private fun item(uri: String = "content://test/a.docx") = HomeDocumentItem(
        uri = uri,
        name = "a.docx",
        mimeType = MimeTypes.DOCX,
        lastOpened = 1L,
        lastModified = null
    )

    @Test
    fun `all sheet flags and pending actions start empty`() {
        val state = HomeScreenState()
        assertNull(state.selectedDocument)
        assertFalse(state.showSortSheet)
        assertFalse(state.showCreateSheet)
        assertFalse(state.showExportSheet)
        assertNull(state.renamingItem)
        assertNull(state.pendingCopyItem)
        assertNull(state.pendingMoveItem)
        assertNull(state.pendingMoveTreeUri)
        assertNull(state.pendingExportItem)
        assertNull(state.pendingExportChoice)
    }

    @Test
    fun `selected document tracks assignment and clear`() {
        val state = HomeScreenState()
        val doc = item()
        state.selectedDocument = doc
        assertSame(doc, state.selectedDocument)
        state.selectedDocument = null
        assertNull(state.selectedDocument)
    }

    @Test
    fun `sheet flags toggle independently`() {
        val state = HomeScreenState()
        state.showSortSheet = true
        state.showCreateSheet = true
        state.showExportSheet = true
        assertTrue(state.showSortSheet)
        assertTrue(state.showCreateSheet)
        assertTrue(state.showExportSheet)
        state.showSortSheet = false
        assertFalse(state.showSortSheet)
        assertTrue(state.showCreateSheet)
    }

    @Test
    fun `pending copy and rename items are tracked`() {
        val state = HomeScreenState()
        val doc = item()
        state.pendingCopyItem = doc
        state.renamingItem = doc
        assertSame(doc, state.pendingCopyItem)
        assertSame(doc, state.renamingItem)
        state.pendingCopyItem = null
        state.renamingItem = null
        assertNull(state.pendingCopyItem)
        assertNull(state.renamingItem)
    }

    @Test
    fun `pending move item and tree uri are tracked and cleared together`() {
        val state = HomeScreenState()
        val doc = item()
        val tree = FakeUri("content://test/tree")
        state.pendingMoveItem = doc
        state.pendingMoveTreeUri = tree
        assertSame(doc, state.pendingMoveItem)
        assertEquals(tree, state.pendingMoveTreeUri)
        state.pendingMoveTreeUri = null
        state.pendingMoveItem = null
        assertNull(state.pendingMoveTreeUri)
        assertNull(state.pendingMoveItem)
    }

    @Test
    fun `pending export item and choice are tracked`() {
        val state = HomeScreenState()
        val doc = item()
        state.pendingExportItem = doc
        state.pendingExportChoice = ExportDocumentPolicy.ExportChoice.DOCX
        assertSame(doc, state.pendingExportItem)
        assertEquals(ExportDocumentPolicy.ExportChoice.DOCX, state.pendingExportChoice)
        state.pendingExportItem = null
        state.pendingExportChoice = null
        assertNull(state.pendingExportItem)
        assertNull(state.pendingExportChoice)
    }
}
