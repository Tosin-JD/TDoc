package com.tosin.docprocessor.domain.browser

/** UI state for the SAF folder browser (WF-A20). */
data class BrowserUiState(
    val treeUri: String? = null,
    val title: String = "Folder",
    /** Document-id path from the tree root to the currently shown directory. */
    val path: List<BrowserPathSegment> = emptyList(),
    val currentDocumentId: String? = null,
    val entries: List<BrowserEntry> = emptyList(),
    val filter: DocumentBrowserFilter = DocumentBrowserFilter.ALL,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    /** True when the persisted tree grant was lost and must be re-granted. */
    val needsPermission: Boolean = false
)

data class BrowserPathSegment(val documentId: String, val name: String)
