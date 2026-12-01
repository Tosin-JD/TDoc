package com.tosin.docprocessor.ui.home

import com.tosin.docprocessor.domain.model.DocumentTemplate

/** Pseudo-category shown first in the chip row; matches every template. */
internal const val ALL_CATEGORIES = "All"

/**
 * Category chips derived from the data — "All" first, then distinct
 * non-blank categories sorted alphabetically. Never hardcodes categories so
 * new manifest entries appear automatically (WF-A12).
 */
internal fun templateCategories(templates: List<DocumentTemplate>): List<String> =
    listOf(ALL_CATEGORIES) +
        templates.map { it.category.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)

/**
 * Pure gallery filter: case-insensitive substring match on name and
 * description, plus an optional category restriction ([ALL_CATEGORIES]
 * disables it). Order is preserved from the manifest.
 */
internal fun filterTemplates(
    templates: List<DocumentTemplate>,
    query: String,
    category: String
): List<DocumentTemplate> {
    val normalizedQuery = query.trim()
    return templates.filter { template ->
        (category == ALL_CATEGORIES || template.category.trim() == category) &&
            (normalizedQuery.isEmpty() ||
                template.name.contains(normalizedQuery, ignoreCase = true) ||
                template.description.contains(normalizedQuery, ignoreCase = true))
    }
}
