package com.tosin.docprocessor.ui.home

import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Filter/sort/search coverage for the home document list. */
class HomeViewModelFiltersTest : HomeViewModelTestSupport() {

    @Test
    fun `sort option persists and resets direction to option default`() = runTest {
        val vm = viewModel()
        vm.updateSortOption(DocumentSortOption.SIZE)

        val state = vm.uiState.first { it.sortOption == DocumentSortOption.SIZE }
        assertEquals(SortDirection.DESCENDING, state.sortDirection)
        assertEquals("SIZE", prefs.sortOption)
        assertEquals("DESCENDING", prefs.sortDirection)

        vm.toggleSortDirection()
        assertEquals("ASCENDING", prefs.sortDirection)
        assertEquals(
            SortDirection.ASCENDING,
            vm.uiState.first { it.sortDirection == SortDirection.ASCENDING }.sortDirection
        )

        // Name defaults to ascending.
        vm.updateSortOption(DocumentSortOption.NAME)
        assertEquals(
            SortDirection.ASCENDING,
            vm.uiState.first {
                it.sortOption == DocumentSortOption.NAME && it.sortDirection == SortDirection.ASCENDING
            }.sortDirection
        )
    }

    @Test
    fun `size sort orders by stored file size`() = runTest {
        dao.emit(
            listOf(
                recent("small", "a.docx", MimeTypes.DOCX, size = 100L, accessed = 100L),
                recent("big", "b.docx", MimeTypes.DOCX, size = 5_000_000L, accessed = 200L)
            )
        )
        val vm = viewModel()
        vm.updateSortOption(DocumentSortOption.SIZE)

        val state = vm.uiState.first {
            it.sortOption == DocumentSortOption.SIZE && it.documents.size == 2
        }
        assertEquals(listOf("big", "small"), state.documents.map { it.uri })
        assertEquals(5_000_000L, state.documents[0].sizeBytes)
    }

    @Test
    fun `provider size is used when stored size is zero`() = runTest {
        dao.emit(listOf(recent("u1", "a.docx", MimeTypes.DOCX, size = 0L, accessed = 1L)))
        val vm = viewModel(resolver = HomeFakeMetadataResolver(sizes = mapOf("u1" to 42L)))

        val state = vm.uiState.first { it.documents.isNotEmpty() }
        assertEquals(42L, state.documents[0].sizeBytes)
    }

    @Test
    fun `search query filters resolved documents`() = runTest {
        dao.emit(
            listOf(
                recent("u1", "alpha.docx", MimeTypes.DOCX, accessed = 100L),
                recent("u2", "beta.odt", MimeTypes.ODT, accessed = 200L)
            )
        )
        val vm = viewModel()
        vm.updateSearchQuery("ALPHA")

        val state = vm.uiState.first {
            it.searchQuery == "ALPHA" && it.documents.map { d -> d.uri } == listOf("u1")
        }
        assertEquals(listOf("u1"), state.documents.map { it.uri })
    }

    @Test
    fun `format chips derive from resolved documents and filter applies`() = runTest {
        dao.emit(
            listOf(
                recent("u1", "a.docx", MimeTypes.DOCX, accessed = 100L),
                recent("u2", "b.odt", MimeTypes.ODT, accessed = 200L)
            )
        )
        val vm = viewModel()
        val initial = vm.uiState.first { it.availableFormats.size == 2 }
        assertEquals(listOf("DOCX", "ODT"), initial.availableFormats)

        vm.updateFormatFilter("ODT")
        val filtered = vm.uiState.first {
            it.formatFilter == "ODT" && it.documents.map { d -> d.uri } == listOf("u2")
        }
        assertEquals(listOf("u2"), filtered.documents.map { it.uri })

        // A stale key (format no longer present) drops the filter.
        vm.updateFormatFilter("GONE")
        assertNull(vm.uiState.first { it.formatFilter == null }.formatFilter)
    }

    @Test
    fun `starred toggle persists and starred location filters`() = runTest {
        dao.emit(
            listOf(
                recent("u1", "a.docx", MimeTypes.DOCX, accessed = 100L),
                recent("u2", "b.docx", MimeTypes.DOCX, accessed = 200L)
            )
        )
        val vm = viewModel()
        vm.uiState.first { it.documents.size == 2 }

        vm.toggleStarred("u1")
        assertEquals(setOf("u1"), prefs.starredUris)

        vm.selectLocation(BrowseLocation.STARRED)
        val starred = vm.uiState.first {
            it.selectedLocation == BrowseLocation.STARRED && it.documents.map { d -> d.uri } == listOf("u1")
        }
        assertEquals(listOf("u1"), starred.documents.map { it.uri })
        assertTrue(starred.documents[0].isStarred)
    }
}
