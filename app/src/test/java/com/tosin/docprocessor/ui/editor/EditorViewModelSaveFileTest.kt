package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.domain.model.EditorMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Coverage for `saveCurrentFile` and `saveEditsAndExitEditMode`. */
class EditorViewModelSaveFileTest : EditorViewModelTestSupport() {

    @Test
    fun `saveCurrentFile is ignored when read-only`() = runBlocking {
        val repository = FileActionFakeDocumentRepository(readOnly = true)
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }
        awaitCondition { viewModel.uiState.value.isReadOnly }

        viewModel.saveCurrentFile()
        Thread.sleep(200)

        assertTrue(repository.savedUris.isEmpty())
        job.cancel()
        Unit
    }

    @Test
    fun `saveCurrentFile writes current state to currentUri`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.saveCurrentFile()
        awaitCondition { repository.savedUris.isNotEmpty() }
        awaitCondition { events.any { it == "File saved successfully!" } }
        awaitCondition { !viewModel.uiState.value.isSaving }

        assertEquals(listOf("content://test/doc.docx"), repository.savedUris)
        assertFalse(viewModel.uiState.value.isSaving)
        job.cancel()
        Unit
    }

    @Test
    fun `saveCurrentFile is ignored when currentUri is null`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        viewModel.saveCurrentFile()
        awaitCondition { events.any { it.contains("Use Save As") } }

        assertTrue(repository.savedUris.isEmpty())
        job.cancel()
        Unit
    }

    @Test
    fun `saveCurrentFile is ignored while a save is in flight`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        repository.saveHook = {
            started.countDown()
            release.await()
        }
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.saveCurrentFile()
        assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS))
        viewModel.saveCurrentFile()
        release.countDown()
        awaitCondition { events.any { it == "File saved successfully!" } }

        assertEquals(1, repository.saveCalls)
        assertEquals(listOf("content://test/doc.docx"), repository.savedUris)
        job.cancel()
        Unit
    }

    @Test
    fun `saveCurrentFile emits error event on failure`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        repository.saveError = RuntimeException("disk full")
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.saveCurrentFile()
        awaitCondition { events.any { it == "Save failed: disk full" } }
        awaitCondition { !viewModel.uiState.value.isSaving }

        assertEquals("disk full", viewModel.uiState.value.errorMessage)
        assertTrue(repository.savedUris.isEmpty())
        job.cancel()
        Unit
    }

    @Test
    fun `edits mark unsaved changes and saveCurrentFile clears them`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)

        viewModel.enterEditMode()
        viewModel.updateParagraph(0, AnnotatedString("Edited"))
        awaitCondition { viewModel.uiState.value.hasUnsavedChanges }

        viewModel.saveCurrentFile()
        awaitCondition { events.any { it == "File saved successfully!" } }

        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
        job.cancel()
        Unit
    }

    @Test
    fun `saveEditsAndExitEditMode exits edit mode after successful save`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }
        viewModel.enterEditMode()

        viewModel.saveEditsAndExitEditMode()
        awaitCondition { events.any { it == "File saved successfully!" } }

        assertEquals(EditorMode.PREVIEW, viewModel.uiState.value.editorMode)
        assertEquals(listOf("content://test/doc.docx"), repository.savedUris)
        job.cancel()
        Unit
    }

    @Test
    fun `saveEditsAndExitEditMode stays in edit mode when save fails`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        repository.saveError = RuntimeException("disk full")
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }
        viewModel.enterEditMode()

        viewModel.saveEditsAndExitEditMode()
        awaitCondition { events.any { it == "Save failed: disk full" } }
        awaitCondition { !viewModel.uiState.value.isSaving }

        assertEquals(EditorMode.EDIT, viewModel.uiState.value.editorMode)
        job.cancel()
        Unit
    }
}
