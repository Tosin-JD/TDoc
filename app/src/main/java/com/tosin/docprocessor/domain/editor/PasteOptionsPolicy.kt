package com.tosin.docprocessor.domain.editor

/**
 * Decides whether a paste goes straight through or asks the user which
 * [PasteMode] to apply (WF-C18).
 *
 * Plain-text-only clipboards always paste directly as [PasteMode.PLAIN_TEXT].
 * Rich clipboards use the remembered [preferredMode] when one exists;
 * otherwise the user is asked (unless [alwaysAsk] forces the sheet even
 * with a remembered mode).
 */
object PasteOptionsPolicy {

    sealed interface Decision {
        data class Direct(val mode: PasteMode) : Decision
        data object AskUser : Decision
    }

    fun decide(
        hasRichContent: Boolean,
        preferredMode: PasteMode?,
        alwaysAsk: Boolean
    ): Decision = when {
        !hasRichContent -> Decision.Direct(PasteMode.PLAIN_TEXT)
        alwaysAsk -> Decision.AskUser
        preferredMode != null -> Decision.Direct(preferredMode)
        else -> Decision.AskUser
    }
}
