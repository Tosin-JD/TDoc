package com.tosin.docprocessor.ui.home

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.repository.DocumentBrowserRepository
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.domain.browser.BrowserEntry
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * WF-B1 instrumented coverage for the Home destination: empty/list/grid
 * states, search filtering, document open routing, create sheet, and drawer.
 */
class HomeScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val openedUris = mutableListOf<Uri>()
    private val createdCalls = mutableListOf<Pair<Uri, String?>>()
    private val navigated = mutableListOf<String>()

    private fun recent(uri: String, name: String, mime: String, accessed: Long) =
        RecentFile(uri = uri, fileName = name, mimeType = mime, fileSize = 0L, lastAccessed = accessed)

    private fun setContent(
        files: List<RecentFile> = emptyList(),
        layoutMode: String? = null,
        available: Boolean = true
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dao = FakeRecentFileDao().apply { emit(files) }
        val prefs = HomePreferences(
            context.getSharedPreferences("home_screen_test_${System.nanoTime()}", Context.MODE_PRIVATE)
        )
        layoutMode?.let { prefs.layoutMode = it }
        val viewModel = HomeViewModel(
            recentFileDao = dao,
            templateProvider = object : TemplateProvider {
                override fun listTemplates(): List<DocumentTemplate> = emptyList()
            },
            homePreferences = prefs,
            metadataResolver = FakeMetadataResolver(available = available),
            documentRepository = FakeDocumentRepository(),
            browserRepository = object : DocumentBrowserRepository {
                override fun browseChildren(treeUri: Uri, directoryDocumentId: String) =
                    emptyList<BrowserEntry>()
                override fun resolveTreeDisplayName(treeUri: Uri): String? = null
            }
        )

        composeTestRule.setContent {
            HomeScreen(
                onOpenDocument = { openedUris += it },
                onCreateDocument = { uri, templateId -> createdCalls += uri to templateId },
                onNavigate = { navigated += it },
                viewModel = viewModel
            )
        }
    }

    @Test
    fun showsEmptyStateWithNoRecents() {
        setContent()
        composeTestRule.onNodeWithText("No recent documents yet.").assertIsDisplayed()
    }

    @Test
    fun showsRecentDocumentRowsInListMode() {
        setContent(
            files = listOf(
                recent("content://test/a.docx", "Alpha.docx", MimeTypes.DOCX, accessed = 100L),
                recent("content://test/b.odt", "Beta.odt", MimeTypes.ODT, accessed = 200L)
            )
        )
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasText("Alpha.docx")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Alpha.docx").assertIsDisplayed()
        composeTestRule.onNodeWithText("Beta.odt").assertIsDisplayed()
    }

    @Test
    fun switchesToGridMode() {
        setContent(
            files = listOf(recent("content://test/a.docx", "Alpha.docx", MimeTypes.DOCX, accessed = 1L)),
            layoutMode = "GRID"
        )
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasText("Alpha.docx")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Switch to list view").assertIsDisplayed()
    }

    @Test
    fun searchFieldFiltersVisibleRows() {
        setContent(
            files = listOf(
                recent("content://test/a.docx", "Alpha.docx", MimeTypes.DOCX, accessed = 100L),
                recent("content://test/b.odt", "Beta.odt", MimeTypes.ODT, accessed = 200L)
            )
        )
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasText("Alpha.docx")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithContentDescription("Search documents")
            .performTextInput("Beta")
        composeTestRule.onNodeWithText("Beta.odt").assertIsDisplayed()
        composeTestRule.onAllNodes(hasText("Alpha.docx")).assertCountEquals(0)
    }

    @Test
    fun tappingDocumentOpensIt() {
        setContent(
            files = listOf(recent("content://test/a.docx", "Alpha.docx", MimeTypes.DOCX, accessed = 1L))
        )
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasText("Alpha.docx")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Alpha.docx").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { openedUris.isNotEmpty() }
        assertEquals(Uri.parse("content://test/a.docx"), openedUris.single())
    }

    @Test
    fun fabOpensCreateSheet() {
        setContent()
        composeTestRule.onNodeWithContentDescription("Create new document").performClick()
        composeTestRule.onNodeWithText("Create document").assertIsDisplayed()
        composeTestRule.onNodeWithText("Word document (.docx)").assertExists()
    }

    @Test
    fun drawerExposesSettingsHelpAndBrowserEntries() {
        setContent()
        composeTestRule.onNodeWithContentDescription("Open navigation menu").performClick()
        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
        composeTestRule.onNodeWithText("About").assertIsDisplayed()
        composeTestRule.onNodeWithText("Help & Feedback").assertIsDisplayed()
        composeTestRule.onNodeWithText("Recent").assertIsDisplayed()
        composeTestRule.onNodeWithText("Downloads").assertIsDisplayed()
    }

    @Test
    fun unavailableFileShowsSnackbarInsteadOfOpening() {
        setContent(
            files = listOf(recent("content://test/dead.docx", "Dead.docx", MimeTypes.DOCX, accessed = 1L)),
            available = false
        )
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasText("Dead.docx")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Dead.docx").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasText("is no longer available.", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(openedUris.isEmpty())
    }

    private class FakeRecentFileDao : RecentFileDao {
        private val flow = MutableStateFlow<List<RecentFile>>(emptyList())

        fun emit(files: List<RecentFile>) {
            flow.value = files
        }

        override fun getRecentFiles(): Flow<List<RecentFile>> = flow

        override suspend fun insertFile(file: RecentFile) {
            flow.value = flow.value
                .filterNot { it.uri == file.uri }
                .plus(file)
                .sortedByDescending { it.lastAccessed }
                .take(20)
        }

        override suspend fun updateFile(oldUri: String, file: RecentFile) {
            flow.value = flow.value
                .filterNot { it.uri == oldUri || it.uri == file.uri }
                .plus(file)
                .sortedByDescending { it.lastAccessed }
                .take(20)
        }

        override suspend fun deleteFile(uri: String) {
            flow.value = flow.value.filterNot { it.uri == uri }
        }

        override suspend fun pruneOldFiles(): Int = 0
    }

    private class FakeMetadataResolver(
        private val available: Boolean = true
    ) : RecentFileMetadataResolver {
        override fun displayName(uri: String): String = ""
        override fun mimeType(uri: String): String? = null
        override fun lastModified(uri: String): Long? = null
        override fun size(uri: String): Long? = null
        override fun isAvailable(uri: String): Boolean = available
    }

    private class FakeDocumentRepository : DocumentRepository {
        override suspend fun readDocumentFromUri(uri: Uri): ParseResult = ParseResult()

        override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) = Unit

        override suspend fun getFileName(uri: Uri): String = "file"

        override suspend fun getMimeType(uri: Uri): String? = null

        override suspend fun getFileSize(uri: Uri): Long = 0L

        override fun loadDocument(filePath: String): Flow<DocumentData> = emptyFlow()

        override fun saveDocument(document: DocumentData): Flow<Unit> = emptyFlow()

        override suspend fun parseDocument(filePath: String): DocumentData =
            error("Not used in this test")

        override suspend fun createNewDocument(uri: Uri) = Unit

        override suspend fun createDocumentFromTemplate(
            uri: Uri,
            template: DocumentTemplate
        ) = Unit

        override suspend fun renameDocument(uri: Uri, newName: String): Uri = uri

        override suspend fun moveDocument(uri: Uri, destinationTreeUri: Uri): Uri = uri

        override suspend fun createDocumentInTree(
            treeUri: Uri,
            displayName: String,
            mimeType: String
        ): Uri? = null

        override suspend fun copyDocument(sourceUri: Uri, destUri: Uri): Long = 0L
    }
}
