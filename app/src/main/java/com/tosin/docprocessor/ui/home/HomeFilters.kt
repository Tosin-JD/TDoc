package com.tosin.docprocessor.ui.home

import com.tosin.docprocessor.domain.model.MimeTypes

/**
 * Pure filter/sort/format helpers for the Home recents list (WF-A14, WF-A15).
 * Kept Android-free so unit tests can exercise them without a ContentResolver.
 */

/** Case-insensitive match on display name OR file extension; query is trimmed. */
internal fun matchesQuery(item: HomeDocumentItem, rawQuery: String): Boolean {
    val query = rawQuery.trim()
    if (query.isEmpty()) return true
    return item.name.contains(query, ignoreCase = true) ||
        item.name.substringAfterLast('.', "").contains(query, ignoreCase = true)
}

/**
 * Canonical format chip key for an item: preferred MIME family first (same
 * precedence as [HomeViewModel]'s mime resolution), extension fallback.
 */
internal fun formatKey(item: HomeDocumentItem): String {
    val mime = item.mimeType.substringBefore(';').trim().lowercase()
    MIME_TO_FORMAT_KEY[mime]?.let { return it }
    val extension = item.name.substringAfterLast('.', "").trim().lowercase()
    if (extension.isNotEmpty()) return extension.uppercase()
    return "OTHER"
}

/** Friendly chip label for a [formatKey] value. */
internal fun formatLabel(key: String): String = when (key) {
    "TXT" -> "Text"
    "MD" -> "Markdown"
    else -> key
}

/** Distinct format keys present in [items], sorted for deterministic UI/tests. */
internal fun availableFormatKeys(items: List<HomeDocumentItem>): List<String> =
    items.map { formatKey(it) }.distinct().sorted()

/** Human-readable size for Details/snackbars; "—" when unknown. */
internal fun formatFileSize(sizeBytes: Long?): String {
    if (sizeBytes == null || sizeBytes < 0) return "—"
    if (sizeBytes < 1024) return "$sizeBytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = sizeBytes.toDouble()
    var unit = -1
    do {
        value /= 1024.0
        unit++
    } while (value >= 1024.0 && unit < units.lastIndex)
    val rounded = Math.round(value * 10.0) / 10.0
    return if (rounded == Math.floor(rounded)) "${rounded.toLong()} ${units[unit]}"
    else "%.1f %s".format(rounded, units[unit])
}

/** Default sort direction per option: recency/size newest-largest first, name A→Z. */
internal fun defaultSortDirection(option: DocumentSortOption): SortDirection =
    when (option) {
        DocumentSortOption.NAME -> SortDirection.ASCENDING
        DocumentSortOption.LAST_MODIFIED,
        DocumentSortOption.LAST_OPENED,
        DocumentSortOption.SIZE -> SortDirection.DESCENDING
    }

/**
 * Filter + sort pipeline over already-resolved recents. [isStarred] must be
 * applied to items before calling (it's cheap in-memory state).
 */
internal fun selectHomeDocuments(
    resolved: List<HomeDocumentItem>,
    query: String,
    sort: DocumentSortOption,
    direction: SortDirection,
    location: BrowseLocation,
    formatFilter: String? = null
): List<HomeDocumentItem> {
    val source = if (location == BrowseLocation.STARRED) {
        resolved.filter { it.isStarred }
    } else {
        resolved
    }
    return source
        .filter { item ->
            com.tosin.docprocessor.domain.model.DocumentFormats
                .isSupportedDocument(item.mimeType, item.name)
        }
        .filter { item -> formatFilter == null || formatKey(item) == formatFilter }
        .filter { item -> matchesQuery(item, query) }
        .sortedWith(homeSortComparator(sort, direction))
}

internal fun homeSortComparator(
    option: DocumentSortOption,
    direction: SortDirection
): Comparator<HomeDocumentItem> {
    val descending = direction == SortDirection.DESCENDING
    return when (option) {
        DocumentSortOption.LAST_MODIFIED -> nullableLongComparator(descending) { it.lastModified }
        DocumentSortOption.LAST_OPENED -> {
            val primary = if (descending) {
                compareByDescending<HomeDocumentItem> { it.lastOpened }
            } else {
                compareBy<HomeDocumentItem> { it.lastOpened }
            }
            primary.thenBy(NAME_ORDER) { it.name }
        }
        DocumentSortOption.NAME -> {
            if (descending) {
                compareByDescending(NAME_ORDER) { it.name }
            } else {
                compareBy(NAME_ORDER) { it.name }
            }
        }
        DocumentSortOption.SIZE -> nullableLongComparator(descending) { it.sizeBytes }
    }
}

private val NAME_ORDER: Comparator<String> = String.CASE_INSENSITIVE_ORDER

/**
 * Sorts by a nullable Long key with nulls last in BOTH directions (files with
 * unknown metadata must not jump to the top when sorting ascending), then by
 * name for stable ties.
 */
private fun nullableLongComparator(
    descending: Boolean,
    selector: (HomeDocumentItem) -> Long?
): Comparator<HomeDocumentItem> {
    val primary = if (descending) {
        compareByDescending<HomeDocumentItem> { selector(it) ?: Long.MIN_VALUE }
    } else {
        compareBy<HomeDocumentItem> { selector(it) ?: Long.MAX_VALUE }
    }
    return primary.thenBy(NAME_ORDER) { it.name }
}

/** MIME → chip key. Covers every supported document MIME plus common aliases. */
private val MIME_TO_FORMAT_KEY = mapOf(
    MimeTypes.DOCX to "DOCX",
    MimeTypes.DOCM to "DOCM",
    MimeTypes.DOTX to "DOTX",
    MimeTypes.DOTM to "DOTM",
    MimeTypes.ODT to "ODT",
    MimeTypes.DOC to "DOC",
    MimeTypes.PLAIN_TEXT to "TXT",
    MimeTypes.MARKDOWN to "MD",
    MimeTypes.PDF to "PDF",
    MimeTypes.RTF to "RTF",
    MimeTypes.HTML to "HTML",
    "application/xhtml+xml" to "HTML",
    "text/rtf" to "RTF",
    "application/x-rtf" to "RTF",
    "text/richtext" to "RTF"
)
