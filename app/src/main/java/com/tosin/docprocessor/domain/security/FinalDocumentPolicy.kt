package com.tosin.docprocessor.domain.security

/**
 * Mark-as-final policy (WF-R5). Final is a UX discouragement, not a security
 * boundary. Chosen rule: "Edit Anyway" is session-scoped and does NOT clear
 * the persisted flag; saving while still marked-as-final keeps the marker.
 * The user must explicitly unmark to remove it.
 */
object FinalDocumentPolicy {

    enum class Transition { MARKED, UNMARKED, EDIT_ANYWAY, NONE }

    data class State(
        val markedAsFinal: Boolean,
        val editAnywayThisSession: Boolean
    )

    /** Effective editability given final state plus stronger restrictions. */
    fun isEditingDiscouraged(state: State, strongerReadOnly: Boolean = false): Boolean =
        state.markedAsFinal && !state.editAnywayThisSession && !strongerReadOnly

    fun mark(): State = State(markedAsFinal = true, editAnywayThisSession = false)
    fun unmark(): State = State(markedAsFinal = false, editAnywayThisSession = false)
    fun editAnyway(state: State): State =
        state.copy(editAnywayThisSession = true)

    /** Whether the persisted marker should be written on save. */
    fun persistsMarker(state: State): Boolean = state.markedAsFinal
}
