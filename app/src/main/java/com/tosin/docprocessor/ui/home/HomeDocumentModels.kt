package com.tosin.docprocessor.ui.home

/** Ordering key for the Home recents list. */
enum class DocumentSortOption {
    LAST_MODIFIED,
    LAST_OPENED,
    NAME,
    SIZE
}

/** Direction applied to the selected [DocumentSortOption]. */
enum class SortDirection {
    ASCENDING,
    DESCENDING
}

/** Layout used to render the recents list. */
enum class DocumentLayoutMode {
    LIST,
    GRID
}

/** A browsable Home destination; the title is shown in the navigation drawer. */
enum class BrowseLocation(val title: String) {
    RECENT("Recent"), STARRED("Starred"), DOCUMENTS("Documents"), DOWNLOADS("Download"),
    INTERNAL_STORAGE("Internal Storage"), SD_CARD("SD Card"), OTG("OTG"), OTHERS("Others")
}

/** One resolved recent document displayed in Home. */
data class HomeDocumentItem(
    val uri: String,
    val name: String,
    val mimeType: String,
    val lastOpened: Long,
    val lastModified: Long?,
    val sizeBytes: Long? = null,
    val isStarred: Boolean = false
)

/** Complete Home screen state derived from preferences, recents and filters. */
data class HomeUiState(
    val selectedLocation: BrowseLocation = BrowseLocation.RECENT,
    val searchQuery: String = "",
    val sortOption: DocumentSortOption = DocumentSortOption.LAST_OPENED,
    val sortDirection: SortDirection = SortDirection.DESCENDING,
    val formatFilter: String? = null,
    val availableFormats: List<String> = emptyList(),
    val layoutMode: DocumentLayoutMode = DocumentLayoutMode.LIST,
    val documents: List<HomeDocumentItem> = emptyList()
)
