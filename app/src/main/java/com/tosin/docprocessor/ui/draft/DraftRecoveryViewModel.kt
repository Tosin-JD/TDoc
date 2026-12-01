package com.tosin.docprocessor.ui.draft

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tosin.docprocessor.domain.draft.DocumentDraft
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.usecase.DiscardDraftUseCase
import com.tosin.docprocessor.domain.usecase.LoadDraftsUseCase
import com.tosin.docprocessor.domain.usecase.RestoreDraftUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Recovery surface for crash drafts (WF-A31): list, restore, discard. */
@HiltViewModel
class DraftRecoveryViewModel @Inject constructor(
    private val loadDrafts: LoadDraftsUseCase,
    private val restoreDraft: RestoreDraftUseCase,
    private val discardDraft: DiscardDraftUseCase
) : ViewModel() {

    private val _drafts = MutableStateFlow<List<DocumentDraft>>(emptyList())
    val drafts: StateFlow<List<DocumentDraft>> = _drafts.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _isLoading.value = true
            _drafts.value = runCatching { loadDrafts() }.getOrDefault(emptyList())
            _isLoading.value = false
        }
    }

    /** Returns the restored content, or null when the draft is unreadable. */
    suspend fun restore(documentKey: String): ParseResult? =
        runCatching { restoreDraft(documentKey) }.getOrNull()

    fun discard(documentKey: String) {
        viewModelScope.launch {
            runCatching { discardDraft(documentKey) }
            refresh()
        }
    }
}
