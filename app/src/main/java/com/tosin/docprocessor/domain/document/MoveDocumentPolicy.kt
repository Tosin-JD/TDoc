package com.tosin.docprocessor.domain.document

/**
 * Pure validation for SAF move (WF-A23). Providers that cannot move must
 * surface an error — the UI never silently falls back to copy+delete.
 */
object MoveDocumentPolicy {

    fun validateMove(sourceUri: String, destinationTreeUri: String): MoveResult {
        if (sourceUri.isBlank()) return MoveResult.Error("No document selected to move.")
        if (destinationTreeUri.isBlank()) return MoveResult.Error("No destination folder selected.")
        if (sourceUri == destinationTreeUri) {
            return MoveResult.Error("Cannot move a document into itself.")
        }
        return MoveResult.Success
    }
}

sealed interface MoveResult {
    data object Success : MoveResult
    data class Error(val message: String) : MoveResult
}
