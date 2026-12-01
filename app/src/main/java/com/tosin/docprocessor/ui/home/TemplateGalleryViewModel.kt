package com.tosin.docprocessor.ui.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.data.templates.TemplateProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class TemplateGalleryUiState(
    val templates: List<DocumentTemplate> = emptyList(),
    val categories: List<String> = listOf(ALL_CATEGORIES),
    val selectedCategory: String = ALL_CATEGORIES,
    val query: String = "",
    /** True when the provider returned no templates at all (vs. filtered to zero). */
    val catalogIsEmpty: Boolean = false
)

/**
 * State for the template gallery route (WF-A12): search query and selected
 * category survive process death via [SavedStateHandle]; filtering itself is
 * pure ([filterTemplates]) so it can be unit-tested without Android.
 */
@HiltViewModel
class TemplateGalleryViewModel @Inject constructor(
    templateProvider: TemplateProvider,
    val thumbnailLoader: AssetThumbnailLoader,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    val allTemplates: List<DocumentTemplate> = templateProvider.listTemplates()
    val categories: List<String> = templateCategories(allTemplates)

    private val query = MutableStateFlow(savedStateHandle[KEY_QUERY] ?: "")
    private val selectedCategory =
        MutableStateFlow(savedStateHandle.get<String>(KEY_CATEGORY) ?: ALL_CATEGORIES)

    val uiState: StateFlow<TemplateGalleryUiState> = combine(query, selectedCategory) { q, c ->
        TemplateGalleryUiState(
            templates = filterTemplates(allTemplates, q, c),
            categories = categories,
            selectedCategory = c,
            query = q,
            catalogIsEmpty = allTemplates.isEmpty()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TemplateGalleryUiState())

    fun updateQuery(value: String) {
        query.value = value
        savedStateHandle[KEY_QUERY] = value
    }

    fun selectCategory(category: String) {
        selectedCategory.value = category
        savedStateHandle[KEY_CATEGORY] = category
    }

    private companion object {
        const val KEY_QUERY = "gallery_query"
        const val KEY_CATEGORY = "gallery_category"
    }
}
