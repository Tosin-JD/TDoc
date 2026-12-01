package com.tosin.docprocessor.ui.editor

import android.net.FakeUri
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.testing.FakeSharedPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Coverage for `EditorViewModel.onFileCreated` without a template id. */
class EditorViewModelCreateTest : EditorViewModelTestSupport() {

    @Test
    fun `onFileCreated writes template and populates editor state`() = runBlocking {
        val repository = CreateFakeDocumentRepository()
        val dao = CreateFakeRecentFileDao()
        val viewModel = createViewModel(repository, dao)
        val (events, eventsJob) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        val uri = FakeUri("content://test/new.docx")
        viewModel.onFileCreated(uri)
        awaitCondition { viewModel.documentElements.isNotEmpty() }
        awaitCondition { !viewModel.uiState.value.isLoading }

        assertTrue(repository.createCalled)
        assertEquals(1, repository.readCalls)
        assertEquals("New.docx", viewModel.uiState.value.documentData?.filename)
        assertTrue(viewModel.uiState.value.documentData?.content?.isNotEmpty() == true)
        assertTrue(viewModel.uiState.value.errorMessage == null)
        assertFalse(viewModel.uiState.value.isReadOnly)
        awaitCondition { events.any { it.startsWith("Opened:") } }

        val recent = dao.inserted.single()
        assertEquals(uri.toString(), recent.uri)
        assertEquals("New.docx", recent.fileName)
        assertEquals(MimeTypes.DOCX, recent.mimeType)

        assertTrue(events.any { it.startsWith("Opened:") })
        eventsJob.cancel()
        Unit
    }

    @Test
    fun `onFileCreated failure surfaces error and skips recents`() = runBlocking {
        val repository = CreateFakeDocumentRepository(createError = RuntimeException("boom"))
        val dao = CreateFakeRecentFileDao()
        val viewModel = createViewModel(repository, dao)
        val (events, eventsJob) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        viewModel.onFileCreated(FakeUri("content://test/bad.docx"))
        awaitCondition { viewModel.uiState.value.errorMessage != null }
        awaitCondition { !viewModel.uiState.value.isLoading }

        assertEquals("boom", viewModel.uiState.value.errorMessage)
        assertTrue(dao.inserted.isEmpty())
        assertTrue(viewModel.documentElements.isEmpty())
        awaitCondition { events.any { it.startsWith("Failed to create document:") } }
        eventsJob.cancel()
        Unit
    }

    @Test
    fun `onFileCreated is idempotent for the same uri`() = runBlocking {
        val repository = CreateFakeDocumentRepository()
        val viewModel = createViewModel(repository, CreateFakeRecentFileDao())

        val uri = FakeUri("content://test/same.docx")
        viewModel.onFileCreated(uri)
        awaitCondition { viewModel.documentElements.isNotEmpty() }
        awaitCondition { !viewModel.uiState.value.isLoading }

        viewModel.onFileCreated(uri)
        Thread.sleep(200)

        assertEquals(1, repository.createCalls)
    }

    @Test
    fun `onFileCreated null is a no-op`() = runBlocking {
        val repository = CreateFakeDocumentRepository()
        val viewModel = createViewModel(repository, CreateFakeRecentFileDao())

        viewModel.onFileCreated(null)
        Thread.sleep(200)

        assertFalse(repository.createCalled)
        assertTrue(viewModel.documentElements.isEmpty())
    }

    private fun createViewModel(
        repository: DocumentRepository,
        dao: RecentFileDao,
        homePreferences: HomePreferences = HomePreferences(FakeSharedPreferences())
    ) = EditorViewModel(
        repository, dao, LegacyDocumentExportAdapter(),
        CreateFakeTemplateProvider(), homePreferences
    )
}
