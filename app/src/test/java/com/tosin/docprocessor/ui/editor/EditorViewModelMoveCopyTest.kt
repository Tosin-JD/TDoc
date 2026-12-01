package com.tosin.docprocessor.ui.editor

import android.net.FakeUri
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** Coverage for `EditorViewModel.moveCurrentDocument` and `copyCurrentDocument`. */
class EditorViewModelMoveCopyTest : EditorViewModelTestSupport() {

    @Test
    fun `moveCurrentDocument updates current uri`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.moveCurrentDocument(FakeUri("content://tree/dest"))
        awaitCondition { repository.moveCalls == 1 }
        awaitCondition { events.any { it.startsWith("Moved to") } }

        assertEquals("content://tree/dest", repository.movedToTree)
        assertEquals(FakeUri("content://test/moved/moved.docx"), viewModel.currentDocumentUri.value)
        job.cancel()
        Unit
    }

    @Test
    fun `copyCurrentDocument keeps editor on original and adds recent`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val dao = FileActionFakeRecentFileDao()
        val viewModel = fileActionViewModel(repository, dao)
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.copyCurrentDocument(FakeUri("content://test/copy/Copy of doc.docx"))
        awaitCondition { repository.copyCalls == 1 }
        awaitCondition { events.any { it.startsWith("Copy created") } }

        assertEquals(FakeUri("content://test/doc.docx"), viewModel.currentDocumentUri.value)
        assertEquals("content://test/copy/Copy of doc.docx", dao.inserted.last().uri)
        job.cancel()
        Unit
    }
}
