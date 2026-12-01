package com.tosin.docprocessor.domain.security.irm

/**
 * IRM/rights-management policy (WF-R7). Detection + enforcement seam only —
 * the app cannot acquire licenses or decrypt RMS-protected content offline.
 */

enum class RightsManagementState {
    /** No rights management detected. */
    NONE,

    /** Rights-managed markers found; cannot open in this app. */
    DETECTED_UNSUPPORTED,

    /** Reserved for a future licensed integration. */
    LICENSED,

    /** Rights check denied access. */
    DENIED
}

data class UsageRights(
    val canView: Boolean = false,
    val canEdit: Boolean = false,
    val canPrint: Boolean = false,
    val canCopy: Boolean = false,
    val canExport: Boolean = false,
    val canSaveCopy: Boolean = false
)

object RightsEnforcementPolicy {

    /** Actions the app can attempt on a document. */
    enum class IrmAction { OPEN, EDIT, SAVE, EXPORT, PRINT, COPY }

    data class Decision(val allowed: Boolean, val reason: String)

    fun check(state: RightsManagementState, action: IrmAction, rights: UsageRights? = null): Decision =
        when (state) {
            RightsManagementState.NONE -> Decision(true, "no restrictions")
            RightsManagementState.DETECTED_UNSUPPORTED -> Decision(
                false, "Document is protected by an organization's rights policy and cannot be opened in this app"
            )

            RightsManagementState.DENIED -> Decision(false, "Access denied by rights policy")
            RightsManagementState.LICENSED -> {
                val r = rights ?: return Decision(false, "No rights information")
                val ok = when (action) {
                    IrmAction.OPEN, IrmAction.EDIT -> r.canView || r.canEdit
                    IrmAction.SAVE, IrmAction.EXPORT -> r.canExport || r.canSaveCopy
                    IrmAction.PRINT -> r.canPrint
                    IrmAction.COPY -> r.canCopy
                }
                Decision(ok, if (ok) "allowed" else "denied by rights policy")
            }
        }

    /** Detect IRM/RMS markers in package part paths/MIMEs. */
    fun detect(parts: List<String>, mimeTypes: List<String>): RightsManagementState {
        val markers = listOf("irm", "rms", "dataspaces", "protectedview", "mip", "pfile")
        val haystack = (parts + mimeTypes).joinToString(" ").lowercase()
        return if (markers.any { haystack.contains(it) }) {
            RightsManagementState.DETECTED_UNSUPPORTED
        } else RightsManagementState.NONE
    }
}
