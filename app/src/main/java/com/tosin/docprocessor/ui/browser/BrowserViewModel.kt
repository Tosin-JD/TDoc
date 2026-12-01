package com.tosin.docprocessor.ui.browser

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tosin.docprocessor.data.local.DocumentTreePermissionStore
import com.tosin.docprocessor.data.repository.DocumentBrowserRepository
import com.tosin.docprocessor.domain.browser.BrowserEntry
import com.tosin.docprocessor.domain.browser.BrowserEntryPolicy
import com.tosin.docprocessor.domain.browser.BrowserPathSegment
import com.tosin.docprocessor.domain.browser.BrowserUiState
import com.tosin.docprocessor.domain.browser.DocumentBrowserFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * SAF folder browser state (WF-A20). Bound to a single picked tree; the path
 * stack holds the document ids descended into so "up" never relies on
 * provider-specific parent URIs.
 */
@HiltViewModel
class BrowserViewModel @Inject constructor(
    private val browserRepository: DocumentBrowserRepository,
    private val permissionStore: DocumentTreePermissionStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    /** Emits the SAF document URI the user tapped; the screen routes to the editor. */
    private val _openDocument = MutableSharedFlow<Uri>()
    val openDocument: SharedFlow<Uri> = _openDocument.asSharedFlow()

    private var treeUri: Uri? = null
    private var rootDocumentId: String? = null

    /** Binds the browser to a picked tree. Safe to call again for a new tree. */
    fun openTree(uri: Uri, displayName: String) {
        treeUri = uri
        rootDocumentId = runCatching {
            android.provider.DocumentsContract.getDocumentId(uri)
        }.getOrNull() ?: ""
        _uiState.value = BrowserUiState(
            treeUri = uri.toString(),
            title = displayName,
            currentDocumentId = rootDocumentId,
            isLoading = true
        )
        refresh()
    }

    fun refresh() {
        val tree = treeUri ?: return
        val directoryId = _uiState.value.currentDocumentId ?: rootDocumentId.orEmpty()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, needsPermission = false) }
            try {
                if (!permissionStore.hasPersistedPermission(tree)) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            needsPermission = true,
                            errorMessage = "Folder access was not granted or was revoked."
                        )
                    }
                    return@launch
                }
                val entries = withContext(Dispatchers.IO) {
                    browserRepository.browseChildren(tree, directoryId)
                }
                unfilteredEntries = entries
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        entries = BrowserEntryPolicy.sort(
                            BrowserEntryPolicy.applyFilter(entries, it.filter)
                        ),
                        errorMessage = null
                    )
                }
            } catch (e: SecurityException) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        needsPermission = true,
                        errorMessage = "Folder access was revoked. Grant access again to continue."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        entries = emptyList(),
                        errorMessage = e.localizedMessage ?: "Could not read this folder."
                    )
                }
            }
        }
    }

    fun updateFilter(filter: DocumentBrowserFilter) {
        if (_uiState.value.filter == filter) return
        _uiState.update { it.copy(filter = filter) }
        // Re-filter locally: the raw listing is cheap to re-derive, but the
        // repository call is avoided by keeping the unfiltered cache.
        val cached = unfilteredEntries
        if (cached != null) {
            _uiState.update {
                it.copy(
                    entries = BrowserEntryPolicy.sort(
                        BrowserEntryPolicy.applyFilter(cached, filter)
                    )
                )
            }
        } else {
            refresh()
        }
    }

    private var unfilteredEntries: List<BrowserEntry>? = null

    fun navigateInto(entry: BrowserEntry) {
        if (!entry.isDirectory) return
        val tree = treeUri ?: return
        _uiState.update {
            it.copy(
                path = it.path + BrowserPathSegment(entry.documentId, entry.name),
                currentDocumentId = entry.documentId,
                isLoading = true,
                errorMessage = null
            )
        }
        unfilteredEntries = null
        refresh()
    }

    fun navigateUp() {
        val state = _uiState.value
        if (state.path.isEmpty()) return
        val newPath = state.path.dropLast(1)
        _uiState.update {
            it.copy(
                path = newPath,
                currentDocumentId = newPath.lastOrNull()?.documentId ?: rootDocumentId,
                isLoading = true,
                errorMessage = null
            )
        }
        unfilteredEntries = null
        refresh()
    }

    fun openEntry(entry: BrowserEntry) {
        if (entry.isDirectory) {
            navigateInto(entry)
            return
        }
        runCatching { Uri.parse(entry.documentUri) }.getOrNull()?.let { uri ->
            viewModelScope.launch { _openDocument.emit(uri) }
        }
    }
}
