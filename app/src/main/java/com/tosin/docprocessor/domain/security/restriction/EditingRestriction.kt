package com.tosin.docprocessor.domain.security.restriction

/**
 * Editing-restriction policy (WF-R3). Distinct from open-password encryption
 * (WF-R1/R2) and read-only recommendation (WF-R4): this governs *what kinds* of
 * edits are allowed once the document is open.
 */

enum class RestrictionMode {
    /** No restriction. */
    NONE,

    /** No edits allowed unless unlocked. */
    READ_ONLY,

    /** Only comments/annotations may be added (tracked-changes-like mode). */
    COMMENTS_ONLY,

    /** Edits allowed but must be tracked as revisions. */
    TRACKED_CHANGES
}

data class EditingRestriction(
    val mode: RestrictionMode = RestrictionMode.NONE,
    /** Whether the restriction is enforced (vs. advisory). */
    val enforced: Boolean = false,
    /** Whether a password/unlock credential is required to bypass. */
    val passwordProtected: Boolean = false,
    /** Opaque verifier material (hash), never plaintext. */
    val verifier: String? = null
)

object EditingRestrictionPolicy {

    fun isEditingAllowed(restriction: EditingRestriction, unlocked: Boolean): Boolean =
        restriction.mode == RestrictionMode.NONE ||
                !restriction.enforced ||
                unlocked

    fun canInsertContent(restriction: EditingRestriction, unlocked: Boolean): Boolean =
        isEditingAllowed(restriction, unlocked) ||
                (restriction.enforced && !unlocked && restriction.mode == RestrictionMode.TRACKED_CHANGES)

    fun canComment(restriction: EditingRestriction, unlocked: Boolean): Boolean =
        isEditingAllowed(restriction, unlocked) ||
                restriction.mode == RestrictionMode.COMMENTS_ONLY

    fun requiresUnlock(restriction: EditingRestriction): Boolean =
        restriction.enforced && restriction.passwordProtected &&
                restriction.mode != RestrictionMode.NONE
}
