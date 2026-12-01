package com.tosin.docprocessor.ui.home

import android.net.FakeUri
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** File-command coverage: remove/rename/copy/move/export/describeTree. */
class HomeViewModelFileCommandsTest : HomeViewModelTestSupport() {

    @Test
    fun `removeRecentFile deletes through the dao`() = runTest {
        dao.emit(listOf(recent("u1", "a.docx", MimeTypes.DOCX, accessed = 1L)))
        val vm = viewModel()
        vm.uiState.first { it.documents.isNotEmpty() }

        vm.removeRecentFile("u1")
        assertTrue(dao.getRecentFiles().first().none { it.uri == "u1" })
    }

    @Test
    fun `removeRecentFile clears the starred flag and emits success`() = runTest {
        dao.emit(
            listOf(
                recent("u1", "a.docx", MimeTypes.DOCX, accessed = 1L),
                recent("u2", "b.docx", MimeTypes.DOCX, accessed = 2L)
            )
        )
        val vm = viewModel()
        vm.uiState.first { it.documents.size == 2 }
        vm.toggleStarred("u1")
        vm.toggleStarred("u2")
        assertEquals(setOf("u1", "u2"), prefs.starredUris)

        val events = mutableListOf<String>()
        val job = launch { vm.events.collect { events.add(it) } }
        testScheduler.runCurrent()

        vm.removeRecentFile("u1")
        // Star cleanup and DAO deletion both run on viewModelScope (eager here).
        assertEquals(setOf("u2"), prefs.starredUris)
        // The SharedFlow emit resumes the collector on the test scheduler.
        testScheduler.runCurrent()
        assertEquals(listOf("Removed from recents"), events)
        job.cancel()
        // Flush the collector's cancellation before the test Main dispatcher
        // is uninstalled; otherwise its resume leaks into the next test.
        testScheduler.runCurrent()
    }

    @Test
    fun `removeRecentFile failure emits an error event`() = runTest {
        dao.emit(listOf(recent("u1", "a.docx", MimeTypes.DOCX, accessed = 1L)))
        dao.deleteError = RuntimeException("disk gone")
        val vm = viewModel()
        vm.uiState.first { it.documents.isNotEmpty() }

        val events = mutableListOf<String>()
        val job = launch { vm.events.collect { events.add(it) } }
        testScheduler.runCurrent()

        vm.removeRecentFile("u1")
        testScheduler.runCurrent()
        assertEquals(listOf("Couldn't remove from recents. Try again."), events)
        // The recent and its star survive a failed removal.
        assertTrue(dao.getRecentFiles().first().any { it.uri == "u1" })
        job.cancel()
        // Flush the collector's cancellation before the test Main dispatcher
        // is uninstalled; otherwise its resume leaks into the next test.
        testScheduler.runCurrent()
    }

    // --- WF-A21 rename ---

    @Test
    fun `renameRecentFile updates dao entry and starred uri`() = runTest {
        dao.emit(listOf(recent("u1", "old.docx", MimeTypes.DOCX, accessed = 100L)))
        val vm = viewModel()
        vm.uiState.first { it.documents.isNotEmpty() }
        vm.toggleStarred("u1")

        val events = mutableListOf<String>()
        val job = launch { vm.events.collect { events.add(it) } }
        testScheduler.runCurrent()

        vm.renameRecentFile(FakeUri("u1"), "new name.docx")
        testScheduler.runCurrent()

        assertEquals(listOf("u1" to "new name.docx"), repository.renamedTo)
        val updated = dao.getRecentFiles().first().single()
        assertEquals("content://test/renamed/new name.docx", updated.uri)
        assertEquals("new name.docx", updated.fileName)
        assertEquals(100L, updated.lastAccessed)
        assertEquals(setOf("content://test/renamed/new name.docx"), prefs.starredUris)
        assertTrue(events.any { it.startsWith("Renamed to") })
        job.cancel()
        // Flush the collector's cancellation before the test Main dispatcher
        // is uninstalled; otherwise its resume leaks into the next test.
        testScheduler.runCurrent()
    }

    @Test
    fun `renameRecentFile rejects invalid name without touching repository`() = runTest {
        val vm = viewModel()
        vm.renameRecentFile(FakeUri("u1"), "bad/name.docx")
        testScheduler.runCurrent()

        assertTrue(repository.renamedTo.isEmpty())
    }

    @Test
    fun `renameRecentFile emits error when provider fails`() = runTest {
        repository.renameError = UnsupportedOperationException("no rename")
        val vm = viewModel()
        val events = mutableListOf<String>()
        val job = launch { vm.events.collect { events.add(it) } }
        testScheduler.runCurrent()

        vm.renameRecentFile(FakeUri("u1"), "new.docx")
        testScheduler.runCurrent()

        assertTrue(events.any { it.startsWith("Rename failed") })
        job.cancel()
        // Flush the collector's cancellation before the test Main dispatcher
        // is uninstalled; otherwise its resume leaks into the next test.
        testScheduler.runCurrent()
    }

