package com.tosin.docprocessor.ui.editor.screen

import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorScreenStateTest {

    @Test
    fun `all flags and pending targets start closed`() {
        val state = EditorScreenState()

        assertFalse(state.showMoreMenu)
        assertFalse(state.showFontSheet)
        assertFalse(state.showListSheet)
        assertFalse(state.showParagraphSheet)
        assertFalse(state.showDiagnostics)
        assertFalse(state.showRenameDialog)
        assertFalse(state.showInsertTableDialog)
        assertFalse(state.showSaveAsSheet)
        assertFalse(state.showExportSheet)
        assertFalse(state.showNavigationPane)
        assertFalse(state.showCompareSheet)
        assertFalse(state.showHeadersFootersSheet)
        assertFalse(state.showPageSetupSheet)
        assertFalse(state.showPrintSheet)
        assertFalse(state.showPdfSheet)
        assertFalse(state.showInsertSheet)
        assertNull(state.pendingSaveAsTarget)
        assertNull(state.pendingExportChoice)
        assertNull(state.pendingMoveTreeUri)
        assertNull(state.pendingReplaceImageId)
    }

    @Test
    fun `paragraph sheet starts closed and tracks its pending flag`() {
        val state = EditorScreenState()

        assertFalse(state.showParagraphSheet)
        state.showParagraphSheet = true
        assertTrue(state.showParagraphSheet)
        state.showParagraphSheet = false
        assertFalse(state.showParagraphSheet)
    }

    @Test
    fun `pending targets can be assigned and cleared`() {
        val state = EditorScreenState()

        state.pendingSaveAsTarget = DocumentOutputTarget.DOCX
        state.pendingExportChoice = ExportDocumentPolicy.ExportChoice.SAME_FORMAT
        state.pendingReplaceImageId = "image-1"

        assertEquals(DocumentOutputTarget.DOCX, state.pendingSaveAsTarget)
        assertEquals(ExportDocumentPolicy.ExportChoice.SAME_FORMAT, state.pendingExportChoice)
        assertEquals("image-1", state.pendingReplaceImageId)

        state.pendingSaveAsTarget = null
        state.pendingExportChoice = null
        state.pendingReplaceImageId = null

        assertNull(state.pendingSaveAsTarget)
        assertNull(state.pendingExportChoice)
        assertNull(state.pendingReplaceImageId)
    }
}
