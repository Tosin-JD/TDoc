package com.tosin.docprocessor.ui.editor

import com.tosin.docprocessor.domain.editor.DocumentEditResult

/**
 * Applies undo and redo snapshots to the open document.
 */
class HistoryCommands(
    private val session: EditorSession
) {
    /**
     * Reverts the last content mutation (WF-C19). Works in any editor mode —
     * the history belongs to the document, not the surface. Restoring marks
     * the document dirty and re-syncs outline/autosave.
     */
    fun undo() {
        if (session.richDocumentStore.history.canUndo) {
            when (session.richDocumentStore.undo()) {
                is DocumentEditResult.Success -> {
                    session.applyHistoryResult()
                    session.syncDocumentState(
                        hasUnsavedChanges = true,
                        refreshOutline = true
                    )
                    session.onMutation?.invoke(true)
                    return
                }
                else -> Unit
            }
        }
    }

    /** Reapplies the most recently undone mutation (WF-C20). */
    fun redo() {
        if (session.richDocumentStore.history.canRedo) {
            when (session.richDocumentStore.redo()) {
                is DocumentEditResult.Success -> {
                    session.applyHistoryResult()
                    session.syncDocumentState(
                        hasUnsavedChanges = true,
                        refreshOutline = true
                    )
                    session.onMutation?.invoke(true)
                    return
                }
                else -> Unit
            }
        }
    }
}