    // --- WF-A22 copy ---

    @Test
    fun `copyRecentFile streams bytes and adds recent`() = runTest {
        repository.copiedBytes = 42L
        val vm = viewModel()
        val events = mutableListOf<String>()
        val job = launch { vm.events.collect { events.add(it) } }
        testScheduler.runCurrent()

        vm.copyRecentFile(
            sourceUri = FakeUri("u1"),
            sourceName = "report.docx",
            sourceMimeType = MimeTypes.DOCX,
            destUri = FakeUri("content://test/copy/Copy of report.docx")
        )
        testScheduler.runCurrent()

        assertEquals(listOf("u1" to "content://test/copy/Copy of report.docx"), repository.copiedTo)
        val recent = dao.getRecentFiles().first().single()
        assertEquals("content://test/copy/Copy of report.docx", recent.uri)
        assertEquals("Copy of report.docx", recent.fileName)
        assertTrue(events.any { it == "Copy created" })
        job.cancel()
        // Flush the collector's cancellation before the test Main dispatcher
        // is uninstalled; otherwise its resume leaks into the next test.
        testScheduler.runCurrent()
    }

    // --- WF-A23 move ---

    @Test
    fun `moveRecentFile updates dao entry and starred uri`() = runTest {
        dao.emit(listOf(recent("u1", "doc.docx", MimeTypes.DOCX, accessed = 50L)))
        val vm = viewModel()
        vm.uiState.first { it.documents.isNotEmpty() }
        vm.toggleStarred("u1")

        val events = mutableListOf<String>()
        val job = launch { vm.events.collect { events.add(it) } }
        testScheduler.runCurrent()

        vm.moveRecentFile(FakeUri("u1"), FakeUri("content://tree/dest"))
        testScheduler.runCurrent()

        assertEquals(listOf("u1" to "content://tree/dest"), repository.movedTo)
        val updated = dao.getRecentFiles().first().single()
        assertEquals("content://test/moved/document", updated.uri)
        assertEquals(setOf("content://test/moved/document"), prefs.starredUris)
        assertTrue(events.any { it.startsWith("Moved to") })
        job.cancel()
        // Flush the collector's cancellation before the test Main dispatcher
        // is uninstalled; otherwise its resume leaks into the next test.
        testScheduler.runCurrent()
    }

    // --- WF-A24 export ---

    @Test
    fun `exportRecentFile same format byte-copies into tree`() = runTest {
        val vm = viewModel()
        val events = mutableListOf<String>()
        val job = launch { vm.events.collect { events.add(it) } }
        testScheduler.runCurrent()

        vm.exportRecentFile(
            sourceUri = FakeUri("u1"),
            sourceName = "report.docx",
            sourceMimeType = MimeTypes.DOCX,
            treeUri = FakeUri("content://tree/dest"),
            choice = com.tosin.docprocessor.domain.document.ExportDocumentPolicy.ExportChoice.SAME_FORMAT
        )
        testScheduler.runCurrent()

        assertEquals(1, repository.copiedTo.size)
        assertEquals("u1", repository.copiedTo.single().first)
        assertEquals(null, repository.lastReadUri)
        val recent = dao.getRecentFiles().first().single()
        assertEquals("Exported: report.docx", events.single())
        assertEquals("content://test/tree/new/report.docx", recent.uri)
        job.cancel()
        // Flush the collector's cancellation before the test Main dispatcher
        // is uninstalled; otherwise its resume leaks into the next test.
        testScheduler.runCurrent()
    }

    @Test
    fun `exportRecentFile converts format through writer path`() = runTest {
        val vm = viewModel()
        val events = mutableListOf<String>()
        val job = launch { vm.events.collect { events.add(it) } }
        testScheduler.runCurrent()

        vm.exportRecentFile(
            sourceUri = FakeUri("u1"),
            sourceName = "report.docx",
            sourceMimeType = MimeTypes.DOCX,
            treeUri = FakeUri("content://tree/dest"),
            choice = com.tosin.docprocessor.domain.document.ExportDocumentPolicy.ExportChoice.ODT
        )
        testScheduler.runCurrent()

        assertEquals("u1", repository.lastReadUri)
        assertTrue(repository.copiedTo.isEmpty())
        assertEquals(
            Triple("content://tree/dest", "report.odt", MimeTypes.ODT),
            repository.createdInTree.single()
        )
        assertEquals("Exported: report.odt", events.single())
        job.cancel()
        // Flush the collector's cancellation before the test Main dispatcher
        // is uninstalled; otherwise its resume leaks into the next test.
        testScheduler.runCurrent()
    }

    @Test
    fun `describeTree resolves provider name with fallback`() = runTest {
        val vm = viewModel()
        assertEquals("Downloads", vm.describeTree(FakeUri("content://tree/x")))
    }
}
