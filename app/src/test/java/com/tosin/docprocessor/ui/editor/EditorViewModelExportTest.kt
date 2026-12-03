package com.tosin.docprocessor.ui.editor

import android.net.FakeUri
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Coverage for `exportCurrentDocument` and `saveAs`. */
class EditorViewModelExportTest : EditorViewModelTestSupport() {

    @Test
    fun `undo history does not fall back to flat element snapshots`() {
        val historySource = listOf(
            java.io.File("app/src/main/java/com/tosin/docprocessor/ui/editor/HistoryCommands.kt"),
            java.io.File("..", "app/src/main/java/com/tosin/docprocessor/ui/editor/HistoryCommands.kt")
        ).firstOrNull { it.exists() } ?: error("Cannot locate HistoryCommands.kt")
        val source = historySource.readText()
        assertTrue(source.contains("richDocumentStore.history"))
        assertTrue(source.contains("richDocumentStore.undo"))
        assertTrue(source.contains("richDocumentStore.redo"))
        assertTrue(!source.contains("editHistory"))
    }

    @Test
    fun `production save export and autosave prefer rich authority`() {
        val productionFiles = listOf(
            "app/src/main/java/com/tosin/docprocessor/ui/editor/DocumentLifecycle.kt",
            "app/src/main/java/com/tosin/docprocessor/ui/editor/DocumentSaveAs.kt",
            "app/src/main/java/com/tosin/docprocessor/ui/editor/FileManipulation.kt",
            "app/src/main/java/com/tosin/docprocessor/ui/editor/SessionAutosave.kt"
        )
        productionFiles.forEach { path ->
            val sourceFile = listOf(
                java.io.File(path),
                java.io.File("..", path),
                java.io.File(System.getProperty("user.dir"), path)
            ).firstOrNull { it.exists() } ?: error("Cannot locate $path")
            val source = sourceFile.readText()
            assertTrue("$path should prefer richDocumentForExport", source.contains("richDocumentForExport()"))
        }
    }

    @Test
    fun `saveAs prefers rich document store over flat projection`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        val richOnly = viewModel.session.richDocumentForExport().copy(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("rich-authority"))))
        )
        viewModel.session.replaceRichDocument(richOnly)

        viewModel.saveAs(FakeUri("content://test/new/out.odt"), DocumentOutputTarget.ODT)
        awaitCondition { repository.savedDocuments.isNotEmpty() }

        assertEquals(richOnly, repository.savedDocuments.single())
        job.cancel()
        Unit
    }

    @Test
    fun `exportCurrentDocument same format byte copies`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val dao = FileActionFakeRecentFileDao()
        val viewModel = fileActionViewModel(repository, dao)
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.exportCurrentDocument(
            FakeUri("content://tree/dest"),
            ExportDocumentPolicy.ExportChoice.SAME_FORMAT
        )
        awaitCondition { repository.copyCalls == 1 }
        awaitCondition { events.any { it.startsWith("Exported:") } }

        assertEquals("content://test/doc.docx", repository.copiedFrom)
        assertTrue(dao.inserted.isNotEmpty())
        job.cancel()
        Unit
    }

    @Test
    fun `exportCurrentDocument converts through writer path`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.exportCurrentDocument(
            FakeUri("content://tree/dest"),
            ExportDocumentPolicy.ExportChoice.ODT
        )
        awaitCondition { repository.savedUris.isNotEmpty() }
        awaitCondition { events.any { it.startsWith("Exported:") } }

        assertEquals(0, repository.copyCalls)
        assertEquals("content://tree/new/doc.odt", repository.savedUris.single())
        job.cancel()
        Unit
    }

    @Test
    fun `saveAs writes document switches uri and inserts recent`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val dao = FileActionFakeRecentFileDao()
        val viewModel = fileActionViewModel(repository, dao)
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.saveAs(FakeUri("content://test/new/out.odt"), DocumentOutputTarget.ODT)
        awaitCondition { repository.savedUris.isNotEmpty() }
        awaitCondition { events.any { it.startsWith("Saved as") } }

        assertEquals("content://test/new/out.odt", repository.savedUris.single())
        assertEquals(FakeUri("content://test/new/out.odt"), viewModel.currentDocumentUri.value)
        assertEquals("out.odt", viewModel.uiState.value.documentData?.filename)
        assertEquals("out.odt", dao.inserted.last().fileName)
        job.cancel()
        Unit
    }

    @Test
    fun `saveAs rejects mismatched target`() = runBlocking {
        val repository = FileActionFakeDocumentRepository()
        val viewModel = fileActionViewModel(repository, FileActionFakeRecentFileDao())
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.saveAs(FakeUri("content://test/new/out.odt"), DocumentOutputTarget.DOCX)
        Thread.sleep(300)

        assertTrue(repository.savedUris.isEmpty())
        assertTrue(events.any { it.contains("does not match") })
        job.cancel()
        Unit
    }
}
