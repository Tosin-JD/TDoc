package com.tosin.docprocessor.testing

import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * Normalized, human-readable page snapshot for golden tests.
 *
 * Volatile fields (fingerprints, timestamps, URIs) are intentionally excluded;
 * only page geometry, flow position and element identity are compared.
 */
object PageSnapshotSerializer {
    fun serialize(pages: List<PageModel>): String = buildString {
        appendLine("pages=${pages.size}")
        pages.forEach { page ->
            appendLine(
                "page=${page.index} display=${page.displayPageNumber} " +
                    "section=${page.sectionIndex} " +
                    "size=${page.dimensions.width.toInt()}x${page.dimensions.height.toInt()} " +
                    "elements=${page.elements.size} " +
                    "headers=${page.headerElements.size} footers=${page.footerElements.size} " +
                    "key=${page.stableKey}"
            )
        }
    }
}
