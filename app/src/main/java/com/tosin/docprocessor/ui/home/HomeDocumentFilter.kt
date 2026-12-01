package com.tosin.docprocessor.ui.home

import com.tosin.docprocessor.data.local.HomePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Owns Home's search, sort, location and layout commands.
 *
 * The flows themselves stay in [HomeViewModel] so its `combine` pipeline remains
 * the single source of UI state; this delegate only applies the user's filter
 * and preference changes to them. Pure matching/sorting lives in `HomeFilters`.
 */
class HomeDocumentFilter(
    val query: MutableStateFlow<String>,
    val sortOption: MutableStateFlow<DocumentSortOption>,
    val sortDirection: MutableStateFlow<SortDirection>,
    val formatFilter: MutableStateFlow<String?>,
    val layoutMode: MutableStateFlow<DocumentLayoutMode>,
    val selectedLocation: MutableStateFlow<BrowseLocation>,
    private val homePreferences: HomePreferences,
    private val resolvedDocuments: () -> List<HomeDocumentItem>
) {
    /** Updates the case-insensitive name/extension query. */
    fun updateSearchQuery(value: String) {
        query.value = value
    }

    /** Switches the browsed destination (Recents, Starred, ...). */
    fun selectLocation(location: BrowseLocation) {
        selectedLocation.value = location
    }

    /** Changes the sort key and resets the direction to the key's natural order. */
    fun updateSortOption(option: DocumentSortOption) {
        sortOption.value = option
        // Each option has a natural direction; picking a new sort resets it.
        updateSortDirection(defaultSortDirection(option))
        homePreferences.sortOption = option.name
    }

    /** Persists an explicit sort direction. */
    fun updateSortDirection(direction: SortDirection) {
        sortDirection.value = direction
        homePreferences.sortDirection = direction.name
    }

    /** Flips ascending/descending order. */
    fun toggleSortDirection() {
        updateSortDirection(
            if (sortDirection.value == SortDirection.ASCENDING) {
                SortDirection.DESCENDING
            } else {
                SortDirection.ASCENDING
            }
        )
    }

    /** Sets the format chip filter, dropping keys no longer present in recents. */
    fun updateFormatFilter(format: String?) {
        // Drop the filter if its format disappeared from recents.
        formatFilter.value = format?.takeIf { key ->
            resolvedDocuments().any { formatKey(it) == key }
        }
    }

    /** Toggles between list and grid and persists the choice. */
    fun toggleLayoutMode() {
        layoutMode.update { current ->
            val new = if (current == DocumentLayoutMode.LIST) {
                DocumentLayoutMode.GRID
            } else {
                DocumentLayoutMode.LIST
            }
            homePreferences.layoutMode = new.name
            new
        }
    }
}
