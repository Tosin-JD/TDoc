package com.tosin.docprocessor.domain.security

/**
 * Read-only recommendation policy (WF-R4). Advisory only — never overrides
 * stronger non-editable conditions (encryption, enforced edit restriction,
 * format-imposed read-only).
 */
object ReadOnlyPolicy {

    enum class ReadOnlyReason {
        FORMAT_IMPOSED,      // e.g. rendered PDF
        ENCRYPTED,
        EDIT_RESTRICTION,    // enforced editing restriction (WF-R3)
        MARKED_AS_FINAL,     // WF-R5 without "edit anyway"
        RECOMMENDED,         // advisory recommendation accepted/declined
        USER_READ_ONLY,
        EDITABLE
    }

    data class Decision(
        val isReadOnly: Boolean,
        val reason: ReadOnlyReason,
        /** True when the user may choose "Edit Anyway" (recommendation/final only). */
        val canEditAnyway: Boolean
    )

    fun decide(
        formatImposedReadOnly: Boolean = false,
        sourceEncrypted: Boolean = false,
        editRestrictionEnforced: Boolean = false,
        markedAsFinal: Boolean = false,
        readOnlyRecommended: Boolean = false,
        userChoseReadOnly: Boolean = false,
        editAnywayGranted: Boolean = false
    ): Decision {
        if (formatImposedReadOnly) return Decision(true, ReadOnlyReason.FORMAT_IMPOSED, false)
        if (sourceEncrypted) return Decision(true, ReadOnlyReason.ENCRYPTED, false)
        if (editRestrictionEnforced) return Decision(true, ReadOnlyReason.EDIT_RESTRICTION, false)
        if (markedAsFinal && !editAnywayGranted) {
            return Decision(true, ReadOnlyReason.MARKED_AS_FINAL, true)
        }
        if (readOnlyRecommended && !editAnywayGranted) {
            return Decision(true, ReadOnlyReason.RECOMMENDED, true)
        }
        if (userChoseReadOnly) return Decision(true, ReadOnlyReason.USER_READ_ONLY, true)
        return Decision(false, ReadOnlyReason.EDITABLE, false)
    }
}
