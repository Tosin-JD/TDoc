package com.tosin.docprocessor.ui.editor

import android.net.FakeUri
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.testing.FakeSharedPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Coverage for template-based creation and starred-state toggling. */
class EditorViewModelTemplateTest : EditorViewModelTestSupport() {

    @Test
    fun `onFileCreated with templateId writes template bytes and parses back`() = runBlocking {
        val repository = CreateFakeDocumentRepository()
        val dao = CreateFakeRecentFileDao()
        val viewModel = createViewModel(repository, dao)
        awaitCondition { viewModel.uiState.value.errorMessage == null }

        val uri = FakeUri("content://test/resume.docx")
        viewModel.onFileCreated(uri, templateId = "resume-docx")
        awaitCondition { viewModel.documentElements.isNotEmpty() }
        awaitCondition { !viewModel.uiState.value.isLoading }

        assertEquals(1, repository.templateCreateCalls)
        assertEquals("resume-docx", repository.lastTemplate?.id)
        assertEquals("New.docx", viewModel.uiState.value.documentData?.filename)
        assertTrue(viewModel.uiState.value.errorMessage == null)
        assertEquals(1, dao.inserted.size)
    }

    @Test
    fun `onFileCreated with unknown templateId fails without writing`() = runBlocking {
        val repository = CreateFakeDocumentRepository()
        val viewModel = createViewModel(repository, CreateFakeRecentFileDao())

        viewModel.onFileCreated(FakeUri("content://test/x.docx"), templateId = "missing")
        awaitCondition { viewModel.uiState.value.errorMessage != null }
        awaitCondition { !viewModel.uiState.value.isLoading }

        assertFalse(repository.createCalled)
        assertEquals(0, repository.templateCreateCalls)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("missing"))
    }

    @Test
    fun `toggleStarred persists to HomePreferences and reflects in uiState`() = runBlocking {
        val repository = CreateFakeDocumentRepository()
        val prefs = HomePreferences(FakeSharedPreferences())
        val viewModel = createViewModel(repository, CreateFakeRecentFileDao(), homePreferences = prefs)

        viewModel.onFilePicked(FakeUri("content://test/doc.docx"))
        awaitCondition { viewModel.documentElements.isNotEmpty() }
        awaitCondition { !viewModel.uiState.value.isLoading }
        assertFalse(viewModel.uiState.value.isStarred)

        viewModel.toggleStarred()
        awaitCondition { viewModel.uiState.value.isStarred }
        assertEquals(setOf("content://test/doc.docx"), prefs.starredUris)

        viewModel.toggleStarred()
        awaitCondition { !viewModel.uiState.value.isStarred }
        assertTrue(prefs.starredUris.isEmpty())
    }

    @Test
    fun `isStarred reflects a star persisted before the document opened`() = runBlocking {
        val repository = CreateFakeDocumentRepository()
        val prefs = HomePreferences(FakeSharedPreferences())
        prefs.starredUris = setOf("content://test/starred.docx")
        val viewModel = createViewModel(repository, CreateFakeRecentFileDao(), homePreferences = prefs)

        viewModel.onFilePicked(FakeUri("content://test/starred.docx"))
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        awaitCondition { viewModel.uiState.value.isStarred }
        assertTrue(viewModel.uiState.value.isStarred)
    }

    @Test
    fun `toggleStarred is a no-op without an open document`() = runBlocking {
        val repository = CreateFakeDocumentRepository()
        val prefs = HomePreferences(FakeSharedPreferences())
        val viewModel = createViewModel(repository, CreateFakeRecentFileDao(), homePreferences = prefs)

        viewModel.toggleStarred()
        Thread.sleep(100)

        assertTrue(prefs.starredUris.isEmpty())
        assertFalse(viewModel.uiState.value.isStarred)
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
