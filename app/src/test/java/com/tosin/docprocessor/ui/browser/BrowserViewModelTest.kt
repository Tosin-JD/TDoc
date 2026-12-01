package com.tosin.docprocessor.ui.browser

import android.net.FakeUri
import com.tosin.docprocessor.data.local.DocumentTreePermissionStore
import com.tosin.docprocessor.data.repository.DocumentBrowserRepository
import com.tosin.docprocessor.domain.browser.BrowserEntry
import com.tosin.docprocessor.domain.browser.DocumentBrowserFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModelTest {

    private class FakeBrowserRepository(
        private val entries: List<BrowserEntry> = emptyList(),
        private val error: Throwable? = null
    ) : DocumentBrowserRepository {
        val browsed = mutableListOf<Pair<String, String>>()
        override fun browseChildren(treeUri: android.net.Uri, directoryDocumentId: String): List<BrowserEntry> {
            browsed += treeUri.toString() to directoryDocumentId
            error?.let { throw it }
            return entries
        }
        override fun resolveTreeDisplayName(treeUri: android.net.Uri): String? = "TestFolder"
    }

    private class FakePermissionStore(var granted: Boolean = true) : DocumentTreePermissionStore {
        override fun hasPersistedPermission(treeUri: android.net.Uri): Boolean = granted
        override fun persist(treeUri: android.net.Uri) { granted = true }
        override fun release(treeUri: android.net.Uri) { granted = false }
    }

    private fun entry(name: String, isDir: Boolean = false, mime: String = "text/plain") =
        BrowserEntry(
            name = name,
            documentId = name,
            documentUri = "content://tree/doc/$name",
            mimeType = if (isDir) "vnd.android.document/directory" else mime,
            isDirectory = isDir
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `openTree loads sorted entries`() = runTest {
        val repo = FakeBrowserRepository(
            listOf(
                entry("b.txt"),
                entry("dir", isDir = true),
                entry("a.pdf", mime = "application/pdf")
            )
        )
        val vm = BrowserViewModel(repo, FakePermissionStore())
        vm.openTree(FakeUri("content://tree/root"), "Root")

        val state = vm.uiState.first { !it.isLoading && it.entries.isNotEmpty() }
        assertEquals(listOf("dir", "b.txt", "a.pdf"), state.entries.map { it.name })
        assertEquals("Root", state.title)
    }

    @Test
    fun `navigateInto pushes path and navigatesUp restores root`() = runTest {
        val repo = FakeBrowserRepository(listOf(entry("dir", isDir = true)))
        val vm = BrowserViewModel(repo, FakePermissionStore())
        vm.openTree(FakeUri("content://tree/root"), "Root")
        vm.uiState.first { it.entries.isNotEmpty() }

        vm.navigateInto(entry("dir", isDir = true))
        vm.uiState.first { it.path.size == 1 && !it.isLoading }
        assertEquals("dir", vm.uiState.value.path.single().name)

        vm.navigateUp()
        val state = vm.uiState.first { it.path.isEmpty() && !it.isLoading }
        assertTrue(state.path.isEmpty())
    }

    @Test
    fun `filter change re-filters cached entries without requery`() = runTest {
        val repo = FakeBrowserRepository(
            listOf(entry("a.txt"), entry("b.pdf", mime = "application/pdf"))
        )
        val vm = BrowserViewModel(repo, FakePermissionStore())
        vm.openTree(FakeUri("content://tree/root"), "Root")
        vm.uiState.first { it.entries.size == 2 }

        vm.updateFilter(DocumentBrowserFilter.PDF)
        val filtered = vm.uiState.first {
            it.filter == DocumentBrowserFilter.PDF && it.entries.map { e -> e.name } == listOf("b.pdf")
        }
        assertEquals(listOf("b.pdf"), filtered.entries.map { it.name })
        // Only the initial browse hit the repository.
        assertEquals(1, repo.browsed.size)
    }

    @Test
    fun `missing permission surfaces needsPermission state`() = runTest {
        val vm = BrowserViewModel(FakeBrowserRepository(), FakePermissionStore(granted = false))
        vm.openTree(FakeUri("content://tree/root"), "Root")

        val state = vm.uiState.first { it.needsPermission }
        assertTrue(state.needsPermission)
        assertTrue(state.errorMessage != null)
    }

    @Test
    fun `repository error surfaces error message`() = runTest {
        val vm = BrowserViewModel(
            FakeBrowserRepository(error = SecurityException("denied")),
            FakePermissionStore()
        )
        vm.openTree(FakeUri("content://tree/root"), "Root")

        val state = vm.uiState.first { it.errorMessage != null && !it.isLoading }
        assertTrue(state.needsPermission)
    }
}
