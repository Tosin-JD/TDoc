package com.tosin.docprocessor.ui.home

import android.net.FakeUri
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.repository.DocumentBrowserRepository
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.testing.FakeSharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

internal class HomeFakeRecentFileDao : RecentFileDao {
    private val flow = MutableStateFlow<List<RecentFile>>(emptyList())
    var deleteError: Throwable? = null

    fun emit(files: List<RecentFile>) {
        flow.value = files
    }

    override fun getRecentFiles(): Flow<List<RecentFile>> = flow

    override suspend fun insertFile(file: RecentFile) {
        flow.value = flow.value
            .filterNot { it.uri == file.uri }
            .plus(file.copy(lastAccessed = System.currentTimeMillis()))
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
        deleteError?.let { throw it }
        flow.value = flow.value.filterNot { it.uri == uri }
    }

    override suspend fun pruneOldFiles(): Int = 0
}

internal object HomeFakeTemplateProvider : TemplateProvider {
    override fun listTemplates(): List<DocumentTemplate> = emptyList()
}

internal class HomeFakeDocumentRepository : DocumentRepository {
    var renameResult: Uri? = null
    var renameError: Throwable? = null
    var moveResult: Uri? = null
    var moveError: Throwable? = null
    var copyError: Throwable? = null
    var copiedBytes = 0L
    var createDocumentResult: Uri? = null
    var exportError: Throwable? = null
    val renamedTo = mutableListOf<Pair<String, String>>()
    val movedTo = mutableListOf<Pair<String, String>>()
    val copiedTo = mutableListOf<Pair<String, String>>()
    val createdInTree = mutableListOf<Triple<String, String, String>>()
    var lastReadUri: String? = null

    override suspend fun readDocumentFromUri(uri: Uri): ParseResult {
        lastReadUri = uri.toString()
        return ParseResult()
    }

    override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) = Unit

    override suspend fun getFileName(uri: Uri): String =
        uri.toString().substringAfterLast('/').ifBlank { "file" }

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

    override suspend fun renameDocument(uri: Uri, newName: String): Uri {
        renamedTo += uri.toString() to newName
        renameError?.let { throw it }
        return renameResult ?: FakeUri("content://test/renamed/$newName")
    }

    override suspend fun moveDocument(uri: Uri, destinationTreeUri: Uri): Uri {
        movedTo += uri.toString() to destinationTreeUri.toString()
        moveError?.let { throw it }
        return moveResult ?: FakeUri("content://test/moved/document")
    }

    override suspend fun createDocumentInTree(
        treeUri: Uri,
        displayName: String,
        mimeType: String
    ): Uri? {
        createdInTree += Triple(treeUri.toString(), displayName, mimeType)
        return createDocumentResult ?: FakeUri("content://test/tree/new/$displayName")
    }

    override suspend fun copyDocument(sourceUri: Uri, destUri: Uri): Long {
        copiedTo += sourceUri.toString() to destUri.toString()
        copyError?.let { throw it }
        return copiedBytes
    }
}

internal class HomeFakeBrowserRepository : DocumentBrowserRepository {
    var treeName: String? = "Downloads"
    override fun browseChildren(treeUri: android.net.Uri, directoryDocumentId: String) =
        emptyList<com.tosin.docprocessor.domain.browser.BrowserEntry>()

    override fun resolveTreeDisplayName(treeUri: android.net.Uri): String? = treeName
}

internal class HomeFakeMetadataResolver(
    private val names: Map<String, String> = emptyMap(),
    private val mimes: Map<String, String?> = emptyMap(),
    private val modified: Map<String, Long?> = emptyMap(),
    private val sizes: Map<String, Long?> = emptyMap(),
    private val available: Boolean = true
) : RecentFileMetadataResolver {
    override fun displayName(uri: String): String = names[uri].orEmpty()
    override fun mimeType(uri: String): String? = mimes[uri]
    override fun lastModified(uri: String): Long? = modified[uri]
    override fun size(uri: String): Long? = sizes[uri]
    override fun isAvailable(uri: String): Boolean = available
}

/**
 * Shared setup, fakes and helpers for the split HomeViewModel suites.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class HomeViewModelTestSupport {

    internal lateinit var dao: HomeFakeRecentFileDao
    internal lateinit var prefs: HomePreferences
    internal lateinit var resolver: HomeFakeMetadataResolver
    internal lateinit var repository: HomeFakeDocumentRepository
    private val createdViewModels = mutableListOf<HomeViewModel>()
    private lateinit var dispatcher: TestDispatcher

    @Before
    fun setUp() {
        dispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(dispatcher)
        createdViewModels.clear()
        dao = HomeFakeRecentFileDao()
        prefs = HomePreferences(FakeSharedPreferences())
        resolver = HomeFakeMetadataResolver()
        repository = HomeFakeDocumentRepository()
    }

    @After
    fun tearDown() {
        // HomeViewModel collects flows on viewModelScope. Closing the instances
        // before resetting Main prevents a late resume from touching the
        // uninstalled test dispatcher in the next test.
        createdViewModels.forEach { runCatching { it.viewModelScope.cancel() } }
        createdViewModels.clear()
        dispatcher.scheduler.advanceUntilIdle()
        // Leave the test dispatcher installed: runTest's final resume can reach
        // Main after this callback, and uninstalling here leaks into the next test.
    }

    internal fun viewModel(
        dao: HomeFakeRecentFileDao = this.dao,
        prefs: HomePreferences = this.prefs,
        resolver: RecentFileMetadataResolver = this.resolver,
        repository: DocumentRepository = this.repository
    ): HomeViewModel = HomeViewModel(
        dao, HomeFakeTemplateProvider, prefs, resolver, repository, HomeFakeBrowserRepository()
    ).also(createdViewModels::add)

    internal fun recent(uri: String, name: String, mime: String = "", size: Long = 0L, accessed: Long) =
        RecentFile(uri = uri, fileName = name, mimeType = mime, fileSize = size, lastAccessed = accessed)
}
