package com.tosin.docprocessor.ui.home

import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** State-mapping coverage: recents resolution, layout mode, availability, stars. */
class HomeViewModelStateTest : HomeViewModelTestSupport() {

    @Test
    fun `recents resolve provider names and sort newest first`() = runTest {
        dao.emit(
            listOf(
                recent("u1", "old.docx", MimeTypes.DOCX, accessed = 100L),
                recent("u2", "new.odt", MimeTypes.ODT, accessed = 300L)
            )
        )
        val vm = viewModel(
            resolver = HomeFakeMetadataResolver(
                names = mapOf("u2" to "Renamed.odt")
            )
        )

        val state = vm.uiState.first { it.documents.size == 2 }
        assertEquals(listOf("u2", "u1"), state.documents.map { it.uri })
        // Provider display name wins over the stored fileName.
        assertEquals("Renamed.odt", state.documents[0].name)
    }

    @Test
    fun `unsupported recents are filtered out`() = runTest {
        dao.emit(
            listOf(
                recent("u1", "sheet.xlsx", "application/vnd.ms-excel", accessed = 100L),
                recent("u2", "doc.docx", MimeTypes.DOCX, accessed = 200L)
            )
        )
        val vm = viewModel()
        val state = vm.uiState.first { it.documents.isNotEmpty() }
        assertEquals(listOf("u2"), state.documents.map { it.uri })
    }

    @Test
    fun `layout mode loads from and persists to preferences`() = runTest {
        dao.emit(listOf(recent("u1", "a.docx", MimeTypes.DOCX, accessed = 1L)))
        prefs.layoutMode = "GRID"
        val vm = viewModel()
        assertEquals(
            DocumentLayoutMode.GRID,
            vm.uiState.first { it.documents.isNotEmpty() }.layoutMode
        )

        vm.toggleLayoutMode()
        assertEquals("LIST", prefs.layoutMode)
        assertEquals(
            DocumentLayoutMode.LIST,
            vm.uiState.first { it.layoutMode == DocumentLayoutMode.LIST && it.documents.isNotEmpty() }.layoutMode
        )

        // A fresh ViewModel on the same prefs restores the stored mode.
        val restarted = viewModel()
        assertEquals(
            DocumentLayoutMode.LIST,
            restarted.uiState.first { it.documents.isNotEmpty() }.layoutMode
        )
    }

    @Test
    fun `corrupt stored layout mode falls back to list`() = runTest {
        dao.emit(listOf(recent("u1", "a.docx", MimeTypes.DOCX, accessed = 1L)))
        prefs.layoutMode = "SIDEWAYS"
        val vm = viewModel()
        assertEquals(
            DocumentLayoutMode.LIST,
            vm.uiState.first { it.documents.isNotEmpty() }.layoutMode
        )
    }

    @Test
    fun `isFileAvailable delegates to metadata resolver`() = runTest {
        val unavailable = viewModel(resolver = HomeFakeMetadataResolver(available = false))
        assertFalse(unavailable.isFileAvailable("content://dead"))

        val available = viewModel()
        assertTrue(available.isFileAvailable("content://live"))
    }

    @Test
    fun `starred uris missing from recents are pruned`() = runTest {
        prefs.starredUris = setOf("ghost", "u1")
        dao.emit(listOf(recent("u1", "a.docx", MimeTypes.DOCX, accessed = 1L)))

        viewModel()

        assertEquals(setOf("u1"), prefs.starredUris)
    }

    @Test
    fun `removed recent also disappears from the starred view`() = runTest {
        dao.emit(
            listOf(
                recent("u1", "a.docx", MimeTypes.DOCX, accessed = 1L),
                recent("u2", "b.docx", MimeTypes.DOCX, accessed = 2L)
            )
        )
        val vm = viewModel()
        vm.uiState.first { it.documents.size == 2 }
        vm.toggleStarred("u1")
        vm.selectLocation(BrowseLocation.STARRED)
        vm.uiState.first {
            it.selectedLocation == BrowseLocation.STARRED && it.documents.size == 1
        }

        vm.removeRecentFile("u1")

        val starred = vm.uiState.first {
            it.selectedLocation == BrowseLocation.STARRED && it.documents.isEmpty()
        }
        assertTrue(starred.documents.isEmpty())
    }

    @Test
    fun `unstarring removes the document from the starred view`() = runTest {
        dao.emit(
            listOf(
                recent("u1", "a.docx", MimeTypes.DOCX, accessed = 1L),
                recent("u2", "b.docx", MimeTypes.DOCX, accessed = 2L)
            )
        )
        val vm = viewModel()
        vm.uiState.first { it.documents.size == 2 }
        vm.toggleStarred("u1")
        vm.selectLocation(BrowseLocation.STARRED)
        vm.uiState.first {
            it.selectedLocation == BrowseLocation.STARRED && it.documents.size == 1
        }

        vm.toggleStarred("u1")

        assertTrue(prefs.starredUris.isEmpty())
        vm.uiState.first {
            it.selectedLocation == BrowseLocation.STARRED && it.documents.isEmpty()
        }
    }
}
