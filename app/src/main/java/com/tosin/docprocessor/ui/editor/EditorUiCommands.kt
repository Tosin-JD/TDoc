package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.home.StarredDocumentPolicy
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.model.ViewMode

/**
 * Owns view-mode, editor-mode and other transient UI toggles.
 */
class EditorUiCommands(
    private val session: EditorSession,
    private val homePreferences: com.tosin.docprocessor.data.local.HomePreferences,
    private val readOnlyMessage: String
) {
    fun setViewMode(viewMode: ViewMode) {
        // A focus id from the previous surface is never valid after a view
        // switch, including Mobile -> Print -> Mobile.
        session._uiState.value = session._uiState.value.copy(
            viewMode = viewMode,
            focusedElementId = null
        )
        // Print-only state must not leak into non-print surfaces.
        if (viewMode != ViewMode.PRINT) {
            session._uiState.value = session._uiState.value.copy(
                activeEditingElementId = null,
                activeSelection = null,
                pendingFocusElementId = null,
                pendingFocusOffset = 0,
                pendingSelectAllElementId = null
            )
        }
    }

    fun toggleFocusMode() {
        session._uiState.value = session._uiState.value.copy(isFocusMode = !session._uiState.value.isFocusMode)
    }

    fun toggleFormattingMarks() {
        session._uiState.value = session._uiState.value.copy(
            showFormattingMarks = !session._uiState.value.showFormattingMarks
        )
    }

    fun toggleTableGridlines() {
        session._uiState.value = session._uiState.value.copy(
            showTableGridlines = !session._uiState.value.showTableGridlines
        )
    }

    fun toggleObjectHandles() {
        session._uiState.value = session._uiState.value.copy(
            showObjectHandles = !session._uiState.value.showObjectHandles
        )
    }

    fun toggleRuler() {
        session._uiState.value = session._uiState.value.copy(showRuler = !session._uiState.value.showRuler)
    }

    fun toggleSuggestChanges() {
        session._uiState.value = session._uiState.value.copy(
            isSuggestChangesEnabled = !session._uiState.value.isSuggestChangesEnabled
        )
    }

    fun updateSearchQuery(query: String) {
        // Implement search logic if needed
    }

    fun setZoomScale(scale: Float) {
        val clamped = scale.coerceIn(0.5f, 2.5f)
        if (session._uiState.value.zoomScale != clamped) {
            session._uiState.value = session._uiState.value.copy(zoomScale = clamped)
        }
    }

    fun toggleEditorMode() {
        val state = session._uiState.value
        if (state.editorMode != EditorMode.EDIT && state.isReadOnly) {
            session.emit(readOnlyMessage)
            return
        }
        val nextMode = if (state.editorMode == EditorMode.EDIT) EditorMode.PREVIEW else EditorMode.EDIT
        val leavingEdit = state.editorMode == EditorMode.EDIT && nextMode == EditorMode.PREVIEW
        if (leavingEdit) session.clearPendingCharacterFormat()
        session._uiState.value = state.copy(
            editorMode = nextMode,
            activeEditingElementId = if (leavingEdit) null else state.activeEditingElementId,
            activeSelection = if (leavingEdit) null else state.activeSelection,
            pendingFocusElementId = if (leavingEdit) null else state.pendingFocusElementId,
            pendingFocusOffset = if (leavingEdit) 0 else state.pendingFocusOffset,
            pendingSelectAllElementId = if (leavingEdit) null else state.pendingSelectAllElementId,
            focusedElementId = if (leavingEdit) null else state.focusedElementId
        )
    }

    /** Tracks which editable block owns keyboard focus for chrome such as drag handles. */
    fun setFocusedElement(elementId: String?) {
        if (session._uiState.value.focusedElementId != elementId) {
            session._uiState.value = session._uiState.value.copy(focusedElementId = elementId)
        }
    }

    /**
     * Clears focus only if [elementId] still owns it. Focus transitions can
     * deliver the new field's `true` before the old field's `false`; an
     * id-scoped clear prevents that stale blur from hiding the new handle.
     */
    fun clearFocusedElement(elementId: String) {
        if (session._uiState.value.focusedElementId == elementId) {
            session._uiState.value = session._uiState.value.copy(focusedElementId = null)
        }
    }

    fun enterEditMode() {
        val state = session._uiState.value
        if (state.isReadOnly) {
            session.emit(readOnlyMessage)
            return
        }
        if (state.editorMode != EditorMode.EDIT) {
            session._uiState.value = state.copy(editorMode = EditorMode.EDIT)
        }
    }

    /** Toggles the star for the open document in the shared Home store. */
    fun toggleStarred() {
        val uri = session.currentUri ?: return
        homePreferences.starredUris = StarredDocumentPolicy.toggleStarredUri(
            homePreferences.starredUris, uri.toString()
        )
    }

    fun notifyUser(message: String) = session.emit(message)
}
