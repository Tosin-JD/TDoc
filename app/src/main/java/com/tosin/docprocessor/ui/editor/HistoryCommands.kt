package com.tosin.docprocessor.ui.editor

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
        val restored = session.editHistory.undo(session.documentElements) ?: return
        session.restoreHistorySnapshot(restored)
    }

    /** Reapplies the most recently undone mutation (WF-C20). */
    fun redo() {
        val restored = session.editHistory.redo(session.documentElements) ?: return
        session.restoreHistorySnapshot(restored)
    }
}
