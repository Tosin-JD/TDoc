package com.tosin.docprocessor.domain.model

import com.tosin.docprocessor.domain.editor.DocumentSelection

/**
 * Canvas-facing selection snapshot (TODO2 Phase 4).
 *
 * The editor already tracks rich [DocumentSelection] values; this model flattens
 * them into the id set and caret offset needed by the canvas highlight pass.
 */
data class SelectionState(
    val selectedElementIds: Set<String> = emptySet(),
    val cursorPosition: Int? = null,
    val anchorElementId: String? = null
) {
    fun intersects(elementId: String): Boolean = elementId in selectedElementIds

    fun isEmpty(): Boolean = selectedElementIds.isEmpty() && cursorPosition == null

    companion object {
        val Empty = SelectionState()

        fun from(
            selection: DocumentSelection?,
            activeEditingElementId: String? = null
        ): SelectionState = when (selection) {
            null -> if (activeEditingElementId != null) {
                SelectionState(
                    selectedElementIds = setOf(activeEditingElementId),
                    anchorElementId = activeEditingElementId
                )
            } else Empty

            is DocumentSelection.Parts -> SelectionState(
                selectedElementIds = selection.parts.map { it.elementId }.toSet(),
                cursorPosition = selection.takeIf { it.collapsed }?.end,
                anchorElementId = selection.elementId
            )

            is DocumentSelection.Range -> SelectionState(
                selectedElementIds = setOf(selection.elementId),
                cursorPosition = selection.takeIf { it.collapsed }?.end,
                anchorElementId = selection.elementId
            )
        }
    }
}
