package com.tosin.docprocessor.domain.document

/**
 * Resolves the document an external app asked TDoc to open.
 *
 * Called for both `ACTION_VIEW` (data URI) and `ACTION_SEND`/`ACTION_SEND_MULTIPLE`
 * (`EXTRA_STREAM`) intents so the Activity stays a thin adapter over plain,
 * testable logic. Only `content:` and `file:` URIs are accepted: those are the
 * shapes SAF/document providers and other apps can grant read access to.
 */
object IncomingIntentPolicy {

    enum class Action { VIEW, SEND, SEND_MULTIPLE, UNSUPPORTED }

    /** Extracted request: the URIs to open plus whether the source is external. */
    data class Request(
        val action: Action,
        val uris: List<String>
    ) {
        val isOpenable: Boolean get() = action != Action.UNSUPPORTED && uris.isNotEmpty()

        /** First URI, which the editor opens; the rest are offered as extras. */
        val primaryUri: String? get() = uris.firstOrNull()

        /** URIs beyond [primaryUri]; each can be opened as a successive document. */
        val remainingUris: List<String> get() = uris.drop(1)

        /** True when the share contained more files than the editor opens at once. */
        val hasExtras: Boolean get() = uris.size > 1
    }

    /**
     * Builds a [Request] from raw intent fields.
     *
     * @param action the intent action string
     * @param dataString the intent's `data` URI, if any
     * @param streamExtras `EXTRA_STREAM` entries (single URI or `ArrayList<Uri>`)
     */
    fun resolve(
        action: String?,
        dataString: String?,
        streamExtras: List<String?> = emptyList()
    ): Request {
        val kind = when (action) {
            "android.intent.action.VIEW" -> Action.VIEW
            "android.intent.action.SEND" -> Action.SEND
            "android.intent.action.SEND_MULTIPLE" -> Action.SEND_MULTIPLE
            else -> Action.UNSUPPORTED
        }
        if (kind == Action.UNSUPPORTED) return Request(kind, emptyList())

        val candidates = when (kind) {
            Action.VIEW -> listOf(dataString) + streamExtras
            else -> streamExtras + listOf(dataString)
        }
        val uris = candidates.mapNotNull { sanitize(it) }.distinct()
        return Request(kind, uris)
    }

    /** Accepts only URI schemes an app can hand over with a read grant. */
    fun isSupportedScheme(uri: String): Boolean {
        val scheme = uri.substringBefore(':', "").lowercase()
        return scheme == "content" || scheme == "file"
    }

    private fun sanitize(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return trimmed.takeIf { isSupportedScheme(it) }
    }
}
