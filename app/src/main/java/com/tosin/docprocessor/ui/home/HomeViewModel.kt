package com.tosin.docprocessor.ui.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.repository.DocumentBrowserRepository
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.home.StarredDocumentPolicy
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Exposes Home state and forwards filter/file commands to their delegates. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val recentFileDao: RecentFileDao,
    templateProvider: TemplateProvider,
    private val homePreferences: HomePreferences,
    private val metadataResolver: RecentFileMetadataResolver,
    private val documentRepository: DocumentRepository,
    private val browserRepository: DocumentBrowserRepository
) : ViewModel() {

    /** Bundled create-from-template catalog; empty when assets are missing. */
    val templates: StateFlow<List<DocumentTemplate>> =
        MutableStateFlow(templateProvider.listTemplates())

    private val query = MutableStateFlow("")

    private val sortOption = MutableStateFlow(loadEnum(homePreferences.sortOption, DocumentSortOption.LAST_OPENED))
    private val sortDirection = MutableStateFlow(
        loadEnum(homePreferences.sortDirection, defaultSortDirection(sortOption.value))
    )
    private val formatFilter = MutableStateFlow<String?>(null)
    private val layoutMode = MutableStateFlow(loadEnum(homePreferences.layoutMode, DocumentLayoutMode.LIST))
    private val selectedLocation = MutableStateFlow(BrowseLocation.RECENT)

    /** One-shot UI messages (removal success/failure) collected by HomeScreen. */
    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    init {
        // Trim recents that fell out of the stored cap; cheap and idempotent.
        viewModelScope.launch { recentFileDao.pruneOldFiles() }
        // Drop starred flags whose recent was removed through any path
        // (action sheet, stale-file cleanup, store cap) so Starred never
        // shows entries that no longer exist in recents (WF-A17/A18).
        viewModelScope.launch {
            recentFileDao.getRecentFiles().collect { recents ->
                val validUris = recents.mapTo(HashSet()) { it.uri }
                val pruned = StarredDocumentPolicy.pruneStarredUris(
                    homePreferences.starredUris, validUris
                )
                if (pruned != homePreferences.starredUris) {
                    homePreferences.starredUris = pruned
                }
            }
        }
    }

    /**
     * Recents resolved against the document provider ONCE per DAO emission —
     * not per search keystroke or sort/layout toggle. `isStarred` is applied
     * later in [uiState] since it's pure in-memory state.
     */
    private val resolvedDocuments: StateFlow<List<HomeDocumentItem>> =
        recentFileDao.getRecentFiles()
            .map { files ->
                withContext(Dispatchers.IO) {
                    files.map { resolveRecentFile(it) }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val filter = HomeDocumentFilter(
        query, sortOption, sortDirection, formatFilter, layoutMode,
        selectedLocation, homePreferences
    ) { resolvedDocuments.value }

    /** Single derived state for the Home screen. */
    val uiState: StateFlow<HomeUiState> = combine(
        resolvedDocuments,
        filter.query,
        filter.sortOption,
        filter.sortDirection,
        filter.formatFilter,
        filter.layoutMode,
        filter.selectedLocation,
        homePreferences.starredUrisFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val resolved = values[0] as List<HomeDocumentItem>
        val currentQuery = values[1] as String
        val currentSort = values[2] as DocumentSortOption
        val currentDirection = values[3] as SortDirection
        val currentFormatFilter = values[4] as String?
        val currentLayout = values[5] as DocumentLayoutMode
        val location = values[6] as BrowseLocation
        @Suppress("UNCHECKED_CAST")
        val starred = values[7] as Set<String>

        val withStars = resolved.map { item ->
            if (item.isStarred == starred.contains(item.uri)) item
            else item.copy(isStarred = starred.contains(item.uri))
        }
        HomeUiState(
            selectedLocation = location,
            searchQuery = currentQuery,
            sortOption = currentSort,
            sortDirection = currentDirection,
            formatFilter = currentFormatFilter,
            availableFormats = availableFormatKeys(resolved),
            layoutMode = currentLayout,
            documents = selectHomeDocuments(
                withStars, currentQuery, currentSort, currentDirection, location, currentFormatFilter
            )
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        HomeUiState()
    )

    private val fileCommands = HomeFileCommands(
        recentFileDao, homePreferences, documentRepository, viewModelScope,
        { message -> _events.emit(message) }
    ) { resolvedDocuments.value }

    // --- Stable one-line command forwarders ---

    /** Updates the Home search query. */
    fun updateSearchQuery(value: String) = filter.updateSearchQuery(value)

    /** Switches the browsed Home location. */
    fun selectLocation(location: BrowseLocation) = filter.selectLocation(location)

    /** Changes the recents sort key. */
    fun updateSortOption(option: DocumentSortOption) = filter.updateSortOption(option)

    /** Sets the recents sort direction. */
    fun updateSortDirection(direction: SortDirection) = filter.updateSortDirection(direction)

    /** Flips the recents sort direction. */
    fun toggleSortDirection() = filter.toggleSortDirection()

    /** Sets or clears the format chip filter. */
    fun updateFormatFilter(format: String?) = filter.updateFormatFilter(format)

    /** Toggles list/grid layout. */
    fun toggleLayoutMode() = filter.toggleLayoutMode()

    /** Toggles a recent's starred flag. */
    fun toggleStarred(uri: String) = fileCommands.toggleStarred(uri)

    /** Removes a recent metadata row, leaving the file untouched. */
    fun removeRecentFile(uri: String) = fileCommands.removeRecentFile(uri)

    /** Renames a recent through SAF and re-keys its metadata. */
    fun renameRecentFile(oldUri: Uri, newName: String) =
        fileCommands.renameRecentFile(oldUri, newName)

    /** Copies a recent to a SAF destination and adds it to recents. */
    fun copyRecentFile(
        sourceUri: Uri,
        sourceName: String,
        sourceMimeType: String,
        destUri: Uri
    ) = fileCommands.copyRecentFile(sourceUri, sourceName, sourceMimeType, destUri)

    /** Moves a recent into a SAF tree and re-keys its metadata. */
    fun moveRecentFile(oldUri: Uri, destinationTreeUri: Uri) =
        fileCommands.moveRecentFile(oldUri, destinationTreeUri)

    /** Exports a recent into a SAF tree, optionally converting its format. */
    fun exportRecentFile(
        sourceUri: Uri,
        sourceName: String,
        sourceMimeType: String,
        treeUri: Uri,
        choice: ExportDocumentPolicy.ExportChoice
    ) = fileCommands.exportRecentFile(sourceUri, sourceName, sourceMimeType, treeUri, choice)

    /**
     * Cheap existence probe for a recents tap. Runs on tap (not at render
     * time) because `openAssetFileDescriptor` can hit the network on cloud
     * providers.
     */
    suspend fun isFileAvailable(uriString: String): Boolean = withContext(Dispatchers.IO) {
        metadataResolver.isAvailable(uriString)
    }

    /** Display name for a picked SAF tree, used as the browser title (WF-A20). */
    suspend fun describeTree(treeUri: Uri): String = withContext(Dispatchers.IO) {
        browserRepository.resolveTreeDisplayName(treeUri) ?: "Folder"
    }

    private fun resolveRecentFile(file: RecentFile): HomeDocumentItem {
        val resolvedName = metadataResolver.displayName(file.uri)
            .ifBlank { file.fileName.ifBlank { "Untitled" } }
        // Prefer the canonical MIME stored when the document was opened: providers
        // often report application/octet-stream or null for SAF documents, which
        // would otherwise hide supported files from this list.
        val resolvedMimeType = usableMime(file.mimeType)
            ?: usableMime(metadataResolver.mimeType(file.uri))
            ?: usableMime(MimeTypes.fromExtension(resolvedName.substringAfterLast('.', "")))
            ?: file.mimeType.trim()
        return HomeDocumentItem(
            uri = file.uri,
            name = resolvedName,
            mimeType = resolvedMimeType,
            lastOpened = file.lastAccessed,
            lastModified = metadataResolver.lastModified(file.uri),
            // Stored size (captured at open time) wins; provider SIZE is the
            // fallback for recents written before fileSize was populated.
            sizeBytes = file.fileSize.takeIf { it > 0 } ?: metadataResolver.size(file.uri),
            isStarred = false
        )
    }

    private fun usableMime(mime: String?): String? =
        mime?.trim()?.takeIf { it.isNotEmpty() && it != "application/octet-stream" && it != "*/*" }

    private inline fun <reified T : Enum<T>> loadEnum(stored: String?, default: T): T =
        stored?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default
}
