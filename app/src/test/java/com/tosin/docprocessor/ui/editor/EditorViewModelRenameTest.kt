package com.tosin.docprocessor.ui.editor

import android.net.FakeUri
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.testing.FakeSharedPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Coverage for `EditorViewModel.renameCurrentDocument`. */
class EditorViewModelRenameTest : EditorViewModelTestSupport() {

    @Test
    fun `renameCurrentDocument updates uri recents and starred`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val dao = FileActionFakeRecentFileDao()
        val prefs = HomePreferences(FakeSharedPreferences())
        val viewModel = fileActionViewModel(repository, dao, prefs)
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }
        viewModel.toggleStarred()

        viewModel.renameCurrentDocument("renamed.docx")
        awaitCondition { repository.renameCalls == 1 }
        awaitCondition { events.any { it.startsWith("Renamed to") } }

        assertEquals("content://test/doc.docx", repository.renamedFrom)
        assertEquals("renamed.docx", repository.renamedTo)
        assertEquals(FakeUri("content://test/renamed/renamed.docx"), viewModel.currentDocumentUri.value)
        assertEquals("renamed.docx", viewModel.uiState.value.documentData?.filename)
        assertEquals(setOf("content://test/renamed/renamed.docx"), prefs.starredUris)
        assertTrue(dao.updated.isNotEmpty())
        job.cancel()
        Unit
    }

    @Test
    fun `renameCurrentDocument rejects invalid names`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.renameCurrentDocument("bad/name")
        Thread.sleep(200)

        assertEquals(0, repository.renameCalls)
        assertTrue(events.any { it.contains("cannot contain") })
        job.cancel()
        Unit
    }
}
