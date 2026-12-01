package com.tosin.docprocessor.domain.home

/**
 * Pure rules for the starred-documents set (WF-A17, WF-A18). Kept Android-free
 * so both `HomeViewModel` and `EditorViewModel` share the same logic and JVM
 * unit tests can exercise it without a SharedPreferences instance.
 *
 * All functions return a NEW set; callers persist the result. URIs are compared
 * as exact strings — no normalization.
 */
object StarredDocumentPolicy {

    /** Adds [uri] when absent, removes it when present. */
    fun toggleStarredUri(starred: Set<String>, uri: String): Set<String> =
        if (uri in starred) starred - uri else starred + uri

    /** Removes [uri]'s star, leaving every other entry untouched. */
    fun removeStarredUri(starred: Set<String>, uri: String): Set<String> =
        if (uri in starred) starred - uri else starred

    /**
     * Re-keys a star from [oldUri] to [newUri] (WF-A21 rename / WF-A23 move).
     * Returns the SAME set when [oldUri] is not starred.
     */
    fun replaceStarredUri(starred: Set<String>, oldUri: String, newUri: String): Set<String> =
        if (oldUri in starred) {
            (starred - oldUri) + newUri
        } else {
            starred
        }

    /**
     * Drops starred URIs that are no longer backed by a recent
     * ([validUris] is the set of URIs currently in the recents store). Returns
     * the SAME set instance when nothing is pruned so callers can skip writes.
     */
    fun pruneStarredUris(starred: Set<String>, validUris: Collection<String>): Set<String> {
        val valid = validUris as? Set<String> ?: validUris.toSet()
        val pruned = starred.filterTo(LinkedHashSet()) { it in valid }
        return if (pruned.size == starred.size) starred else pruned
    }
}
